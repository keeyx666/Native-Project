package com.x.keeyx;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.text.InputType;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;
import org.json.JSONArray;


import java.io.InputStream;
import java.io.OutputStream;

/** Native Android entry point. The first connected native workflow is .imlsave import/export. */
public final class MainActivity extends Activity {
    // Warna mengikuti tema klub (ThemeManager). Nilai awal = tampilan bawaan KeeyX native.
    private int BG = ThemeManager.defaultPalette().bg;
    private int PANEL = ThemeManager.defaultPalette().card;
    private int TEXT = ThemeManager.defaultPalette().tx;
    private int MUTED = ThemeManager.defaultPalette().mut;
    private int ACCENT = ThemeManager.defaultPalette().ac;
    private int ACCENT2 = ThemeManager.defaultPalette().ac2;
    private int LINE = ThemeManager.defaultPalette().line;
    private static final String PREFS = "keeyx_prefs";
    private static final String PREF_THEME_PICKS = "kx_thc";   // JSON {idKlub: "#rrggbb"}, sama dengan baseline
    private static final String PREF_LAST_TEAM = "kx_last_team"; // klub terakhir, sama fungsinya dengan kx_last
    private static final int REQUEST_OPEN_SAVE = 4101;
    private static final int REQUEST_EXPORT_SAVE = 4102;

    private TextView saveStatus;
    private TextView saveDetails;
    private SaveFileCodec.SaveDocument activeSave;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        applyTheme();
        getWindow().getDecorView().setSystemUiVisibility(0);
        setContentView(buildRoot());
        refreshSaveSummary();
    }

    private View buildRoot() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(24), dp(20), dp(28));
        scroll.addView(page);

        LinearLayout brand = new LinearLayout(this);
        brand.setGravity(Gravity.CENTER_VERTICAL);
        brand.addView(text("Keey", 30, TEXT, true));
        brand.addView(text("X", 30, ACCENT, true));
        page.addView(brand);
        page.addView(text("Your Football Save, Your Control.", 13, MUTED, false), margin(0, 2, 0, 24));

        LinearLayout savePanel = panel();
        savePanel.addView(text("SAVE MANAGER", 11, ACCENT, true));
        savePanel.addView(text("Kelola file permainan", 19, TEXT, true), margin(0, 8, 0, 5));
        saveStatus = text("Belum ada save yang dibuka.", 13, TEXT, true);
        savePanel.addView(saveStatus, margin(0, 5, 0, 0));
        saveDetails = text("Impor file .imlsave untuk membaca data save.", 12, MUTED, false);
        savePanel.addView(saveDetails, margin(0, 5, 0, 12));
        Button open = actionButton("Buka / Impor Save");
        open.setOnClickListener(v -> openSavePicker());
        savePanel.addView(open, matchWrap());
        Button export = actionButton("Ekspor Save (.imlsave)");
        export.setOnClickListener(v -> exportSavePicker());
        LinearLayout.LayoutParams exportParams = matchWrap();
        exportParams.topMargin = dp(8);
        savePanel.addView(export, exportParams);
        Button players = actionButton("Lihat Daftar Pemain Native");
        LinearLayout.LayoutParams playersParams = matchWrap();
        playersParams.topMargin = dp(8);
        players.setOnClickListener(v -> showPlayerList());
        savePanel.addView(players, playersParams);
        Button clubs = actionButton("Klub, Liga, Jadwal & Klasemen Native");
        LinearLayout.LayoutParams clubsParams = matchWrap();
        clubsParams.topMargin = dp(8);
        clubs.setOnClickListener(v -> showClubLeagueScreen());
        savePanel.addView(clubs, clubsParams);
        Button squad = actionButton("Kelola Skuad & Formasi Native");
        LinearLayout.LayoutParams squadParams = matchWrap();
        squadParams.topMargin = dp(8);
        squad.setOnClickListener(v -> showSquadScreen());
        savePanel.addView(squad, squadParams);
        Button finance = actionButton("Keuangan & Riwayat Native");
        LinearLayout.LayoutParams financeParams = matchWrap();
        financeParams.topMargin = dp(8);
        finance.setOnClickListener(v -> showFinanceScreen());
        savePanel.addView(finance, financeParams);
        Button transfers = actionButton("Pasar Transfer Native");
        LinearLayout.LayoutParams transferParams = matchWrap();
        transferParams.topMargin = dp(8);
        transfers.setOnClickListener(v -> showTransferScreen());
        savePanel.addView(transfers, transferParams);
        Button contracts = actionButton("Kontrak Pemain Native");
        LinearLayout.LayoutParams contractParams = matchWrap();
        contractParams.topMargin = dp(8);
        contracts.setOnClickListener(v -> showContractScreen());
        savePanel.addView(contracts, contractParams);
        Button theme = actionButton("Tema & Warna Klub Native");
        LinearLayout.LayoutParams themeParams = matchWrap();
        themeParams.topMargin = dp(8);
        theme.setOnClickListener(v -> showThemeScreen());
        savePanel.addView(theme, themeParams);
        page.addView(savePanel, margin(0, 0, 0, 16));

        LinearLayout info = panel();
        info.addView(text("MIGRASI ANDROID NATIVE", 11, ACCENT, true));
        info.addView(text("KeeyX berjalan melalui Activity Android Java", 17, TEXT, true), margin(0, 8, 0, 5));
        info.addView(text("Pengelolaan file save kini terhubung ke Android Storage Access Framework dan codec .imlsave native. Layar pemain, skuad, klub/liga, transfer dan keuangan kini memiliki alur native awal. Tema warna klub sudah native. Audio, pengaturan lain, dan kesetaraan fitur penuh masih dalam pengerjaan.", 12, MUTED, false));
        page.addView(info, margin(0, 0, 0, 16));

        page.addView(text("MODUL MIGRASI BERIKUTNYA", 11, MUTED, true), margin(2, 0, 0, 10));
        String[][] modules = {
            {"Pemain & Editor", "Daftar pemain dan pengeditan atribut"},
            {"Skuad & Taktik", "Formasi, susunan pemain, dan rencana pertandingan"},
            {"Klub & Liga", "Klub, kompetisi, jadwal, dan klasemen"},
            {"Transfer & Keuangan", "Pasar transfer, kontrak, anggaran, dan riwayat"},
            {"Musik & Audio", "Pemutar, auto-next, volume, popup, dan audio latar"},
            {"Pengaturan", "Tema, reset tampilan, dan info aplikasi • ketuk untuk membuka"}
        };
        for (String[] module : modules) {
            LinearLayout item = panel();
            item.addView(text(module[0], 15, TEXT, true));
            item.addView(text(module[1], 12, MUTED, false), margin(0, 4, 0, 0));
            if ("Pengaturan".equals(module[0])) {
                item.setOnClickListener(v -> showSettingsScreen());
            } else {
                item.addView(text("Belum tersedia — masih dalam pengerjaan", 11, MUTED, false), margin(0, 4, 0, 0));
            }
            page.addView(item, margin(0, 0, 0, 8));
        }
        page.addView(text("Status: fondasi native dan alur impor/ekspor save sudah dibuat. Ini belum merupakan pengganti lengkap APK KeeyX lama.", 11, MUTED, false), margin(2, 12, 2, 0));
        return scroll;
    }



    private void showFinanceScreen() {
        if (activeSave == null) {
            Toast.makeText(this, "Impor save terlebih dahulu.", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            NativeFinanceRepository repo = new NativeFinanceRepository(activeSave);
            JSONObject overview = repo.getOverview();
            ScrollView scroll = new ScrollView(this);
            scroll.setBackgroundColor(BG);
            LinearLayout page = new LinearLayout(this);
            page.setOrientation(LinearLayout.VERTICAL);
            page.setPadding(dp(18), dp(20), dp(18), dp(24));
            scroll.addView(page);
            page.addView(text("KEUANGAN", 12, ACCENT, true));
            Button back = actionButton("Kembali ke Beranda");
            back.setOnClickListener(v -> { setContentView(buildRoot()); refreshSaveSummary(); });
            page.addView(back, margin(0, 10, 0, 14));
            addClubInfo(page, "Budget tersimpan", formatAmount(overview.optDouble("budget", 0)));
            addClubInfo(page, "Budget awal", formatAmount(overview.optDouble("start", 0)));
            addClubInfo(page, "Pendapatan mingguan", formatAmount(overview.optDouble("weekly_revenue", 0)));
            addClubInfo(page, "Alokasi gaji", formatAmount(overview.optDouble("wage_allocation", 0)));
            addClubInfo(page, "Biaya operasional", formatAmount(overview.optDouble("operations", 0)));
            addClubInfo(page, "Jumlah transaksi", String.valueOf(overview.optInt("ledger_entries", 0)));
            page.addView(text("RIWAYAT TERBARU", 11, ACCENT, true), margin(0, 12, 0, 8));
            JSONArray ledger = repo.getRecentLedger(30);
            for (int i = 0; i < ledger.length(); i++) {
                JSONObject item = ledger.optJSONObject(i);
                if (item == null) continue;
                String kind = item.optString("kind", "Transaksi");
                String amount = formatAmount(item.optDouble("amount", 0));
                String date = item.optString("date", item.optString("time", ""));
                page.addView(clubRow(kind + " • " + amount, date), margin(0, 0, 0, 5));
            }
            page.addView(text("Data hanya dibaca dari save. Belum ada transaksi yang diubah oleh layar ini.", 10, MUTED, false), margin(0, 10, 0, 0));
            setContentView(scroll);
        } catch (Exception error) {
            Toast.makeText(this, "Data keuangan tidak dapat dibaca: " + safeMessage(error), Toast.LENGTH_LONG).show();
        }
    }

    private void showTransferScreen() {
        if (activeSave == null) {
            Toast.makeText(this, "Impor save terlebih dahulu.", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            NativeTransferRepository repo = new NativeTransferRepository(activeSave);
            JSONObject window = repo.getWindowStatus();
            ScrollView scroll = new ScrollView(this);
            scroll.setBackgroundColor(BG);
            LinearLayout page = new LinearLayout(this);
            page.setOrientation(LinearLayout.VERTICAL);
            page.setPadding(dp(18), dp(20), dp(18), dp(24));
            scroll.addView(page);
            page.addView(text("PASAR TRANSFER", 12, ACCENT, true));
            Button back = actionButton("Kembali ke Beranda");
            back.setOnClickListener(v -> { setContentView(buildRoot()); refreshSaveSummary(); });
            page.addView(back, margin(0, 10, 0, 14));
            addClubInfo(page, "Musim", String.valueOf(window.optInt("world_season", 0)));
            addClubInfo(page, "Jendela transfer", window.optString("window_id", "Tidak tersedia"));
            addClubInfo(page, "Batas jendela", window.optString("to", "Tidak tersedia"));
            addClubInfo(page, "Antrean beli / jual", window.optInt("buys_count", 0) + " / " + window.optInt("sells_count", 0));
            page.addView(text("FREE AGENT", 11, ACCENT, true), margin(0, 12, 0, 8));
            JSONArray freeAgents = repo.listFreeAgents(40);
            for (int i = 0; i < freeAgents.length(); i++) {
                JSONObject player = freeAgents.optJSONObject(i);
                if (player == null) continue;
                String title = player.optString("name", "Pemain") + " • OVR " + player.optInt("overall", 0);
                String detail = player.optString("position", "") + " • ID " + player.optString("world_player_id", "");
                page.addView(clubRow(title, detail), margin(0, 0, 0, 5));
            }
            page.addView(text("RIWAYAT TRANSFER", 11, ACCENT, true), margin(0, 12, 0, 8));
            JSONArray history = repo.getTransferHistory(20);
            for (int i = 0; i < history.length(); i++) {
                JSONObject item = history.optJSONObject(i);
                if (item == null) continue;
                page.addView(clubRow(item.optString("name", item.optString("player", "Transfer tercatat")),
                        item.optString("date", item.optString("season", "Riwayat tersimpan"))), margin(0, 0, 0, 5));
            }
            page.addView(text("Mode baca saja: proposal transfer belum mengubah kepemilikan, kontrak, payroll, budget, atau riwayat save.", 10, MUTED, false), margin(0, 10, 0, 0));
            setContentView(scroll);
        } catch (Exception error) {
            Toast.makeText(this, "Pasar transfer tidak dapat dibaca: " + safeMessage(error), Toast.LENGTH_LONG).show();
        }
    }

    private void showContractScreen() {
        if (activeSave == null) {
            Toast.makeText(this, "Impor save terlebih dahulu.", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            NativeContractRepository repo = new NativeContractRepository(activeSave);
            JSONArray contracts = repo.listSquadContracts();
            ScrollView scroll = new ScrollView(this);
            scroll.setBackgroundColor(BG);
            LinearLayout page = new LinearLayout(this);
            page.setOrientation(LinearLayout.VERTICAL);
            page.setPadding(dp(18), dp(20), dp(18), dp(24));
            scroll.addView(page);
            page.addView(text("KONTRAK PEMAIN", 12, ACCENT, true));
            Button back = actionButton("Kembali ke Beranda");
            back.setOnClickListener(v -> { setContentView(buildRoot()); refreshSaveSummary(); });
            page.addView(back, margin(0, 10, 0, 14));
            page.addView(text(contracts.length() + " data kontrak terbaca", 13, MUTED, false), margin(0, 0, 0, 10));
            for (int i = 0; i < contracts.length(); i++) {
                JSONObject item = contracts.optJSONObject(i);
                if (item == null) continue;
                JSONObject contract = item.optJSONObject("contract");
                String name = item.optString("player_name", "Pemain tanpa nama");
                String wage = contract != null && contract.has("wage")
                        ? formatAmount(contract.optDouble("wage", 0))
                        : item.isNull("world_wage") ? "Tidak tersedia"
                        : formatAmount(item.optDouble("world_wage", 0));
                String until = contract != null ? contract.optString("until", "")
                        : item.optString("world_until", "");
                page.addView(clubRow(name + " • " + wage, "ID " + item.optString("card_id", "")
                        + (until.isEmpty() ? "" : " • Hingga " + until)), margin(0, 0, 0, 6));
            }
            page.addView(text("Tampilan baca saja. Negosiasi/perpanjangan belum mengubah data kontrak atau payroll save.",
                    10, MUTED, false), margin(0, 12, 0, 0));
            setContentView(scroll);
        } catch (Exception error) {
            Toast.makeText(this, "Data kontrak tidak dapat dibaca: " + safeMessage(error), Toast.LENGTH_LONG).show();
        }
    }

    private String formatAmount(double amount) {
        return String.format(java.util.Locale.US, "%.2f", amount);
    }

    private void showClubLeagueScreen() {
        if (activeSave == null) {
            Toast.makeText(this, "Impor save terlebih dahulu.", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            NativeClubLeagueRepository repo = new NativeClubLeagueRepository(activeSave);
            ScrollView scroll = new ScrollView(this);
            scroll.setBackgroundColor(BG);
            LinearLayout page = new LinearLayout(this);
            page.setOrientation(LinearLayout.VERTICAL);
            page.setPadding(dp(18), dp(20), dp(18), dp(24));
            scroll.addView(page);
            page.addView(text("KLUB & LIGA", 12, ACCENT, true));
            Button back = actionButton("Kembali ke Beranda");
            back.setOnClickListener(v -> { setContentView(buildRoot()); refreshSaveSummary(); });
            page.addView(back, margin(0, 10, 0, 14));

            JSONObject current = repo.getCurrentClub();
            JSONObject competition = null;
            long competitionId = repo.getCompetitionId();
            if (current == null) {
                addClubInfo(page, "Klub aktif tidak ditemukan", "ID klub: " + repo.getCurrentClubId());
            } else {
                addClubInfo(page, current.optString("name", "Klub " + repo.getCurrentClubId()),
                        "ID " + repo.getCurrentClubId() + " • Musim " + repo.getSeason()
                                + " • Fixture " + repo.getCurrentFixture());
            }
            addClubInfo(page, "Kompetisi", "Competition ID: " + competitionId);

            java.util.List<JSONObject> clubs = repo.getLeagueClubs(competitionId);
            addClubInfo(page, "Peserta liga", clubs.size() + " klub terdaftar");
            for (JSONObject club : clubs) {
                String clubName = club.optString("name", "Klub " + club.optLong("club_id"));
                String extra = "ID " + club.optLong("club_id");
                page.addView(clubRow(clubName, extra), margin(0, 0, 0, 6));
            }

            JSONObject next = repo.getNextScheduledFixture();
            if (next == null) {
                addClubInfo(page, "Jadwal berikutnya", "Tidak ada fixture mendatang yang belum tercatat.");
            } else {
                StringBuilder detail = new StringBuilder("Fixture ").append(next.optInt("fixture", -1));
                if (next.has("date")) detail.append(" • ").append(next.optString("date"));
                if (next.has("round")) detail.append(" • ").append(next.optString("round"));
                addClubInfo(page, "Jadwal berikutnya", detail.toString());
                JSONArray matches = next.optJSONArray("matches");
                if (matches != null) {
                    for (int i = 0; i < matches.length(); i++) {
                        JSONObject match = matches.optJSONObject(i);
                        if (match == null) continue;
                        JSONObject home = repo.getClub(match.optLong("home_team_id", -1));
                        JSONObject away = repo.getClub(match.optLong("away_team_id", -1));
                        String hn = home == null ? "Home " + match.optLong("home_team_id") : home.optString("name", "Home");
                        String an = away == null ? "Away " + match.optLong("away_team_id") : away.optString("name", "Away");
                        page.addView(clubRow(hn + " vs " + an, "Pertandingan " + (i + 1)), margin(0, 0, 0, 6));
                    }
                }
            }

            java.util.List<JSONObject> table = repo.getRecordedStandings(competitionId);
            addClubInfo(page, "Klasemen", table.size() + " klub • dihitung dari hasil pertandingan yang tercatat");
            LinearLayout heading = new LinearLayout(this);
            heading.setPadding(dp(10), dp(8), dp(10), dp(8));
            heading.setBackgroundColor(PANEL);
            heading.addView(text("#  Klub", 11, ACCENT, true), new LinearLayout.LayoutParams(0, -2, 1f));
            heading.addView(text("M  SG  P", 11, ACCENT, true));
            page.addView(heading, margin(0, 0, 0, 5));
            for (JSONObject row : table) {
                String name = row.optInt("rank") + ".  " + row.optString("name");
                String stats = row.optInt("played") + "  " + row.optInt("gd") + "  " + row.optInt("points");
                LinearLayout line = new LinearLayout(this);
                line.setGravity(Gravity.CENTER_VERTICAL);
                line.setPadding(dp(10), dp(10), dp(10), dp(10));
                line.addView(text(name, 12, TEXT, row.optLong("club_id") == repo.getCurrentClubId()),
                        new LinearLayout.LayoutParams(0, -2, 1f));
                line.addView(text(stats, 11, MUTED, true));
                page.addView(line, margin(0, 0, 0, 3));
            }
            page.addView(text("Klasemen ini merupakan hasil perhitungan dari hasil pertandingan yang tersimpan; bukan prediksi atau klasemen live.",
                    10, MUTED, false), margin(0, 10, 0, 0));
            setContentView(scroll);
        } catch (Exception error) {
            Toast.makeText(this, "Data klub/liga tidak dapat dibaca: " + safeMessage(error), Toast.LENGTH_LONG).show();
        }
    }

    private void addClubInfo(LinearLayout parent, String title, String detail) {
        LinearLayout card = panel();
        card.addView(text(title, 15, TEXT, true));
        card.addView(text(detail, 11, MUTED, false), margin(0, 4, 0, 0));
        parent.addView(card, margin(0, 0, 0, 8));
    }

    private View clubRow(String title, String subtitle) {
        LinearLayout row = panel();
        row.addView(text(title, 13, TEXT, true));
        row.addView(text(subtitle, 10, MUTED, false), margin(0, 3, 0, 0));
        return row;
    }

    private void showPlayerList() {
        if (activeSave == null) {
            Toast.makeText(this, "Impor save terlebih dahulu.", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            NativeSaveRepository repository = new NativeSaveRepository(activeSave);
            ScrollView scroll = new ScrollView(this);
            scroll.setBackgroundColor(BG);
            LinearLayout page = new LinearLayout(this);
            page.setOrientation(LinearLayout.VERTICAL);
            page.setPadding(dp(18), dp(20), dp(18), dp(24));
            scroll.addView(page);
            page.addView(text("DAFTAR PEMAIN", 12, ACCENT, true));
            page.addView(text(repository.getPlayerCount() + " pemain ditemukan", 18, TEXT, true), margin(0, 8, 0, 12));
            Button back = actionButton("Kembali ke Beranda");
            back.setOnClickListener(v -> { setContentView(buildRoot()); refreshSaveSummary(); });
            page.addView(back, margin(0, 0, 0, 12));
            java.util.List<NativeSaveRepository.PlayerRecord> players = repository.getPlayers();
            int limit = Math.min(players.size(), 250);
            for (int i = 0; i < limit; i++) {
                NativeSaveRepository.PlayerRecord player = players.get(i);
                LinearLayout item = panel();
                item.addView(text(player.name == null || player.name.trim().isEmpty() ? "Pemain tanpa nama" : player.name,
                        14, TEXT, true));
                item.addView(text("OVR " + player.overall + " • Card " + player.card,
                        11, MUTED, false), margin(0, 4, 0, 0));
                int uniformNumber = player.getDataCopy().optInt("uniform_number", 0);
                item.setOnClickListener(v -> showPlayerEditor(player.card, player.name, player.overall,
                        uniformNumber));
                page.addView(item, margin(0, 0, 0, 7));
            }
            if (players.size() > limit) page.addView(text("Menampilkan " + limit + " pemain pertama.", 11, MUTED, false));
            setContentView(scroll);
        } catch (Exception error) {
            Toast.makeText(this, "Gagal membaca pemain: " + safeMessage(error), Toast.LENGTH_LONG).show();
        }
    }

    private void showSquadScreen() {
        if (activeSave == null) {
            Toast.makeText(this, "Impor save terlebih dahulu.", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            NativeSquadRepository squad = new NativeSquadRepository(activeSave);
            NativeSaveRepository playersRepository = new NativeSaveRepository(activeSave);
            ScrollView scroll = new ScrollView(this);
            scroll.setBackgroundColor(BG);
            LinearLayout page = new LinearLayout(this);
            page.setOrientation(LinearLayout.VERTICAL);
            page.setPadding(dp(18), dp(20), dp(18), dp(24));
            scroll.addView(page);
            page.addView(text("SKUAD & FORMASI", 12, ACCENT, true));
            page.addView(text(squad.getSquadName().isEmpty() ? "Skuad utama" : squad.getSquadName(),
                    19, TEXT, true), margin(0, 7, 0, 4));
            page.addView(text(squad.getPlayerCount() + " pemain terdaftar", 12, MUTED, false), margin(0, 0, 0, 12));
            Button back = actionButton("Kembali ke Beranda");
            back.setOnClickListener(v -> { setContentView(buildRoot()); refreshSaveSummary(); });
            page.addView(back, margin(0, 0, 0, 12));

            int formationCount = squad.getFormationCount();
            page.addView(text("FORMASI TERSIMPAN: " + formationCount, 11, ACCENT, true), margin(0, 0, 0, 7));
            for (int fi = 0; fi < formationCount; fi++) {
                final int formationIndex = fi;
                LinearLayout formationCard = panel();
                formationCard.addView(text("Preset formasi " + (fi + 1), 14, TEXT, true));
                formationCard.addView(text(squad.getFormationSummary(fi), 11, MUTED, false), margin(0, 5, 0, 8));
                LinearLayout formationActions = new LinearLayout(this);
                Button offensive = actionButton("Edit ofensif");
                offensive.setTextSize(11);
                offensive.setOnClickListener(v -> showFormationPointPicker(formationIndex, false));
                formationActions.addView(offensive, new LinearLayout.LayoutParams(0, dp(44), 1f));
                Button defensive = actionButton("Edit defensif");
                defensive.setTextSize(11);
                LinearLayout.LayoutParams defensiveLp = new LinearLayout.LayoutParams(0, dp(44), 1f);
                defensiveLp.leftMargin = dp(8);
                defensive.setOnClickListener(v -> showFormationPointPicker(formationIndex, true));
                formationActions.addView(defensive, defensiveLp);
                formationCard.addView(formationActions);
                page.addView(formationCard, margin(0, 0, 0, 7));
            }

            int captainIndex = -1;
            for (int i = 0; i < squad.getPlayerCount(); i++) {
                JSONObject entry = squad.getPlayerEntryCopy(i);
                JSONObject id = entry.optJSONObject("gameplayer_id");
                if (id == null) continue;
                long gameId = id.optLong("id", Long.MIN_VALUE);
                long serial = id.optLong("serial", Long.MIN_VALUE);
                int slot = squad.getSlotForPlayer(i);
                NativeSaveRepository.PlayerRecord record = playersRepository.getPlayerByGameplayerId(gameId, serial);
                String name = record == null || record.name == null || record.name.trim().isEmpty()
                        ? "Pemain " + (i + 1) : record.name;
                int number = entry.optInt("uniform_number", 0);
                if (i == squad.getCaptainPlayerListIndex()) captainIndex = i;
                LinearLayout card = panel();
                String slotName = slot == NativeSquadRepository.RESERVE_SLOT ? "Cadangan / tidak dipasang"
                        : slot < 11 ? "Starter • posisi " + (slot + 1) : "Cadangan • slot " + (slot - 10);
                card.addView(text((number > 0 ? "#" + number + "  " : "") + name, 14, TEXT, true));
                card.addView(text(slotName + (i == squad.getCaptainPlayerListIndex() ? " • KAPTEN" : ""), 11, MUTED, false), margin(0, 4, 0, 8));
                LinearLayout actions = new LinearLayout(this);
                actions.setOrientation(LinearLayout.HORIZONTAL);
                Button assign = actionButton("Atur slot");
                assign.setTextSize(11);
                assign.setOnClickListener(v -> showSquadSlotPicker(gameId, serial));
                actions.addView(assign, new LinearLayout.LayoutParams(0, dp(44), 1f));
                Button reserve = actionButton("Cadangkan");
                reserve.setTextSize(11);
                LinearLayout.LayoutParams reserveLp = new LinearLayout.LayoutParams(0, dp(44), 1f);
                reserveLp.leftMargin = dp(6);
                reserve.setOnClickListener(v -> {
                    try { squad.movePlayerToReserve(gameId, serial); Toast.makeText(this, "Pemain dipindahkan ke cadangan.", Toast.LENGTH_SHORT).show(); showSquadScreen(); }
                    catch (Exception e) { Toast.makeText(this, safeMessage(e), Toast.LENGTH_LONG).show(); }
                });
                actions.addView(reserve, reserveLp);
                Button captain = actionButton("Kapten");
                captain.setTextSize(11);
                LinearLayout.LayoutParams captainLp = new LinearLayout.LayoutParams(0, dp(44), 1f);
                captainLp.leftMargin = dp(6);
                captain.setOnClickListener(v -> {
                    try { squad.setCaptain(gameId, serial); Toast.makeText(this, "Kapten diperbarui.", Toast.LENGTH_SHORT).show(); showSquadScreen(); }
                    catch (Exception e) { Toast.makeText(this, safeMessage(e), Toast.LENGTH_LONG).show(); }
                });
                actions.addView(captain, captainLp);
                card.addView(actions);
                page.addView(card, margin(0, 0, 0, 7));
            }
            if (captainIndex < 0) page.addView(text("Kapten belum ditentukan.", 11, MUTED, false));
            page.addView(text("Perubahan tersimpan di memori save. Gunakan Ekspor Save dari Beranda untuk menyimpan file.",
                    11, MUTED, false), margin(0, 12, 0, 0));
            setContentView(scroll);
        } catch (Exception error) {
            Toast.makeText(this, "Gagal membaca skuad: " + safeMessage(error), Toast.LENGTH_LONG).show();
        }
    }

    private void showFormationPointPicker(int formationIndex, boolean defensive) {
        try {
            NativeSquadRepository repo = new NativeSquadRepository(activeSave);
            int count = repo.getFormationPointCount(formationIndex, defensive);
            if (count == 0) {
                Toast.makeText(this, "Titik formasi tidak tersedia.", Toast.LENGTH_SHORT).show();
                return;
            }
            String[] labels = new String[count];
            for (int i = 0; i < count; i++) {
                JSONObject point = repo.getFormationPoint(formationIndex, defensive, i);
                labels[i] = "Pemain " + (i + 1) + "  •  X " + point.optInt("position_x")
                        + " / Y " + point.optInt("position_y");
            }
            new AlertDialog.Builder(this)
                    .setTitle(defensive ? "Titik formasi defensif" : "Titik formasi ofensif")
                    .setItems(labels, (dialog, which) -> showFormationPointEditor(formationIndex, defensive, which))
                    .show();
        } catch (Exception error) {
            Toast.makeText(this, "Gagal membaca titik formasi: " + safeMessage(error), Toast.LENGTH_LONG).show();
        }
    }

    private void showFormationPointEditor(int formationIndex, boolean defensive, int pointIndex) {
        try {
            NativeSquadRepository repo = new NativeSquadRepository(activeSave);
            JSONObject point = repo.getFormationPoint(formationIndex, defensive, pointIndex);
            LinearLayout form = new LinearLayout(this);
            form.setOrientation(LinearLayout.VERTICAL);
            form.setPadding(dp(20), dp(8), dp(20), 0);
            form.addView(text("Koordinat X (0–100)", 12, MUTED, true));
            EditText xInput = new EditText(this);
            xInput.setInputType(InputType.TYPE_CLASS_NUMBER);
            xInput.setSingleLine(true);
            xInput.setText(String.valueOf(point.optInt("position_x", 50)));
            form.addView(xInput);
            form.addView(text("Koordinat Y (0–100)", 12, MUTED, true), margin(0, 8, 0, 0));
            EditText yInput = new EditText(this);
            yInput.setInputType(InputType.TYPE_CLASS_NUMBER);
            yInput.setSingleLine(true);
            yInput.setText(String.valueOf(point.optInt("position_y", 50)));
            form.addView(yInput);
            new AlertDialog.Builder(this)
                    .setTitle("Edit titik pemain " + (pointIndex + 1))
                    .setView(form)
                    .setNegativeButton("Batal", null)
                    .setPositiveButton("Simpan", (dialog, which) -> {
                        try {
                            int x = Integer.parseInt(xInput.getText().toString().trim());
                            int y = Integer.parseInt(yInput.getText().toString().trim());
                            new NativeSquadRepository(activeSave).setFormationPosition(
                                    formationIndex, defensive, pointIndex, x, y);
                            Toast.makeText(this, "Koordinat formasi diperbarui.", Toast.LENGTH_SHORT).show();
                            showSquadScreen();
                        } catch (Exception error) {
                            Toast.makeText(this, "Gagal menyimpan titik: " + safeMessage(error), Toast.LENGTH_LONG).show();
                        }
                    }).show();
        } catch (Exception error) {
            Toast.makeText(this, "Titik formasi tidak dapat dibuka: " + safeMessage(error), Toast.LENGTH_LONG).show();
        }
    }

    private void showSquadSlotPicker(long gameplayerId, long serial) {
        final String[] labels = new String[23];
        for (int i = 0; i < 11; i++) labels[i] = "Starter " + (i + 1);
        for (int i = 11; i < 23; i++) labels[i] = "Cadangan " + (i - 10);
        new AlertDialog.Builder(this)
                .setTitle("Pilih posisi skuad")
                .setItems(labels, (dialog, which) -> {
                    try {
                        NativeSquadRepository repo = new NativeSquadRepository(activeSave);
                        repo.assignPlayerToSlot(gameplayerId, serial, which);
                        Toast.makeText(this, "Susunan skuad diperbarui.", Toast.LENGTH_SHORT).show();
                        showSquadScreen();
                    } catch (Exception error) {
                        Toast.makeText(this, "Gagal mengatur slot: " + safeMessage(error), Toast.LENGTH_LONG).show();
                    }
                }).show();
    }

    private void showPlayerEditor(String card, String playerName, int currentOverall, int currentNumber) {
        showPlayerProfile(card, "overview");
    }

    private void showPlayerProfile(String card, String tab) {
        if (activeSave == null) return;
        try {
            NativePlayerEditorRepository editor = new NativePlayerEditorRepository(activeSave);
            JSONObject player = editor.getPlayer(card);
            if (player == null) throw new IllegalStateException("Pemain tidak ditemukan");
            JSONArray loadedParams = player.optJSONArray("parameters");
            if (loadedParams == null) loadedParams = new JSONArray();
            // Keep the array reference effectively final for the editor click listeners.
            final JSONArray params = loadedParams;
            String name = player.optString("name", "Pemain");
            int overall = player.optInt("_overall", 0);
            int number = player.optInt("uniform_number", 0);
            ScrollView scroll = new ScrollView(this);
            scroll.setBackgroundColor(BG);
            LinearLayout page = new LinearLayout(this);
            page.setOrientation(LinearLayout.VERTICAL);
            page.setPadding(dp(16), dp(18), dp(16), dp(28));
            scroll.addView(page);

            LinearLayout header = panel();
            header.addView(text("PLAYER DETAILS", 11, ACCENT, true));
            header.addView(text(name, 24, TEXT, true), margin(0, 6, 0, 2));
            header.addView(text("OVR " + overall + "   •   No. " + number + "   •   " + card, 11, MUTED, false));
            page.addView(header, margin(0, 0, 0, 10));
            Button back = actionButton("‹  Kembali ke daftar pemain");
            back.setOnClickListener(v -> showPlayerList());
            page.addView(back, margin(0, 0, 0, 10));

            LinearLayout tabs = new LinearLayout(this);
            tabs.setOrientation(LinearLayout.HORIZONTAL);
            String[][] tabItems = {{"overview", "Overview"}, {"rating", "Rating"}, {"position", "Position"}, {"skills", "Skills"}, {"style", "Style"}};
            for (String[] item : tabItems) {
                Button b = actionButton(item[1]);
                b.setTextSize(11);
                b.setAlpha(tab.equals(item[0]) ? 1f : 0.62f);
                LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(0, dp(44), 1f);
                bp.setMargins(dp(2), 0, dp(2), dp(10));
                b.setOnClickListener(v -> showPlayerProfile(card, item[0]));
                tabs.addView(b, bp);
            }
            page.addView(tabs);

            if ("overview".equals(tab)) {
                LinearLayout summary = panel();
                summary.addView(text("PLAYER SUMMARY", 11, ACCENT, true));
                summary.addView(text("OVR  " + overall, 30, TEXT, true), margin(0, 6, 0, 4));
                summary.addView(text("Kaki dominan: " + (params.optInt(43, 0) == 1 ? "Kiri" : "Kanan")
                        + "   •   Tinggi: " + params.optInt(47, 0) + " cm   •   Berat: " + params.optInt(48, 0) + " kg", 12, MUTED, false));
                summary.addView(text("Posisi utama: " + positionName(params.optInt(0, 0)), 13, TEXT, true), margin(0, 10, 0, 0));
                page.addView(summary, margin(0, 0, 0, 9));
                addPlayerStatPanel(page, "Rating radar", new int[]{14,17,20,21,34,35}, new String[]{"Awareness", "Dribbling", "Finishing", "Low pass", "Speed", "Physical"}, params);
                addPlayerStatPanel(page, "Kondisi & data", new int[]{33,38,39,40,37,28}, new String[]{"Form", "Acceleration", "Jumping", "Stamina", "Kicking power", "Curl"}, params);
                Button edit = actionButton("Edit ringkasan pemain");
                edit.setOnClickListener(v -> showPlayerBasicEdit(card, name, overall, number));
                page.addView(edit, margin(0, 8, 0, 0));
            } else if ("rating".equals(tab)) {
                addPlayerStatPanel(page, "Attack", new int[]{14,17,18,19,20,27,28}, new String[]{"Attacking awareness", "Dribbling", "Ball control", "Tight possession", "Finishing", "Set pieces", "Curl"}, params);
                addPlayerStatPanel(page, "Passing", new int[]{21,22}, new String[]{"Low pass", "Lofted pass"}, params);
                addPlayerStatPanel(page, "Defending", new int[]{15,24,25,26}, new String[]{"Defensive awareness", "Tackling", "Aggression", "Defensive engagement"}, params);
                addPlayerStatPanel(page, "Physical", new int[]{34,38,35,36,37,39,40}, new String[]{"Speed", "Acceleration", "Physical contact", "Balance", "Kicking power", "Jumping", "Stamina"}, params);
                Button edit = actionButton("Edit atribut pemain");
                edit.setOnClickListener(v -> showPlayerAttributeEdit(card, params));
                page.addView(edit, margin(0, 8, 0, 0));
            } else if ("position".equals(tab)) {
                LinearLayout pos = panel();
                pos.addView(text("POSITION FIT", 11, ACCENT, true));
                pos.addView(text("Posisi terdaftar: " + positionName(params.optInt(0, 0)), 16, TEXT, true), margin(0, 8, 0, 8));
                String[] positions = {"GK","CB","LB","RB","DMF","CMF","AMF","LMF","RMF","LWF","RWF","SS","CF"};
                for (int i=0;i<positions.length;i++) {
                    int fit = params.optInt(i+1, 0);
                    pos.addView(text(positions[i] + "   •   " + (fit==2?"Natural":fit==1?"Playable":"Poor"), 13, fit==2?ACCENT:TEXT, true), margin(0, 3, 0, 3));
                }
                page.addView(pos);
                Button edit = actionButton("Edit posisi utama");
                edit.setOnClickListener(v -> showPlayerPositionEdit(card, params.optInt(0,0)));
                page.addView(edit, margin(0, 8, 0, 0));
            } else if ("skills".equals(tab)) {
                LinearLayout skills = panel();
                skills.addView(text("PLAYER SKILLS", 11, ACCENT, true));
                JSONArray list = player.optJSONArray("_skills");
                if (list == null || list.length()==0) skills.addView(text("Belum ada data skill pada save ini.", 13, MUTED, false), margin(0, 8, 0, 0));
                else for (int i=0;i<list.length();i++) skills.addView(text("◆  " + list.optString(i), 13, TEXT, true), margin(0, 7, 0, 0));
                page.addView(skills);
            } else {
                LinearLayout style = panel();
                style.addView(text("PLAYER STYLE", 11, ACCENT, true));
                JSONArray styles = player.optJSONArray("play_style");
                style.addView(text("Attack: " + (styles==null?"—":styles.optInt(0,0)), 14, TEXT, true), margin(0, 10, 0, 0));
                style.addView(text("Defending: " + (styles==null?"—":styles.optInt(1,0)), 14, TEXT, true), margin(0, 6, 0, 0));
                style.addView(text("Kaki dominan: " + (params.optInt(43,0)==1?"Kiri":"Kanan"), 13, MUTED, false), margin(0, 10, 0, 0));
                page.addView(style);
                Button edit = actionButton("Edit profil fisik");
                edit.setOnClickListener(v -> showPlayerPhysicalEdit(card, params));
                page.addView(edit, margin(0, 8, 0, 0));
            }
            setContentView(scroll);
        } catch (Exception error) {
            Toast.makeText(this, "Gagal membuka detail pemain: " + safeMessage(error), Toast.LENGTH_LONG).show();
        }
    }

    private void addPlayerStatPanel(LinearLayout page, String title, int[] indexes, String[] labels, JSONArray params) {
        LinearLayout box = panel();
        box.addView(text(title, 11, ACCENT, true));
        for (int i=0;i<indexes.length;i++) {
            int value = params.optInt(indexes[i], 0);
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView label = text(labels[i], 12, MUTED, false);
            row.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));
            row.addView(text(String.valueOf(value), 13, value>=85?ACCENT:TEXT, true));
            box.addView(row, margin(0, 8, 0, 0));
        }
        page.addView(box, margin(0, 0, 0, 9));
    }

    private String positionName(int id) {
        String[] names = {"GK","CB","LB","RB","DMF","CMF","AMF","LMF","RMF","LWF","RWF","SS","CF"};
        return id>=0 && id<names.length ? names[id] : "—";
    }

    private void showPlayerBasicEdit(String card, String name, int overall, int number) {
        LinearLayout form = new LinearLayout(this); form.setOrientation(LinearLayout.VERTICAL); form.setPadding(dp(18),dp(8),dp(18),0);
        EditText o = new EditText(this); o.setInputType(InputType.TYPE_CLASS_NUMBER); o.setText(String.valueOf(overall));
        EditText n = new EditText(this); n.setInputType(InputType.TYPE_CLASS_NUMBER); n.setText(String.valueOf(number));
        form.addView(text("Overall (0–150)",12,MUTED,true)); form.addView(o);
        form.addView(text("Nomor punggung (0–99)",12,MUTED,true)); form.addView(n);
        new AlertDialog.Builder(this).setTitle("Edit " + name).setView(form).setNegativeButton("Batal",null).setPositiveButton("Simpan",(d,w)->{
            try { NativePlayerEditorRepository repo=new NativePlayerEditorRepository(activeSave); repo.setOverall(card,Integer.parseInt(o.getText().toString())); repo.setUniformNumber(card,Integer.parseInt(n.getText().toString())); Toast.makeText(this,"Ringkasan pemain diperbarui. Ekspor save untuk menyimpan file.",Toast.LENGTH_LONG).show(); showPlayerProfile(card,"overview"); }
            catch(Exception e){Toast.makeText(this,"Gagal menyimpan: "+safeMessage(e),Toast.LENGTH_LONG).show();}
        }).show();
    }

    private void showPlayerAttributeEdit(String card, JSONArray params) {
        final int[] ids={14,17,18,20,21,22,34,35,37,38,40};
        final String[] labels={"Attacking awareness","Dribbling","Ball control","Finishing","Low pass","Lofted pass","Speed","Physical contact","Kicking power","Acceleration","Stamina"};
        LinearLayout form=new LinearLayout(this); form.setOrientation(LinearLayout.VERTICAL); form.setPadding(dp(18),dp(6),dp(18),0);
        EditText[] fields=new EditText[ids.length];
        for(int i=0;i<ids.length;i++){form.addView(text(labels[i]+" (0–120)",11,MUTED,true)); fields[i]=new EditText(this); fields[i].setSingleLine(true); fields[i].setInputType(InputType.TYPE_CLASS_NUMBER); fields[i].setText(String.valueOf(params.optInt(ids[i],0))); form.addView(fields[i]);}
        ScrollView sc=new ScrollView(this); sc.addView(form);
        new AlertDialog.Builder(this).setTitle("Edit atribut").setView(sc).setNegativeButton("Batal",null).setPositiveButton("Simpan",(d,w)->{
            try{int[] values=new int[ids.length];for(int i=0;i<ids.length;i++)values[i]=Integer.parseInt(fields[i].getText().toString());new NativePlayerEditorRepository(activeSave).setAttributes(card,ids,values);Toast.makeText(this,"Atribut diperbarui. Ekspor save untuk menyimpan file.",Toast.LENGTH_LONG).show();showPlayerProfile(card,"rating");}
            catch(Exception e){Toast.makeText(this,"Gagal menyimpan: "+safeMessage(e),Toast.LENGTH_LONG).show();}
        }).show();
    }

    private void showPlayerPositionEdit(String card, int current) {
        String[] names={"GK","CB","LB","RB","DMF","CMF","AMF","LMF","RMF","LWF","RWF","SS","CF"};
        new AlertDialog.Builder(this).setTitle("Pilih posisi utama").setSingleChoiceItems(names,current,(d,w)->{try{new NativePlayerEditorRepository(activeSave).setPosition(card,w);d.dismiss();showPlayerProfile(card,"position");}catch(Exception e){Toast.makeText(this,safeMessage(e),Toast.LENGTH_LONG).show();}}).setNegativeButton("Batal",null).show();
    }

    private void showPlayerPhysicalEdit(String card, JSONArray params) {
        LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);form.setPadding(dp(18),dp(8),dp(18),0);
        EditText h=new EditText(this),w=new EditText(this);h.setInputType(InputType.TYPE_CLASS_NUMBER);w.setInputType(InputType.TYPE_CLASS_NUMBER);h.setText(String.valueOf(params.optInt(47,175)));w.setText(String.valueOf(params.optInt(48,70)));
        form.addView(text("Tinggi (100–230 cm)",12,MUTED,true));form.addView(h);form.addView(text("Berat (40–150 kg)",12,MUTED,true));form.addView(w);
        new AlertDialog.Builder(this).setTitle("Profil fisik").setView(form).setNegativeButton("Batal",null).setPositiveButton("Simpan",(d,x)->{try{new NativePlayerEditorRepository(activeSave).setPhysicalProfile(card,Integer.parseInt(h.getText().toString()),Integer.parseInt(w.getText().toString()),params.optInt(43,0));showPlayerProfile(card,"style");}catch(Exception e){Toast.makeText(this,"Gagal menyimpan: "+safeMessage(e),Toast.LENGTH_LONG).show();}}).show();
    }

    // ------------------------------------------------------------------ Tema klub

    /** Klub aktif: summary.team dari save (sama seperti baseline), cadangan klub terakhir yang diingat. */
    private long currentTeamId() {
        if (activeSave != null) {
            try {
                JSONObject summary = activeSave.getSummary();
                if (summary != null && summary.has("team")) {
                    long id = summary.optLong("team", -1);
                    if (id >= 0) {
                        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putLong(PREF_LAST_TEAM, id).apply();
                        return id;
                    }
                }
            } catch (Exception ignored) { }
        }
        return getSharedPreferences(PREFS, MODE_PRIVATE).getLong(PREF_LAST_TEAM, -1);
    }

    private JSONObject themePicks() {
        try {
            return new JSONObject(getSharedPreferences(PREFS, MODE_PRIVATE).getString(PREF_THEME_PICKS, "{}"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private String pickedColor(long team) {
        String v = themePicks().optString(String.valueOf(team), "");
        return ThemeManager.isHex(v) ? v.toLowerCase(java.util.Locale.ROOT) : "";
    }

    private void savePickedColor(long team, String hexOrEmpty) {
        try {
            JSONObject picks = themePicks();
            if (hexOrEmpty == null || hexOrEmpty.isEmpty()) picks.remove(String.valueOf(team));
            else picks.put(String.valueOf(team), hexOrEmpty);
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(PREF_THEME_PICKS, picks.toString()).apply();
        } catch (Exception ignored) { }
    }

    /** Hitung palet untuk klub aktif lalu pasang ke warna aplikasi dan bar sistem. */
    private void applyTheme() {
        long team = currentTeamId();
        ThemeManager.Palette p = team < 0 ? ThemeManager.defaultPalette()
                : ThemeManager.forClub(team, pickedColor(team));
        BG = p.bg;
        PANEL = p.card;
        TEXT = p.tx;
        MUTED = p.mut;
        ACCENT = p.ac;
        ACCENT2 = p.ac2;
        LINE = p.line;
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
    }

    /** Pengaturan native awal: tema, reset tampilan, info aplikasi. Bahasa, audio, dan PRO belum dipindahkan. */
    private void showSettingsScreen() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(20), dp(18), dp(24));
        scroll.addView(page);
        page.addView(text("PENGATURAN", 12, ACCENT, true));
        Button back = actionButton("Kembali ke Beranda");
        back.setOnClickListener(v -> { setContentView(buildRoot()); refreshSaveSummary(); });
        page.addView(back, margin(0, 10, 0, 14));

        LinearLayout themeBox = panel();
        themeBox.addView(text("Tema & warna klub", 16, TEXT, true));
        themeBox.addView(text("Pilih warna tampilan. Otomatis mengikuti klub di save.", 12, MUTED, false), margin(0, 4, 0, 10));
        Button openTheme = actionButton("Buka pemilih tema");
        openTheme.setOnClickListener(v -> showThemeScreen());
        themeBox.addView(openTheme, matchWrap());
        Button resetTheme = actionButton("Reset semua pilihan warna");
        resetTheme.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Reset tema")
                .setMessage("Semua pilihan warna klub dihapus dan tampilan kembali otomatis. Save tidak diubah.")
                .setPositiveButton("Reset", (d, w) -> {
                    getSharedPreferences(PREFS, MODE_PRIVATE).edit().remove(PREF_THEME_PICKS).apply();
                    applyTheme();
                    showSettingsScreen();
                    Toast.makeText(this, "Pilihan warna direset.", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Batal", null)
                .show());
        LinearLayout.LayoutParams resetParams = matchWrap();
        resetParams.topMargin = dp(8);
        themeBox.addView(resetTheme, resetParams);
        page.addView(themeBox, margin(0, 0, 0, 12));

        LinearLayout about = panel();
        about.addView(text("Tentang aplikasi", 16, TEXT, true));
        String version = "tidak diketahui";
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) { }
        about.addView(text("KeeyX Native • versi " + version, 13, TEXT, false), margin(0, 6, 0, 4));
        about.addView(text("Belum dipindahkan ke native: bahasa Indonesia/English, audio & musik, VIP/PRO, dan pembaruan. Fitur itu menyusul bertahap.", 12, MUTED, false));
        page.addView(about, margin(0, 0, 0, 12));
        setContentView(scroll);
    }

    /** Pemilih warna tema (Pengaturan > Warna tema di baseline): Otomatis, warna klub, warna lain. */
    private void showThemeScreen() {
        final long team = currentTeamId();
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(20), dp(18), dp(24));
        scroll.addView(page);
        page.addView(text("TEMA", 12, ACCENT, true));
        Button back = actionButton("Kembali ke Beranda");
        back.setOnClickListener(v -> { setContentView(buildRoot()); refreshSaveSummary(); });
        page.addView(back, margin(0, 10, 0, 14));

        if (team < 0) {
            LinearLayout box = panel();
            box.addView(text("Warna tema", 17, TEXT, true));
            box.addView(text("Impor save terlebih dahulu. Warna tema mengikuti klub di dalam save dan disimpan per klub.", 12, MUTED, false), margin(0, 6, 0, 0));
            page.addView(box, margin(0, 0, 0, 12));
            setContentView(scroll);
            return;
        }

        String picked = pickedColor(team);
        LinearLayout box = panel();
        box.addView(text("Warna tema", 17, TEXT, true));
        box.addView(text("Mengubah warna seluruh tampilan: latar, kartu, dan garis. Disimpan untuk klub ini (ID " + team + ").", 12, MUTED, false), margin(0, 6, 0, 10));
        box.addView(text(picked.isEmpty() ? "Sekarang: Otomatis (warna klub)" : "Sekarang: " + picked.toUpperCase(java.util.Locale.ROOT), 13, TEXT, true));
        page.addView(box, margin(0, 0, 0, 12));

        Button auto = actionButton("Otomatis — ikut warna logo klub");
        auto.setOnClickListener(v -> { savePickedColor(team, ""); applyTheme(); showThemeScreen(); });
        page.addView(auto, margin(0, 0, 0, 12));

        java.util.List<String> clubColors = ThemeManager.clubSwatches(team);
        if (clubColors.isEmpty()) {
            page.addView(text("Klub ini belum punya tabel warna. Gunakan warna lain di bawah.", 12, MUTED, false), margin(2, 0, 0, 10));
        } else {
            page.addView(text("WARNA KLUB", 11, MUTED, true), margin(2, 0, 0, 8));
            page.addView(swatchRow(team, clubColors, picked), margin(0, 0, 0, 12));
        }
        page.addView(text("WARNA LAIN", 11, MUTED, true), margin(2, 0, 0, 8));
        page.addView(swatchRow(team, ThemeManager.otherSwatches(team), picked), margin(0, 0, 0, 12));
        setContentView(scroll);
    }

    private View swatchRow(long team, java.util.List<String> colors, String picked) {
        HorizontalScrollView holder = new HorizontalScrollView(this);
        holder.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        for (String c : colors) {
            View dot = new View(this);
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(ThemeManager.hex(c));
            boolean on = c.equalsIgnoreCase(picked);
            d.setStroke(dp(on ? 3 : 1), on ? TEXT : LINE);
            dot.setBackground(d);
            dot.setContentDescription(c);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(44), dp(44));
            lp.setMargins(0, 0, dp(12), 0);
            dot.setOnClickListener(v -> { savePickedColor(team, c); applyTheme(); showThemeScreen(); });
            row.addView(dot, lp);
        }
        holder.addView(row);
        return holder;
    }

    private void openSavePicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/octet-stream", "application/gzip", "application/json"});
        startActivityForResult(intent, REQUEST_OPEN_SAVE);
    }

    private void exportSavePicker() {
        if (activeSave == null) {
            Toast.makeText(this, "Buka file save terlebih dahulu.", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/octet-stream");
        intent.putExtra(Intent.EXTRA_TITLE, "KeeyX-save.imlsave");
        startActivityForResult(intent, REQUEST_EXPORT_SAVE);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == REQUEST_OPEN_SAVE) importSave(uri);
        else if (requestCode == REQUEST_EXPORT_SAVE) exportSave(uri);
    }

    private void importSave(Uri uri) {
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IllegalStateException("File tidak dapat dibuka.");
            SaveFileCodec.SaveDocument loaded = SaveFileCodec.read(input);
            // Validate repository construction before replacing the currently loaded document.
            NativeSaveRepository repository = new NativeSaveRepository(loaded);
            activeSave = loaded;
            int players = repository.getPlayerCount();
            int rows = repository.getTotalRows();
            int schema = repository.getSchemaVersion();
            applyTheme();
            setContentView(buildRoot());
            saveStatus.setText("Save berhasil dibuka");
            saveDetails.setText("Schema " + schema + " • " + players + " data pemain • " + rows + " total baris tabel");
            Toast.makeText(this, "Save berhasil diimpor.", Toast.LENGTH_SHORT).show();
        } catch (Exception error) {
            Toast.makeText(this, "Gagal membuka save: " + safeMessage(error), Toast.LENGTH_LONG).show();
        }
    }

    private void exportSave(Uri uri) {
        try (OutputStream output = getContentResolver().openOutputStream(uri, "w")) {
            if (output == null) throw new IllegalStateException("Lokasi ekspor tidak dapat dibuka.");
            SaveFileCodec.write(activeSave, output);
            Toast.makeText(this, "Save berhasil diekspor.", Toast.LENGTH_SHORT).show();
        } catch (Exception error) {
            Toast.makeText(this, "Gagal ekspor save: " + safeMessage(error), Toast.LENGTH_LONG).show();
        }
    }

    private void refreshSaveSummary() {
        if (activeSave == null && saveStatus != null) {
            saveStatus.setText("Belum ada save yang dibuka.");
            saveDetails.setText("Impor file .imlsave untuk membaca data save.");
        }
    }

    private String safeMessage(Exception error) {
        String message = error.getMessage();
        return message == null || message.trim().isEmpty() ? error.getClass().getSimpleName() : message;
    }

    private Button actionButton(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextColor(ThemeManager.onColor(ACCENT));
        button.setTextSize(14);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(ACCENT);
        bg.setCornerRadius(dp(12));
        button.setBackground(bg);
        button.setPadding(dp(12), dp(8), dp(12), dp(8));
        return button;
    }

    private LinearLayout panel() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(15), dp(16), dp(15));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(PANEL);
        bg.setStroke(dp(1), LINE);
        bg.setCornerRadius(dp(16));
        box.setBackground(bg);
        return box;
    }
    private TextView text(String value, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }
    private LinearLayout.LayoutParams margin(int l, int top, int r, int bottom) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(dp(l), dp(top), dp(r), dp(bottom));
        return p;
    }
    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(-1, -2);
    }
    private int dp(float value) { return (int) (value * getResources().getDisplayMetrics().density + 0.5f); }
}
