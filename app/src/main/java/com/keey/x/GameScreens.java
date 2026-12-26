package com.keey.x;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.os.Build;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Typeface;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.TreeSet;
import java.util.List;
import java.util.Locale;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.Map;

/**
 * Isi setiap tab pada kerangka game (Beranda, Klub, Musim, Perkembangan, Keuangan, Pelatih,
 * Editor, Pengaturan). Semua angka dibaca dari save aktif; pengeditan memakai repository yang
 * sama dengan editor native (NativeCareerRepository).
 */
public final class GameScreens implements GameShell.Renderer {
    public interface Host {
        Activity activity();
        SaveFileCodec.SaveDocument save();
        /** True only while an Offline career surface is active; Online roster/player data is immutable. */
        default boolean offlineCareerActive() { return save() != null; }
        /** Layar lama: transfer, contract, finance, squad, settings, theme, music, account, wallet. */
        void legacy(String key);
        CareerScreens career();
        void openSave();
        void exportSave();
        default void pickSaveFolder() { }
        default void openSaveUri(android.net.Uri uri) { }

        /** Pemasang mod PES 2018: pilih folder tujuan / zip mod. */
        void pickModTree();
        void pickModZip();
        /** Pemilih file .zip/.rar untuk Data Pack; hasil ke onDataPackFile. */
        void pickDataPack(DataPackManager.Pack pack);
        /** Warna klub terpilih untuk tema ("" = otomatis dari logo). */
        String clubColor();
        void setClubColor(String hexOrEmpty);
        /** Hitung ulang palet tema (dipanggil setelah status VIP berubah). */
        default void reapplyTheme() { }
        /** Pemutar musik: pilih berkas audio / impor cadangan playlist (.json). */
        void pickMusicFiles();
        void languagePicker();
        /** Isi dompet KeeyX (logika lama, dipasang di tab). */
        View walletView();
        void authNotConfigured();
        void vipPayments();
        /** Dialog beli/jual pemain (MainActivity); setelah selesai tab Pasar dimuat ulang. */
        void transferBuy(String playerId, String name, boolean freeAgent);
        void transferSell(String playerId, String name, long clubId, double suggestedFee);
        void pickPlaylistJson();
        /** Pilih gambar dari HP untuk tombol volume melayang. */
        void pickVolumeImage();
        /** Pasang dokumen save baru sebagai save aktif (karier baru). */
        void loadDocument(SaveFileCodec.SaveDocument document);
        /** Cloud save client uses the currently verified account session; null means not signed in/configured. */
        default NativeCloudSaveApiClient cloudSaveApi() { return null; }
        /** Capture a fresh token on a background thread; cloud operations pin it for their full lifetime. */
        default String prepareCloudAccessToken() { return null; }
        default String cloudAccountId() { return null; }
        default NativeCloudSaveCoordinator.SessionSnapshot captureCloudSession() { return null; }
        default boolean isCloudSessionCurrent(NativeCloudSaveCoordinator.SessionSnapshot session) { return false; }
        default NativeCloudSaveApiClient cloudSaveApi(String capturedAccessToken) { return cloudSaveApi(); }
        default boolean isCurrentSave(SaveFileCodec.SaveDocument document, int changeCount) {
            return document != null && document.changeCount() == changeCount;
        }
        /** Persist downloaded Cloud data in an encrypted recovery journal before activation. */
        default boolean stageCloudRestore(SaveFileCodec.SaveDocument document, String accountId, long revision) throws Exception { return false; }
        /** Remove a staged Cloud restore when final session/local-state checks reject it. */
        default void clearCloudRestoreStage() { }
    }

    private final Host host;
    private final GameShell shell;
    private final Activity a;
    private KxUi ui;
    private boolean land;
    private NativeCareerRepository repo;
    private SeasonData sd;
    private NativeCareerRepository photoRepo;
    private final HashMap<String, String> playerPhotoIds = new HashMap<>();
    private String playerFilter = "Semua", playerSort = "Squad", contractSort = "Habis", playerQuery = "";
    private String selectedPlayerCard;
    private String gameSort = "Slot";
    private Boolean gameSortDesc = null;
    private Boolean playerDesc = null;
    private int fixtureRound = -1, euroMd = -1;
    private long leagueSel = -1;
    private String euroSel;
    private String pitchSel;
    private long databaseTeamLeague = -1;
    private String databaseTeamQuery = "";
    private final ExecutorService leagueExecutor = Executors.newSingleThreadExecutor();
    private final Handler leagueMain = new Handler(Looper.getMainLooper());

    public GameScreens(Host host, GameShell shell) {
        this.host = host;
        this.shell = shell;
        this.a = host.activity();
    }

    @Override public View render(String section, String tab) {
        ui = shell.ui();
        int viewportWidth = a.getResources().getDisplayMetrics().widthPixels;
        land = shell.isLandscape()
                && UiLayoutPolicy.useColumns(viewportWidth, ui.density, 2);
        SaveFileCodec.SaveDocument d = host.save();
        if ("mode-select".equals(section)) return NativeModeSelector.build(a,
                new int[]{ui.BG, ui.PANEL, ui.TEXT, ui.MUTED, ui.ACCENT, ui.ACCENT2, ui.LINE},
                shell.isLandscape(),
                mode -> {
                    if ("legacy".equals(mode)) shell.open("ml", "Menu");
                    else if ("league".equals(mode)) shell.open("league", "Beranda");
                    else if ("majesty".equals(mode)) shell.open("majesty", "Beranda");
                },
                v -> host.languagePicker());
        if (d == null && !"settings".equals(section) && !"database".equals(section)
                && !"mods".equals(section) && !"ml".equals(section)
                && !"chat".equals(section)
                && !"home/Online".equals(section + "/" + tab)
                && !"league".equals(section) && !"majesty".equals(section)
                && !"more".equals(section)) return welcome();
        try {
            if (d != null) {
                repo = NativeCareerRepository.of(d);
                sd = SeasonData.of(repo);
            }
            if ("ml".equals(section)) return masterLeague(tab);
            if ("league".equals(section)) return onlineLeagueWorld();
            if ("majesty".equals(section)) return majestyWorld();
            switch (section + "/" + tab) {
                case "home/Ikhtisar": return home();
                case "home/Online": return onlineScreen();
                case "chat/Dunia": return KxWorldChatScreen.build(a, ui);
                case "more/Lainnya": return KxMoreMenu.build(a, ui, (destination, destinationTab) ->
                        shell.open(destination, destinationTab));
                case "players/Pemain": return playersTable();
                case "database/Pemain": return d == null ? databaseNeedsSave("Pemain") : playersTable();
                case "database/Tim": return d == null ? databaseNeedsSave("Tim") : databaseTeams();
                case "database/Liga": return d == null ? databaseNeedsSave("Liga") : databaseLeagues();
                case "database/Kompetisi": return d == null ? databaseNeedsSave("Kompetisi") : databaseCompetitions();
                case "database/Lainnya": return dataPack();
                case "mods/Mod PES": return modPes();
                case "mods/Aset 3D": return KxBodyAssetsScreen.build(a, ui);
                case "tactics/Taktik": return tacticsScreen();
                case "hist/Riwayat": return honors();
                case "hist/Penghargaan": host.career().showHistory(); return null;
                case "club/Ikhtisar": return clubOverview();
                case "club/Skuad": return squad();
                case "club/Taktik": return tacticsScreen();
                case "club/Pemain": return playersTable();
                case "club/Kontrak": return contractsTable();
                case "club/Penghargaan": return honors();
                case "transfer/Pasar": return transferMarket();
                case "transfer/Kontrak": return contractsTable();
                case "dev/Catatan": return growthLog();
                case "dev/Akademi": return academy();
                case "dev/Latihan": return training();
                case "finance/Ikhtisar": return financeOverview();
                case "finance/Gaji": return wages();
                case "finance/Dana":
                    if (!VipStatus.active(a)) return vipLocked(NativeVipAccessPolicy.Feature.ADVANCED_CLUB_EDITOR);
                    host.career().showMoney();
                    return null;
                case "finance/Riwayat": return financeHistory();
                case "coach/Profil": return coachProfile();
                case "coach/Dompet": return walletView();
                case "season/Klasemen": return standings();
                case "season/Jadwal": return fixtures();
                case "season/Statistik": return statBoards();
                case "season/Liga": return otherLeagues();
                case "season/Eropa": return europe();
                case "editor/Pemain": host.career().showPlayers(); return null;
                case "editor/Aksi cepat": return quickActions();
                case "editor/Formasi": return formationEditor();
                case "editor/Bersihkan": host.career().showHistory(); return null;
                case "settings/Umum": return generalSettings();
                case "settings/Tampilan": return displaySettings();
                case "settings/Kontrol": return controlsSettings();
                case "settings/Audio": return audioSettings();
                case "settings/Penyimpanan": return saveManager();
                case "settings/Online": return accountScreen();
                case "settings/Update": return updateScreen();
                case "settings/Tentang": return aboutScreen();
                case "settings/Save": return saveManager();
                case "settings/VIP": return vipScreen();
                case "settings/Aset": return KxBodyAssetsScreen.build(a, ui);
                case "settings/Tema": return themeSettings();
                case "settings/Musik": return musicScreen();
                case "settings/Tombol volume": return volumeScreen();
                case "settings/Akun": return accountScreen();
                case "settings/Wallet": return host.walletView();
                default: return home();
            }
        } catch (Exception e) {
            return error(e);
        }
    }

    private View worldLanding(String world, String heading, String description, String boundary) {
        LinearLayout page = newPage();
        LinearLayout panel = ui.section(world, null);
        panel.addView(ui.text(heading, 22, ui.TEXT, true));
        panel.addView(ui.text(description, 14, ui.MUTED, false));
        panel.addView(ui.text(boundary, 12, ui.MUTED, false));
        panel.addView(ui.text("Layar ini adalah kerangka awal. Integrasi data dan fitur kompetisi belum diaktifkan pada tahap UI ini.", 12, ui.MUTED, false));
        page.addView(panel);
        return wrap(page);
    }

    // =================================================================== util

    private LinearLayout newPage() {
        LinearLayout p = ui.vbox();
        // Main content follows the reference 14dp inset; the shell reserves 88dp for the fixed dock.
        p.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(16));
        return p;
    }

    /** Hero halaman: identitas, konteks, metadata, dan aksen klub yang konsisten di portrait/landscape. */
    private void addPageIntro(LinearLayout page, String section, String title, String subtitle, String meta) {
        FrameLayout intro = new FrameLayout(a);
        android.graphics.drawable.GradientDrawable background = new android.graphics.drawable.GradientDrawable();
        background.setColor(ui.BG2);
        background.setCornerRadius(ui.dp(3));
        background.setStroke(Math.max(1, ui.dp(1)), KxUi.alpha(ui.LINE, 0.92f));
        intro.setBackground(background);
        intro.setClipToOutline(true);
        intro.setElevation(0);

        LinearLayout body = ui.hbox();
        body.setGravity(Gravity.CENTER_VERTICAL);
        body.setPadding(ui.dp(12), ui.dp(10), ui.dp(10), ui.dp(10));
        LinearLayout copy = ui.vbox();

        LinearLayout eyebrowRow = ui.hbox();
        TextView eyebrow = ui.caps(section, 9.5f, ui.ACCENT);
        eyebrow.setLetterSpacing(0.12f);
        eyebrow.setMaxLines(1);
        eyebrow.setEllipsize(android.text.TextUtils.TruncateAt.END);
        eyebrowRow.addView(eyebrow, new LinearLayout.LayoutParams(0, -2, 1f));
        if (meta != null && !meta.trim().isEmpty()) {
            TextView badge = ui.chip(meta, ui.TEXT, KxUi.alpha(ui.ACCENT, 0.16f));
            badge.setTextSize(9.5f);
            badge.setMaxLines(1);
            badge.setEllipsize(android.text.TextUtils.TruncateAt.END);
            eyebrowRow.addView(badge, new LinearLayout.LayoutParams(-2, -2));
        }
        copy.addView(eyebrowRow);

        TextView heading = ui.text(title, land ? 21 : 19, ui.TEXT, true);
        heading.setMaxLines(2);
        heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
        copy.addView(heading, ui.margins(0, 5, 0, 0));

        TextView detail = ui.text(subtitle, 12, ui.MUTED, false);
        detail.setLineSpacing(ui.dp(1), 1f);
        detail.setMaxLines(3);
        detail.setEllipsize(android.text.TextUtils.TruncateAt.END);
        copy.addView(detail, ui.margins(0, 4, 0, 0));
        body.addView(copy, new LinearLayout.LayoutParams(0, -2, 1f));

        FrameLayout emblem = new FrameLayout(a);
        emblem.setBackground(ui.rect(KxUi.alpha(ui.ACCENT, 0.12f), 3,
                KxUi.alpha(ui.ACCENT, 0.36f)));
        String source = section == null ? "" : section.toUpperCase(Locale.ROOT);
        String icon = source.contains("PEMAIN") ? "person"
                : source.contains("DATABASE") || source.contains("DATA PACK") ? "open"
                : source.contains("MOD") || source.contains("ASET") || source.contains("EDITOR") ? "editor"
                : source.contains("TAKTIK") || source.contains("FORMASI") ? "pitch"
                : source.contains("MAJESTY") || source.contains("GLOBAL") || source.contains("SEJARAH") ? "starf"
                : source.contains("LEAGUE") || source.contains("MUSIM") || source.contains("MATCH") ? "trophy"
                : source.contains("TRANSFER") ? "transfer"
                : source.contains("KEUANGAN") || source.contains("GAJI") ? "finance"
                : source.contains("PENGATURAN") ? "settings"
                : source.contains("PELATIH") ? "coach"
                : source.contains("KLUB") || source.contains("LEGACY") ? "club" : "home";
        KxIconView mark = new KxIconView(a, icon, ui.ACCENT);
        emblem.addView(mark, new FrameLayout.LayoutParams(ui.dp(30), ui.dp(30), Gravity.CENTER));
        LinearLayout.LayoutParams emblemLp = new LinearLayout.LayoutParams(ui.dp(42), ui.dp(42));
        emblemLp.leftMargin = ui.dp(12);
        body.addView(emblem, emblemLp);

        View rail = new View(a);
        rail.setBackgroundColor(ui.ACCENT);
        intro.addView(rail, new FrameLayout.LayoutParams(ui.dp(3), -1, Gravity.START));
        intro.addView(body, new FrameLayout.LayoutParams(-1, -2));
        page.addView(intro, ui.margins(0, 0, 0, 9));
    }

    private View wrap(LinearLayout page) { return ui.scroller(page); }

    /** LayoutParams ukuran tetap (px) dengan margin kiri/kanan dalam dp. */
    private LinearLayout.LayoutParams sized(int wPx, int hPx, int leftDp, int rightDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(wPx, hPx);
        p.leftMargin = ui.dp(leftDp);
        p.rightMargin = ui.dp(rightDp);
        p.gravity = Gravity.CENTER_VERTICAL;
        return p;
    }

    private View error(Exception e) {
        LinearLayout p = newPage();
        LinearLayout box = ui.section("TIDAK BISA DITAMPILKAN", null);
        String m = e.getMessage();
        box.addView(ui.text(m == null ? e.getClass().getSimpleName() : m, 13, ui.MUTED, false));
        p.addView(box);
        return wrap(p);
    }

    private CrestView crest(long id, int sizeDp) {
        CrestView v = new CrestView(a);
        // Ukuran dipasang sebelum bind supaya logo didekode seukuran yang dibutuhkan.
        v.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(sizeDp), ui.dp(sizeDp)));
        ClubCrests.get(a).bind(v, id, sd == null ? "" : sd.clubName(id));
        return v;
    }

    private void toast(String m) { KxToast.make(a, m, Toast.LENGTH_SHORT).show(); }

    /** Baris tombol pilihan (chip) yang bisa digulir. */
    private View chipRow(String[] items, String selected, ChipListener l) {
        LinearLayout row = ui.hbox();
        for (String it : items) {
            boolean on = it.equals(selected);
            TextView c = ui.text(it, 12, on ? ui.ON_ACCENT : ui.TEXT, true);
            c.setGravity(Gravity.CENTER);
            c.setPadding(ui.dp(16), ui.dp(10), ui.dp(16), ui.dp(10));
            c.setBackground(ui.rect(on ? ui.ACCENT : ui.PANEL2, 18, on ? 0 : ui.LINE));
            c.setOnClickListener(v -> l.pick(it));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = ui.dp(6);
            row.addView(c, lp);
        }
        return ui.hscroll(row);
    }

    private interface ChipListener { void pick(String item); }

    // ------------------------------------------------------------------ tabel

    private final class Table {
        final List<Object[]> cols = new ArrayList<>(); // {label, weight(Float), dp(Integer), gravity, landOnly}
        final LinearLayout box = ui.vbox();
        int rowIndex = 0;

        Table col(String label, float weight, int gravity) { cols.add(new Object[]{label, weight, 0, gravity, false}); return this; }
        Table fixed(String label, int dp, int gravity) { cols.add(new Object[]{label, 0f, dp, gravity, false}); return this; }
        Table landOnly() { cols.get(cols.size() - 1)[4] = true; return this; }

        boolean visible(int i) { return land || !((Boolean) cols.get(i)[4]); }

        Table header() {
            LinearLayout h = ui.hbox();
            h.setBackgroundColor(ui.BG2);
            h.setPadding(ui.dp(8), ui.dp(7), ui.dp(8), ui.dp(7));
            for (int i = 0; i < cols.size(); i++) {
                if (!visible(i)) continue;
                TextView t = ui.caps((String) cols.get(i)[0], 10, ui.ACCENT);
                t.setSingleLine(true);
                t.setGravity((Integer) cols.get(i)[3]);
                h.addView(t, params(i));
            }
            box.addView(h);
            box.addView(ui.divider());
            return this;
        }

        LinearLayout.LayoutParams params(int i) {
            int dp = (Integer) cols.get(i)[2];
            LinearLayout.LayoutParams p = dp > 0 ? new LinearLayout.LayoutParams(ui.dp(dp), -2)
                    : new LinearLayout.LayoutParams(0, -2, (Float) cols.get(i)[1]);
            p.gravity = Gravity.CENTER_VERTICAL;
            return p;
        }

        LinearLayout row(boolean highlight, int barColor, View... cells) {
            FrameLayout frame = new FrameLayout(a);
            LinearLayout r = ui.hbox();
            r.setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(6));
            r.setMinimumHeight(ui.dp(44));
            for (int i = 0; i < cols.size() && i < cells.length; i++) {
                if (!visible(i) || cells[i] == null) { if (!visible(i)) continue; r.addView(new View(a), params(i)); continue; }
                View c = cells[i];
                if (c instanceof TextView) ((TextView) c).setGravity((Integer) cols.get(i)[3] | Gravity.CENTER_VERTICAL);
                if (c.getParent() != null) continue;
                LinearLayout.LayoutParams p = params(i);
                if (!(c instanceof TextView)) {
                    LinearLayout holder = ui.hbox();
                    holder.setGravity((Integer) cols.get(i)[3] | Gravity.CENTER_VERTICAL);
                    holder.addView(c, new LinearLayout.LayoutParams(c instanceof LinearLayout ? -1 : -2, -2));
                    r.addView(holder, p);
                } else {
                    r.addView(c, p);
                }
            }
            int stripe = (rowIndex++ & 1) == 0 ? ui.PANEL : ui.BG2;
            r.setBackgroundColor(highlight ? KxUi.alpha(ui.ACCENT, 0.22f) : stripe);
            frame.addView(r, new FrameLayout.LayoutParams(-1, -2));
            if (barColor != 0) {
                View bar = new View(a);
                bar.setBackgroundColor(barColor);
                FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(ui.dp(3), -1);
                bl.gravity = Gravity.START;
                frame.addView(bar, bl);
            }
            box.addView(frame);
            box.addView(ui.divider());
            return r;
        }
    }

    private TextView cell(String s, int color, boolean bold) {
        TextView t = ui.single(s, 13, color, bold);
        return t;
    }

    private TextView cellNum(String s, int color) {
        TextView t = ui.num(s, 15, color);
        t.setSingleLine(true);
        return t;
    }

    /** Nama klub + lambang dalam satu sel. */
    private View clubCell(long id, boolean bold) {
        LinearLayout l = ui.hbox();
        l.addView(crest(id, 26));
        TextView t = ui.single(sd.clubName(id), 13.5f, ui.TEXT, bold);
        t.setPadding(ui.dp(10), 0, 0, 0);
        l.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        return l;
    }

    private View formBoxes(String form, int size) {
        LinearLayout l = ui.hbox();
        for (int i = 0; i < form.length(); i++) {
            TextView b = ui.formBox(form.charAt(i), size);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ui.dp(size), ui.dp(size));
            p.rightMargin = ui.dp(3);
            l.addView(b, p);
        }
        return l;
    }

    private View saveFolderCard() {
        LinearLayout card = idxCard("Save di folder");
        String raw = a.getSharedPreferences("kx_save_folder", Context.MODE_PRIVATE).getString("tree_uri", "");
        android.net.Uri tree = null;
        try { if (!raw.isEmpty()) tree = android.net.Uri.parse(raw); } catch (RuntimeException ignored) { }
        android.widget.Button pick = ui.button(tree == null ? "Pilih folder simpan" : "Ganti folder", false);
        pick.setOnClickListener(v -> host.pickSaveFolder());
        card.addView(pick, ui.match());
        if (tree != null) {
            card.addView(ui.text(saveFolderLabel(tree), 11.5f, ui.MUTED, false), ui.margins(0, 5, 0, 2));
            java.util.List<SaveFolderItem> entries = listSaveFolder(tree);
            int count = Math.min(5, entries.size());
            for (int i = 0; i < count; i++) {
                SaveFolderItem entry = entries.get(i);
                LinearLayout row = ui.hbox(); row.setGravity(Gravity.CENTER_VERTICAL);
                row.addView(ui.text(entry.name, 12, ui.TEXT, true), new LinearLayout.LayoutParams(0, -2, 1f));
                android.widget.Button open = ui.button("Buka", false);
                open.setOnClickListener(v -> host.openSaveUri(entry.uri));
                row.addView(open);
                card.addView(row, ui.margins(0, 4, 0, 0));
            }
            if (entries.size() > count) card.addView(ui.text("+" + (entries.size()-count) + " file lainnya · lihat Pengaturan > Save", 10.5f, ui.MUTED, false), ui.margins(0, 4, 0, 0));
            if (entries.isEmpty()) card.addView(ui.text("Belum ada file .Xsave di folder ini.", 11.5f, ui.MUTED, false), ui.margins(0, 5, 0, 0));
        } else card.addView(ui.text("Pilih folder agar file karier mudah ditemukan.", 11.5f, ui.MUTED, false), ui.margins(0, 5, 0, 0));
        return card;
    }

    // =================================================================== SELAMAT DATANG

    /** Layar awal tanpa save, persis index.html: kotak "Buka file save", kartu menu, Cara pakai. */

    /** Tiga dunia utama mengikuti kartu Beranda pada referensi UI; setiap kartu membuka modul sebenarnya. */
    private void addWorldCards(LinearLayout page) {
        LinearLayout group = ui.vbox();
        LinearLayout heading = ui.hbox();
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.addView(ui.caps("THREE WORLDS · ONE UNIVERSE", 10.5f, ui.ACCENT),
                new LinearLayout.LayoutParams(0, -2, 1f));
        heading.addView(ui.single("3 MODE", 9.5f, ui.MUTED, true));
        group.addView(heading, ui.margins(0, 0, 0, 9));
        LinearLayout row = ui.hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(worldTile("trophy", "X LEGACY", "Karier", ui.ACCENT,
                () -> shell.open("ml", "Menu")), new LinearLayout.LayoutParams(0, ui.dp(94), 1f));
        row.addView(worldTile("trophy", "X LEAGUE", "Kompetisi", 0xFF55C8FF,
                () -> shell.open("league", "Beranda")), new LinearLayout.LayoutParams(0, ui.dp(94), 1f));
        row.addView(worldTile("starf", "X MAJESTY", "Peringkat", 0xFFFFC85A,
                () -> shell.open("majesty", "Beranda")), new LinearLayout.LayoutParams(0, ui.dp(94), 1f));
        for (int i = 0; i < row.getChildCount(); i++) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) row.getChildAt(i).getLayoutParams();
            if (i > 0) lp.leftMargin = ui.dp(7);
            row.getChildAt(i).setLayoutParams(lp);
        }
        group.addView(row);
        page.addView(group, ui.margins(0, 0, 0, 14));
    }

    private View worldTile(String icon, String title, String subtitle, int accent, Runnable action) {
        LinearLayout tile = ui.vbox();
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(ui.dp(5), ui.dp(8), ui.dp(5), ui.dp(7));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{KxUi.alpha(accent, 0.22f), KxUi.alpha(ui.PANEL, 0.98f)});
        bg.setCornerRadius(ui.dp(12));
        bg.setStroke(Math.max(1, ui.dp(1)), KxUi.alpha(accent, 0.76f));
        tile.setBackground(ui.ripple(bg, 12));
        FrameLayout iconPlate = new FrameLayout(a);
        iconPlate.setBackground(ui.rect(KxUi.alpha(accent, 0.14f), 10, KxUi.alpha(accent, 0.65f)));
        KxIconView glyph = new KxIconView(a, icon, accent);
        iconPlate.addView(glyph, new FrameLayout.LayoutParams(ui.dp(23), ui.dp(23), Gravity.CENTER));
        tile.addView(iconPlate, new LinearLayout.LayoutParams(ui.dp(34), ui.dp(34)));
        TextView name = ui.single(title, 10.5f, ui.TEXT, true);
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, ui.dp(4), 0, 0);
        tile.addView(name, new LinearLayout.LayoutParams(-1, -2));
        TextView sub = ui.single(subtitle, 9.5f, ui.MUTED, false);
        sub.setGravity(Gravity.CENTER);
        tile.addView(sub, new LinearLayout.LayoutParams(-1, -2));
        tile.setFocusable(true);
        tile.setClickable(true);
        tile.setContentDescription(title + " — " + subtitle);
        tile.setOnClickListener(v -> action.run());
        return tile;
    }

    private View welcome() {
        LinearLayout p = newPage();
        addBanners(p);
        addWorldCards(p);
        LinearLayout dz = idxCard(null);
        dz.setGravity(Gravity.CENTER_HORIZONTAL);
        // A real app mark replaces the generic folder drop-zone; import/new-career actions stay unchanged.
        dz.setBackground(ui.card(ui.PANEL, 12));
        dz.setPadding(ui.dp(20), ui.dp(24), ui.dp(20), ui.dp(20));
        TextView kicker = ui.caps("KEEYX  /  OFFLINE", 9.5f, ui.ACCENT);
        kicker.setLetterSpacing(0.16f);
        dz.addView(kicker);
        FrameLayout ico = new FrameLayout(a);
        ico.setBackground(ui.rect(ui.BG2, 12, KxUi.alpha(ui.LINE, 0.9f)));
        ImageView appIcon = new ImageView(a);
        appIcon.setImageResource(R.drawable.keeyx_icon_regular);
        appIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        appIcon.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8));
        ico.addView(appIcon, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(ui.dp(60), ui.dp(60));
        iconLp.topMargin = ui.dp(14);
        dz.addView(ico, iconLp);
        TextView h = ui.text("Workspace karier", 21, ui.TEXT, true);
        h.setGravity(Gravity.CENTER);
        dz.addView(h, ui.margins(0, 12, 0, 0)); // .dz-ico margin-bottom 12
        TextView hint = ui.text("Buka file .Xsave yang sudah ada atau mulai perjalanan klub baru di perangkat ini.", 12.5f, ui.MUTED, false);
        hint.setGravity(Gravity.CENTER);
        dz.addView(hint, ui.margins(0, 6, 0, 16)); // h2 margin-bottom 6, .hint margin-bottom 16
        LinearLayout btns = ui.hbox();
        btns.setGravity(Gravity.CENTER);
        android.widget.Button pick = ui.button("Buka save", true);
        pick.setMinWidth(ui.dp(132));
        pick.setOnClickListener(v -> host.openSave());
        android.widget.Button nc = ui.button("Karier baru", false);
        nc.setOnClickListener(v -> newCareerWizard());
        btns.addView(pick, new LinearLayout.LayoutParams(-2, ui.dp(42)));
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-2, ui.dp(42));
        nl.leftMargin = ui.dp(8);
        btns.addView(nc, nl);
        dz.addView(btns);
        TextView priv = ui.text("\uD83D\uDD12  Karier Offline dan file .Xsave tersimpan di perangkat. Online memakai akun KeeyX.", 11.5f, ui.MUTED, false);
        priv.setBackground(ui.rect(KxUi.alpha(KxUi.GREEN, 0.12f), 99, KxUi.alpha(KxUi.GREEN, 0.3f))); // .dz-priv: pil penuh, --ok 12%/30%
        priv.setPadding(ui.dp(12), ui.dp(6), ui.dp(12), ui.dp(6));
        dz.addView(priv, ui.margins(0, 16, 0, 0));
        p.addView(dz);
        p.addView(saveFolderCard(), ui.margins(0, 12, 0, 0));

        // Empat pintasan awal mengikuti .hfeat di index.html.
        p.addView(qaGrid(new View[]{
                qaTile("person", "Pemain", "CA/PA, skill, posisi, kontrak, umur", v -> needCareer()),
                qaTile("euro", "Keuangan", "Dana klub dan saldo pelatih", v -> needCareer()),
                qaTile("knight", "Pelatih", "Data dan taktik pelatih", v -> needCareer()),
                qaTile("starf", "Sejarah", "Riwayat musim dan trofi", v -> needCareer())}), ui.margins(0, 12, 0, 0));

        LinearLayout how = idxCard("Cara pakai");
        String[] steps = {"Ketuk Karier baru untuk memulai tanpa file, atau Pilih file untuk membuka .Xsave.",
                "Lihat dan atur klub: pemain, keuangan, pelatih, sejarah, laga.",
                "Edit data lewat Editor; Match Online selalu memakai nilai asli pemain.",
                "Ketuk Simpan. File .Xsave baru dibuat, file asli tidak diubah."};
        for (int i = 0; i < steps.length; i++)
            how.addView(ui.text((i + 1) + ". " + steps[i], 12.5f, ui.TEXT, false), ui.margins(0, i == 0 ? 0 : 6, 0, 0));
        p.addView(how, ui.margins(0, 12, 0, 0));
        return wrap(p);
    }

    /** Banner rilis v1.0.0 + promo VIP di bawah header (index.html #promoBn). */
    private void addBanners(LinearLayout p) {
        // Promo diatur workflow "Atur Promo VIP": ambil data terbaru di latar, tampilkan ulang bila berubah.
        KxPromo.refresh(a, () -> { if ("home".equals(shell.section())) shell.refresh(); });
        try {
            View bn = KxBanner.build(a, ui, new KxBanner.Opener() {
                @Override public void openVip() { shell.open("settings", "VIP"); }
                @Override public void openWhatsNew() { WhatsNew.show(a); }
            });
            if (bn != null) p.addView(bn, ui.margins(0, 0, 0, 12));
        } catch (RuntimeException ignored) { }
    }

    // ------------------------------------------------------------------ komponen index.html

    /** .card: latar --card, garis --line, sudut 14, padding 14, judul huruf kapital abu (h2). */
    private LinearLayout idxCard(String title) {
        LinearLayout c = ui.vbox();
        // Match index .card and .card h2 rather than enlarging every dashboard card.
        c.setBackground(ui.card(ui.PANEL, 4));
        c.setPadding(ui.dp(12), ui.dp(11), ui.dp(12), ui.dp(11));
        if (title != null) {
            TextView h = ui.text(title.toUpperCase(Locale.ROOT), 11.5f, ui.ACCENT, true);
            h.setLetterSpacing(0.09f);
            c.addView(h, ui.margins(0, 0, 0, 10));
        }
        return c;
    }

    /** .stat: kotak --bg2, label kecil abu, nilai tebal 17. */
    private View idxStat(String label, String value) {
        LinearLayout t = ui.vbox();
        t.setBackground(ui.card(ui.BG2, 5));
        t.setPadding(ui.dp(9), ui.dp(8), ui.dp(9), ui.dp(8));
        t.addView(ui.single(label, 11, ui.MUTED, false));
        TextView v = ui.single(value, 17, ui.TEXT, true);
        v.setPadding(0, ui.dp(2), 0, 0);
        t.addView(v);
        return t;
    }

    /** .grid: kolom otomatis (2 di potret, 4–5 di lanskap). */
    private LinearLayout idxGrid(View[] items, int cols) {
        LinearLayout g = ui.vbox();
        LinearLayout row = null;
        for (int i = 0; i < items.length; i++) {
            if (i % cols == 0) { row = ui.hbox(); g.addView(row, ui.margins(0, i == 0 ? 0 : 10, 0, 0)); }
            row.addView(items[i], ui.weight(1, i % cols == 0 ? 0 : 10));
        }
        int rest = items.length % cols;
        if (rest != 0) for (int k = rest; k < cols; k++) row.addView(new View(a), ui.weight(1, 10));
        return g;
    }

    /** Kartu menu (.hf di layar awal index.html): ikon kotak + judul + keterangan. */
    private View qaTile(String icon, String title, String desc, View.OnClickListener l) {
        LinearLayout t = ui.hbox();
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setBackground(ui.card(ui.PANEL, 5));
        t.setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12));
        FrameLayout box = new FrameLayout(a);
        box.setBackground(ui.rect(KxUi.alpha(ui.ACCENT, 0.12f), 4, KxUi.alpha(ui.ACCENT, 0.32f)));
        KxIconView ic = new KxIconView(a, icon, ui.ACCENT);
        FrameLayout.LayoutParams il = new FrameLayout.LayoutParams(ui.dp(18), ui.dp(18));
        il.gravity = Gravity.CENTER;
        box.addView(ic, il);
        t.addView(box, new LinearLayout.LayoutParams(ui.dp(36), ui.dp(36)));
        LinearLayout tx = ui.vbox();
        tx.setPadding(ui.dp(10), 0, 0, 0);
        tx.addView(ui.single(title, 13.5f, ui.TEXT, true));
        TextView d = ui.text(desc, 11.5f, ui.MUTED, false);
        d.setMaxLines(2);
        tx.addView(d);
        t.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));
        t.setOnClickListener(l);
        return t;
    }

    private View qaGrid(View[] tiles) {
        int width = a.getResources().getDisplayMetrics().widthPixels;
        int columns = UiLayoutPolicy.dashboardGridColumns(width, ui.density, shell.isLandscape());
        return idxGrid(tiles, columns);
    }

    View menuItem(String no, String icon, String title, String sub, boolean primary, View.OnClickListener l) {
        FrameLayout frame = new FrameLayout(a);
        LinearLayout row = ui.hbox();
        row.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        row.setBackground(ui.rect(primary ? KxUi.mix(ui.ACCENT, ui.PANEL, 0.16f) : ui.PANEL, 6, primary ? KxUi.mix(ui.ACCENT, ui.LINE, 0.6f) : ui.LINE));
        TextView n = ui.num(no, 18, primary ? KxUi.GOLD : ui.MUTED);
        n.setMinWidth(ui.dp(34));
        row.addView(n);
        FrameLayout circle = new FrameLayout(a);
        circle.setBackground(ui.rect(primary ? ui.ACCENT : ui.PANEL2, 6, 0));
        KxIconView ic = new KxIconView(a, icon, primary ? ui.ON_ACCENT : ui.TEXT);
        FrameLayout.LayoutParams il = new FrameLayout.LayoutParams(ui.dp(22), ui.dp(22));
        il.gravity = Gravity.CENTER;
        circle.addView(ic, il);
        row.addView(circle, new LinearLayout.LayoutParams(ui.dp(40), ui.dp(40)));
        LinearLayout texts = ui.vbox();
        texts.setPadding(ui.dp(14), 0, 0, 0);
        TextView t = ui.text(title, 18, ui.TEXT, true);
        t.setLetterSpacing(0.08f);
        texts.addView(t);
        TextView s = ui.text(sub, 12, ui.MUTED, false);
        s.setPadding(0, ui.dp(4), 0, 0);
        texts.addView(s);
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(ui.text("›", 24, ui.MUTED, true));
        frame.addView(row, new FrameLayout.LayoutParams(-1, -2));
        if (primary) {
            frame.setForeground(stripe(ui.ACCENT, 4));
        }
        frame.setOnClickListener(l);
        return frame;
    }

    // =================================================================== BERANDA

    /** Ringkasan, persis index.html vHome(): kartu liga + kotak stat, lalu kartu Match dan menu lain. */
    /** Hitung kekuatan kedua klub dalam satu pemindaian data pemain, bukan dua kali. */
    private int[] clubStrengths(long homeClub, long awayClub) {
        try {
            JSONObject world = repo.metaObject("iml_world_v1");
            JSONObject players = world == null ? null : world.optJSONObject("players");
            if (players == null) return new int[]{0, 0};
            List<Integer> home = new ArrayList<>();
            List<Integer> away = new ArrayList<>();
            java.util.Iterator<String> it = players.keys();
            while (it.hasNext()) {
                JSONObject player = players.optJSONObject(it.next());
                if (player == null || "retired".equals(player.optString("status"))) continue;
                long club = player.optLong("club", -1);
                if (club == homeClub) home.add(NewCareer.recOvr(player));
                else if (club == awayClub) away.add(NewCareer.recOvr(player));
            }
            return new int[]{topElevenAverage(home), topElevenAverage(away)};
        } catch (Exception ignored) {
            return new int[]{0, 0};
        }
    }

    private int topElevenAverage(List<Integer> ratings) {
        if (ratings == null || ratings.isEmpty()) return 0;
        Collections.sort(ratings, Collections.reverseOrder());
        int count = Math.min(11, ratings.size());
        int total = 0;
        for (int i = 0; i < count; i++) total += ratings.get(i);
        return Math.round(total / (float) count);
    }

    /** Lima bulatan performa (M hijau, S kuning, K merah, belum = abu). */
    private View formDots(String form, boolean alignEnd) {
        LinearLayout r = ui.hbox();
        r.setGravity(alignEnd ? Gravity.END : Gravity.START);
        String f = form.length() > 5 ? form.substring(form.length() - 5) : form;
        for (int i = 0; i < 5; i++) {
            char c = i < 5 - f.length() ? 0 : f.charAt(i - (5 - f.length()));
            View d = new View(a);
            int col = c == 'M' ? KxUi.GREEN : c == 'S' ? 0xFFF2C14E : c == 'K' ? KxUi.RED : KxUi.alpha(ui.MUTED, 0.35f);
            d.setBackground(ui.rect(col, 8, 0));
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(ui.dp(12), ui.dp(12));
            l.rightMargin = ui.dp(5);
            r.addView(d, l);
        }
        return r;
    }

    private View nextMatchHero(SeasonData.Match m, long me) {
        LinearLayout box = ui.vbox();
        int[] strengths = clubStrengths(m.home, m.away);
        int sh = strengths[0], sa = strengths[1];
        LinearLayout teams = ui.hbox();
        teams.setGravity(Gravity.CENTER_VERTICAL);
        for (int side = 0; side < 2; side++) {
            long id = side == 0 ? m.home : m.away;
            int st = side == 0 ? sh : sa;
            LinearLayout t = ui.vbox();
            t.setGravity(side == 0 ? Gravity.START : Gravity.END);
            LinearLayout nameRow = ui.hbox();
            nameRow.setGravity(Gravity.CENTER_VERTICAL | (side == 0 ? Gravity.START : Gravity.END));
            View cr = crest(id, land ? 48 : 40);
            TextView nm = ui.text(sd.clubName(id), land ? 16 : 14, id == me ? ui.TEXT : ui.TEXT, true);
            nm.setMaxLines(2);
            if (side == 0) { nameRow.addView(cr); nm.setPadding(ui.dp(8), 0, 0, 0); nameRow.addView(nm, new LinearLayout.LayoutParams(0, -2, 1f)); }
            else { nm.setGravity(Gravity.END); nm.setPadding(0, 0, ui.dp(8), 0); nameRow.addView(nm, new LinearLayout.LayoutParams(0, -2, 1f)); nameRow.addView(cr); }
            t.addView(nameRow, ui.match());
            TextView stv = ui.text("Kekuatan " + (st > 0 ? st : "-"), 11.5f, ui.MUTED, false);
            stv.setGravity(side == 0 ? Gravity.START : Gravity.END);
            t.addView(stv, ui.margins(0, 4, 0, 4));
            t.addView(formDots(sd.form(id, 5), side == 1), ui.match());
            teams.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            if (side == 0) {
                LinearLayout mid = ui.vbox();
                mid.setGravity(Gravity.CENTER_HORIZONTAL);
                mid.setPadding(ui.dp(8), 0, ui.dp(8), 0);
                mid.addView(ui.single(m.date == null || m.date.isEmpty() ? "Pekan " + m.round : m.date, 13, ui.TEXT, true));
                TextView ha = ui.single(m.home == me ? "Kandang" : "Tandang", 11.5f, ui.MUTED, false);
                ha.setLetterSpacing(0.15f);
                mid.addView(ha, ui.margins(0, 2, 0, 2));
                TextView pk = ui.single("Pekan " + m.round, 11, ui.ACCENT, true);
                pk.setPadding(ui.dp(10), ui.dp(2), ui.dp(10), ui.dp(2));
                pk.setBackground(ui.rect(0, 10, ui.LINE));
                mid.addView(pk);
                teams.addView(mid);
            }
        }
        box.addView(teams, ui.match());
        // peluang (model Elo sederhana dari selisih kekuatan + keuntungan kandang)
        double d = (sh > 0 && sa > 0 ? sh - sa : 0) + 2;
        double ph = 1 / (1 + Math.pow(10, -d / 10.0));
        double draw = Math.max(0.12, 0.28 - Math.abs(ph - 0.5) * 0.3);
        int pH = (int) Math.round(ph * (1 - draw) * 100), pD = (int) Math.round(draw * 100), pA = Math.max(0, 100 - pH - pD);
        LinearLayout pr = ui.hbox();
        String[][] parts = {{"Menang kandang", pH + "%"}, {"Seri", pD + "%"}, {"Menang tandang", pA + "%"}};
        int[] vals = {pH, pD, pA};
        for (int i = 0; i < 3; i++) {
            LinearLayout c = ui.vbox();
            LinearLayout lr = ui.hbox();
            lr.addView(ui.single(parts[i][0] + " ", 11.5f, ui.MUTED, false));
            lr.addView(ui.single(parts[i][1], 12.5f, ui.TEXT, true));
            c.addView(lr);
            android.widget.ProgressBar bar = new android.widget.ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
            bar.setMax(100);
            bar.setProgress(vals[i]);
            bar.setProgressTintList(android.content.res.ColorStateList.valueOf(i == 1 ? ui.MUTED : ui.TEXT));
            bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(ui.LINE));
            c.addView(bar, new LinearLayout.LayoutParams(-1, ui.dp(6)));
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i > 0) cl.leftMargin = ui.dp(10);
            pr.addView(c, cl);
        }
        box.addView(pr, ui.margins(0, 14, 0, 0));
        return box;
    }

    /** Pintu masuk Master League. Semua warna, font, kartu, dan tombol memakai tema aktif KeeyX. */
    private View masterLeagueMenu() {
        return new KxMlEntry(this, a, ui, shell, host, hasCareerNow() ? repo : null, hasCareerNow() ? sd : null).menu();
    }

    private boolean hasCareerNow() { return host.save() != null && repo != null && sd != null; }

    /** Mode Master League, kerangkanya dipasang GameShell. */
    private View masterLeague(String tab) throws JSONException {
        if ("Menu".equals(tab) || host.save() == null || repo == null || sd == null) return masterLeagueMenu();
        shell.mlNext = () -> {
            if (repo.readOnlyReason() != null) { toast(repo.readOnlyReason()); return; }
            if (MatchDay.nextRound(repo) <= 0) { toast("Tidak ada pekan tersisa musim ini"); return; }
            confirmSkip();
        };
        final String sec = shell.section(), tb = shell.tab();
        KxMasterLeague ml = new KxMasterLeague(a, ui, repo, sd, new KxMasterLeague.Actions() {
            @Override public void editPlayer(int index) {
                if (!host.offlineCareerActive()) { toast("Editor pemain hanya tersedia pada karier Offline."); return; }
                if (!VipStatus.require(a, NativeVipAccessPolicy.Feature.ADVANCED_PLAYER_EDITOR)) return;
                host.career().showPlayerEditor(index, () -> shell.open(sec, tb));
            }
            @Override public void editContract(int index) { GameScreens.this.editContract(index); }
            @Override public View delegate(String s, String t) {
                View v = render(s, t);
                return v;
            }
            @Override public void refresh() { shell.refresh(); }
            @Override public void showSub(View v) { shell.showExternal(v); }
            @Override public void toast(String m) { GameScreens.this.toast(Lang.t(m)); }
            @Override public SaveFileCodec.SaveDocument doc() { return host.save(); }
            @Override public void buy(String id, String name, boolean free) { host.transferBuy(id, name, free); }
            @Override public void sell(String id, String name, long club, double value) { host.transferSell(id, name, club, value); }
            @Override public void editCoach() {
                if (!host.offlineCareerActive()) { toast("Editor pelatih hanya tersedia pada karier Offline."); return; }
                if (!VipStatus.require(a, NativeVipAccessPolicy.Feature.ADVANCED_CLUB_EDITOR)) return;
                host.career().showCoach();
            }
            @Override public void editWallet() {
                if (!host.offlineCareerActive()) { toast("Dompet pelatih hanya tersedia pada karier Offline."); return; }
                if (!VipStatus.require(a, NativeVipAccessPolicy.Feature.ADVANCED_CLUB_EDITOR)) return;
                shell.open("finance", "Dana");
            }
            @Override public void openTab(String t) { shell.open("ml", t); }
            @Override public void showClubSwitch() { host.career().showClubSwitch(); }
            @Override public void playMatch() { playCareerFixture(); }
        });
        return ml.page(tab);
    }

    /** Identitas klub pada dashboard mengikuti palet aktif dari index.html:
     * warna dasar, aksen, teks, dan garis berubah bersama tema VIP/klub. */
    private View homeClubHeader() {
        LinearLayout card = ui.hbox();
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(ui.dp(16), ui.dp(16), ui.dp(16), ui.dp(16));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(ui.PANEL);
        bg.setCornerRadius(ui.dp(6));
        bg.setStroke(Math.max(1, ui.dp(1)), ui.LINE);
        card.setBackground(bg);

        LinearLayout info = ui.vbox();
        TextView eyebrow = ui.text("KEEYX  /  MASTER LEAGUE", 10.5f, ui.ACCENT, true);
        eyebrow.setLetterSpacing(0.12f);
        info.addView(eyebrow);
        TextView club = ui.text(sd.clubName(sd.myTeam()), 21, ui.TEXT, true);
        club.setMaxLines(2);
        info.addView(club, ui.margins(0, 5, 0, 0));
        TextView meta = ui.text(sd.myLeagueName() + "  ·  Musim " + sd.season(), 12, ui.MUTED, false);
        meta.setMaxLines(1);
        info.addView(meta, ui.margins(0, 4, 0, 0));
        card.addView(info, new LinearLayout.LayoutParams(0, -2, 1f));

        View badge = crest(sd.myTeam(), 54);
        LinearLayout.LayoutParams crestLp = new LinearLayout.LayoutParams(ui.dp(54), ui.dp(54));
        crestLp.leftMargin = ui.dp(12);
        card.addView(badge, crestLp);
        return card;
    }

    private View home() throws JSONException {
        LinearLayout p = newPage();
        JSONObject summary = repo.summary();
        long me = sd.myTeam();
        addBanners(p);
        addWorldCards(p);
        addPageIntro(p, "BERANDA KEEYX / MATCH CENTER", "Pusat Pertandingan",
                "Ringkasan klub, performa musim, jadwal, dan aktivitas karier dalam satu halaman.",
                "Musim " + sd.season());
        if (repo.readOnlyReason() != null) {
            LinearLayout warn = idxCard("Mode lihat saja");
            warn.addView(ui.text(repo.readOnlyReason(), 13, ui.TEXT, true));
            warn.addView(ui.text("Edit dan ekspor dinonaktifkan agar save tetap aman.", 12, ui.MUTED, false),
                    ui.margins(0, 6, 0, 0));
            p.addView(warn, ui.margins(0, 0, 0, 12));
        }

        // Beranda mengikuti urutan vHome pada index: satu kartu ringkasan klub,
        // pergantian klub, tindakan cepat, lalu catatan.
        LinearLayout summaryContent = ui.vbox();
        android.graphics.drawable.GradientDrawable base = new android.graphics.drawable.GradientDrawable();
        base.setColor(ui.PANEL);
        base.setCornerRadius(ui.dp(6));
        base.setStroke(Math.max(1, ui.dp(1)), KxUi.alpha(ui.ACCENT, 0.22f));

        android.graphics.drawable.GradientDrawable glow = new android.graphics.drawable.GradientDrawable();
        glow.setGradientType(android.graphics.drawable.GradientDrawable.RADIAL_GRADIENT);
        glow.setGradientCenter(0.90f, 0.0f);
        glow.setGradientRadius(ui.dp(360));
        glow.setColors(new int[]{KxUi.alpha(ui.ACCENT2, 0.18f), 0x00000000});
        glow.setCornerRadius(ui.dp(6));

        FrameLayout summaryCard = new FrameLayout(a);
        summaryCard.setBackground(new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{base, glow}));
        summaryCard.setElevation(ui.dp(2));
        summaryContent.setPadding(ui.dp(13), ui.dp(13), ui.dp(13), ui.dp(13));

        // Club identity and season line are the focal point; stats are limited to match-day essentials.
        LinearLayout clubIntro = ui.hbox();
        clubIntro.setGravity(Gravity.CENTER_VERTICAL);
        View clubCrest = crest(me, 58);
        clubIntro.addView(clubCrest, new LinearLayout.LayoutParams(ui.dp(58), ui.dp(58)));

        LinearLayout clubIdentity = ui.vbox();
        clubIdentity.setPadding(ui.dp(14), 0, 0, 0);
        TextView eyebrow = ui.caps("CLUB REPORT", 9.5f, ui.ACCENT);
        eyebrow.setLetterSpacing(0.16f);
        clubIdentity.addView(eyebrow);
        TextView clubTitle = ui.single(sd.clubName(me), 21, ui.TEXT, true);
        clubTitle.setPadding(0, ui.dp(4), 0, 0);
        clubIdentity.addView(clubTitle);
        TextView leagueLine = ui.single(sd.myLeagueName() + "  ·  Musim " + sd.season(), 11.5f, ui.MUTED, false);
        leagueLine.setPadding(0, ui.dp(3), 0, 0);
        clubIdentity.addView(leagueLine);
        clubIntro.addView(clubIdentity, new LinearLayout.LayoutParams(0, -2, 1f));
        summaryContent.addView(clubIntro, ui.margins(0, 0, 0, 16));

        View separator = new View(a);
        separator.setBackgroundColor(KxUi.alpha(ui.LINE, 0.82f));
        summaryContent.addView(separator, new LinearLayout.LayoutParams(-1, Math.max(1, ui.dp(1))));

        List<SeasonData.Row> seasonTable = sd.myState() == null
                ? new ArrayList<>() : sd.standings(sd.myState(), sd.competition());
        SeasonData.Row myRow = null;
        for (SeasonData.Row row : seasonTable) {
            if (row.id == me) { myRow = row; break; }
        }
        int played = myRow == null ? 0 : myRow.p;
        int points = myRow == null ? summary.optInt("points", 0) : myRow.pts;
        int goalDifference = myRow == null ? 0 : myRow.gf - myRow.ga;
        String gdLabel = goalDifference > 0 ? "+" + goalDifference : String.valueOf(goalDifference);
        int round = summary.optInt("round", 0);
        int rounds = summary.optInt("rounds", sd.rounds());
        int rank = summary.optInt("rank", sd.displayRank());
        int won = myRow == null ? summary.optInt("won", 0) : myRow.w;
        int drawn = myRow == null ? summary.optInt("drawn", 0) : myRow.d;
        int lost = myRow == null ? summary.optInt("lost", 0) : myRow.l;
        String date = summary.optString("date", "—");
        if (date == null || date.trim().isEmpty()) date = "—";
        View[] stats = {
                idxStat("KLUB", sd.clubName(me)),
                idxStat("LIGA", sd.myLeagueName()),
                idxStat("MUSIM", String.valueOf(sd.season())),
                idxStat("PUTARAN", round > 0 && rounds > 0 ? round + " / " + rounds : "—"),
                idxStat("PERINGKAT", rank > 0 ? rank + " / " + Math.max(1, seasonTable.size()) : "—"),
                idxStat("POIN", String.valueOf(points)),
                idxStat("M / S / K", won + " / " + drawn + " / " + lost),
                idxStat("TANGGAL GAME", date),
                idxStat("JUMLAH PEMAIN", String.valueOf(repo.playerCount()))
        };
        int statColumns = UiLayoutPolicy.dashboardGridColumns(
                a.getResources().getDisplayMetrics().widthPixels, ui.density, shell.isLandscape());
        summaryContent.addView(idxGrid(stats, statColumns), ui.margins(0, 12, 0, 0));

        // Watermark crest mengikuti klub aktif dan hanya tampil untuk VIP seperti clubLogoHTML.
        if (VipStatus.active(a)) {
            View logoLayer = new View(a);
            summaryCard.addView(logoLayer, 0, new FrameLayout.LayoutParams(-1, -1));
            attachCornerLogo(logoLayer, me, sd.clubName(me), 0.66f, 0.09f, 0.06f, 0.30f, ui.dp(16));
        }
        View accent = new View(a);
        accent.setBackgroundColor(ui.ACCENT);
        summaryCard.addView(accent, new FrameLayout.LayoutParams(-1, ui.dp(3), Gravity.TOP));
        summaryCard.addView(summaryContent, new FrameLayout.LayoutParams(-1, -2));
        p.addView(summaryCard);

        View clubSwitch = clubSwitchCard();
        View quick = quickCard();

        // ---- Match: kartu laga berikutnya seperti Master League (logo, kekuatan, performa, peluang)
        LinearLayout match = idxCard("Match");
        SeasonData.Match next = sd.nextMatch();
        if (next != null) match.addView(nextMatchHero(next, me), ui.margins(0, 0, 0, 12));
        else match.addView(ui.text("Musim liga selesai.", 13, ui.MUTED, false), ui.margins(0, 0, 0, 10));
        boolean canPlay = repo.readOnlyReason() == null && MatchDay.nextRound(repo) > 0;
        match.addView(qaGrid(new View[]{
                qaTile("pitch", "Match", canPlay ? "Lewati · Tonton · Main sendiri" : "Tidak ada pekan tersisa",
                        v -> { if (canPlay) confirmSkip(); else toast("Tidak ada pekan yang bisa dimainkan"); }),
                qaTile("trophy", "Online", "Realtime · Simulasi · Rank · Lokal", v -> shell.open("home", "Online")),
                qaTile("star", "Karier baru", "Pilih liga & klub baru", v -> newCareerWizard()),
                qaTile("person", "Susunan XI", "Atur starter dan cadangan", v -> shell.open("club", "Skuad"))}));
        View notificationPanel = notifications();
        View recentResults = recentResultsPanel(5);

        // ---- menu lain (bagian karier yang tidak ada di menu bawah)
        LinearLayout more = idxCard("Menu lainnya");
        more.addView(qaGrid(new View[]{
                qaTile("club", "Klub & Skuad", "Susunan, pemain, kontrak", v -> shell.open("club", null)),
                qaTile("pitch", "Taktik", "Karier & Match Online", v -> shell.open("tactics", "Taktik")),
                qaTile("season", "Musim", "Klasemen, jadwal, statistik", v -> shell.open("season", null)),
                qaTile("transfer", "Transfer", "Pasar & kontrak", v -> shell.open("transfer", null)),
                qaTile("dev", "Perkembangan", "Catatan, akademi, latihan", v -> shell.open("dev", null)),
                qaTile("editor", "Editor", "Aksi cepat, formasi", v -> shell.open("editor", "Aksi cepat")),
                qaTile("music", "Musik", "Pemutar & playlist", v -> shell.open("settings", "Musik")),
                qaTile("settings", "Pengaturan", "Tema, VIP, musik, tombol volume", v -> shell.open("settings", null)),
                qaTile("rotate", land ? "Potret" : "Lanskap", "Putar tampilan layar", v -> shell.toggleOrientation())}));
        LinearLayout note = idxCard("Catatan");
        note.addView(ui.text("Perubahan baru masuk ke file saat Anda menekan Simpan. Tombol itu membuat file .Xsave baru; file asli tidak diubah. Simpan cadangan sebelum menimpa save di game.",
                12.5f, ui.MUTED, false));
        if (land) {
            // Match Center uses the full landscape width in two balanced work columns.
            LinearLayout overview = ui.vbox();
            overview.addView(clubSwitch, ui.margins(0, 12, 0, 0));
            overview.addView(quick, ui.margins(0, 12, 0, 0));
            overview.addView(more, ui.margins(0, 12, 0, 0));

            LinearLayout activity = ui.vbox();
            activity.addView(match, ui.margins(0, 12, 0, 0));
            activity.addView(notificationPanel, ui.margins(0, 12, 0, 0));
            activity.addView(recentResults, ui.margins(0, 12, 0, 0));
            activity.addView(note, ui.margins(0, 12, 0, 0));
            p.addView(ui.columns(true, new float[]{1f, 1f}, overview, activity),
                    ui.margins(0, 0, 0, 0));
        } else {
            p.addView(clubSwitch, ui.margins(0, 12, 0, 0));
            p.addView(quick, ui.margins(0, 12, 0, 0));
            p.addView(match, ui.margins(0, 12, 0, 0));
            p.addView(notificationPanel, ui.margins(0, 12, 0, 0));
            p.addView(recentResults, ui.margins(0, 12, 0, 0));
            p.addView(more, ui.margins(0, 12, 0, 0));
            p.addView(note, ui.margins(0, 12, 0, 0));
        }
        return wrap(p);
    }

    private SeasonData.Match latestPlayedMatch() {
        List<SeasonData.Match> matches = sd.teamMatches(sd.myState(), sd.myTeam());
        SeasonData.Match latest = null;
        for (SeasonData.Match match : matches) if (match.played()) latest = match;
        return latest;
    }

    /** Home hero memakai foto kapten; bila belum ada kapten, pilih starter acak dan simpan agar tidak berubah tiap refresh. */
    private View homeRandomPlayerHero() throws JSONException {
        ArrayList<String> candidates = new ArrayList<>();
        for (int i = 0; i < repo.playerCount(); i++) {
            String candidate = repo.cardAt(i);
            if (candidate != null && !candidate.isEmpty() && !candidates.contains(candidate)) candidates.add(candidate);
        }
        android.content.SharedPreferences pref = a.getSharedPreferences("keeyx_home_hero", Context.MODE_PRIVATE);
        String card = pref.getString("random_card", "");
        if (!candidates.contains(card) && !candidates.isEmpty()) {
            card = candidates.get(new java.util.Random().nextInt(candidates.size()));
            pref.edit().putString("random_card", card).apply();
        }
        int playerIndex = -1;
        for (int i = 0; i < repo.playerCount(); i++) {
            if (card != null && card.equals(repo.cardAt(i))) { playerIndex = i; break; }
        }
        LinearLayout hero = ui.hbox();
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12));
        hero.setBackground(ui.rect(ui.PANEL, 16, ui.LINE));
        if (playerIndex < 0) {
            hero.addView(ui.text("MASTER LEAGUE  ·  " + sd.clubName(sd.myTeam()), 16, ui.TEXT, true));
            return hero;
        }
        JSONObject player = repo.playerView(playerIndex);
        String name = repo.displayName(playerIndex);
        String position = GameData.positionName(NativeCareerRepository.param(player, 0));
        PlayerPhotoView photo = new PlayerPhotoView(a);
        photo.setPlayer(name, position);
        photo.setCard(card);
        photo.setPesdbCard(player.optString("_pesdb_card_id", ""));
        int[] kit = kitColors();
        photo.setKit(kit[0], kit[1]);
        hero.addView(photo, new LinearLayout.LayoutParams(ui.dp(92), ui.dp(92)));
        LinearLayout info = ui.vbox();
        info.setPadding(ui.dp(14), 0, 0, 0);
        info.addView(ui.text("MASTER LEAGUE", 11, ui.MUTED, true));
        info.addView(ui.text(sd.clubName(sd.myTeam()), 17, ui.TEXT, true), ui.margins(0, 3, 0, 0));
        info.addView(ui.text("PEMAIN PILIHAN  ·  " + name, 13, ui.ACCENT, true), ui.margins(0, 5, 0, 0));
        info.addView(ui.text(position + "  ·  OVR " + player.optInt("_overall", 0),
                11.5f, ui.MUTED, false), ui.margins(0, 3, 0, 0));
        android.widget.Button reroll = ui.button("Acak ulang", false);
        reroll.setAllCaps(false);
        final String selectedCard = card;
        reroll.setOnClickListener(v -> {
            if (candidates.isEmpty()) return;
            ArrayList<String> alternatives = new ArrayList<>(candidates);
            if (alternatives.size() > 1) alternatives.remove(selectedCard);
            String nextCard = alternatives.get(new java.util.Random().nextInt(alternatives.size()));
            pref.edit().putString("random_card", nextCard).apply();
            shell.refresh();
        });
        info.addView(reroll, ui.margins(0, 7, 0, 0));
        hero.addView(info, new LinearLayout.LayoutParams(0, -2, 1f));
        return hero;
    }

    /** Pasang logo klub samar (KxCornerLogo) ke latar view; unduh dulu bila belum ada di cache. */
    private void attachCornerLogo(final View target, long clubId, String clubName, final float w, final float r, final float t,
                                  final float opacity, final float cornerPx) {
        android.graphics.Bitmap bm = ClubCrests.get(a).peek(clubId);
        if (bm != null) { target.setBackground(new KxCornerLogo(bm, w, r, t, opacity, cornerPx)); return; }
        ClubCrests.get(a).fetch(clubId, clubName, loaded -> {
            if (loaded != null) target.setBackground(new KxCornerLogo(loaded, w, r, t, opacity, cornerPx));
        });
    }

    /** Kartu pergantian klub pada Home, mengikuti index.html. */
    private View clubSwitchCard() {
        LinearLayout card = idxCard("Ganti klub");
        card.addView(ui.text("Saat ini: " + sd.clubName(sd.myTeam()) + " · " + sd.myLeagueName()
                + ". Pemain dan data karier ikut dipindahkan. Pergantian tersedia pada awal musim atau setelah musim liga selesai.",
                12.5f, ui.MUTED, false));

        boolean readOnly = repo == null || repo.readOnlyReason() != null;
        final ArrayList<NativeClubSwitchService.ClubOption> options = new ArrayList<>();
        try {
            for (NativeClubSwitchService.ClubOption option : NativeClubSwitchService.availableClubs(host.save())) {
                if (option.id != sd.myTeam()) options.add(option);
            }
        } catch (Exception e) {
            card.addView(ui.text("Daftar klub tidak dapat dimuat: " + GameLabels.msg(e), 12, KxUi.RED, false),
                    ui.margins(0, 8, 0, 0));
        }

        card.addView(ui.text("Klub tujuan", 12, ui.MUTED, false), ui.margins(0, 10, 0, 3));
        String[] labels = new String[options.size()];
        for (int i = 0; i < options.size(); i++) labels[i] = options.get(i).toString();
        android.widget.Spinner target = new android.widget.Spinner(a);
        android.widget.ArrayAdapter<String> targetAdapter = new android.widget.ArrayAdapter<>(
                a, android.R.layout.simple_spinner_item, labels);
        targetAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        target.setAdapter(targetAdapter);
        target.setEnabled(!readOnly && !options.isEmpty());
        target.setBackground(ui.rect(ui.PANEL2, 9, ui.LINE));
        target.setPadding(ui.dp(10), ui.dp(4), ui.dp(10), ui.dp(4));
        card.addView(target, new LinearLayout.LayoutParams(-1, ui.dp(48)));

        card.addView(ui.text("Uang klub", 12, ui.MUTED, false), ui.margins(0, 8, 0, 3));
        String[] budgetLabels = {"Bawa uangku (budget tetap)", "Pakai anggaran klub tujuan"};
        android.widget.Spinner budget = new android.widget.Spinner(a);
        android.widget.ArrayAdapter<String> budgetAdapter = new android.widget.ArrayAdapter<>(
                a, android.R.layout.simple_spinner_item, budgetLabels);
        budgetAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        budget.setAdapter(budgetAdapter);
        budget.setEnabled(!readOnly);
        budget.setBackground(ui.rect(ui.PANEL2, 9, ui.LINE));
        budget.setPadding(ui.dp(10), ui.dp(4), ui.dp(10), ui.dp(4));
        card.addView(budget, new LinearLayout.LayoutParams(-1, ui.dp(48)));

        if (readOnly) {
            card.addView(ui.text("Save hanya-baca: pergantian klub dinonaktifkan.", 11.5f, KxUi.GOLD, false),
                    ui.margins(0, 8, 0, 0));
        } else if (options.isEmpty()) {
            card.addView(ui.text("Tidak ada klub tujuan yang tersedia di data save.", 11.5f, ui.MUTED, false),
                    ui.margins(0, 8, 0, 0));
        }

        android.widget.Button choose = ui.button("Ganti klub", true);
        choose.setEnabled(!readOnly && !options.isEmpty());
        choose.setOnClickListener(v -> {
            int selected = target.getSelectedItemPosition();
            if (selected < 0 || selected >= options.size()) return;
            NativeClubSwitchService.ClubOption destination = options.get(selected);
            try {
                NativeClubSwitchService.Result result = NativeClubSwitchService.switchClub(
                        host.save(), destination.id, budget.getSelectedItemPosition() == 1);
                toast("Pindah ke " + result.clubName + " · " + result.movedPlayers
                        + " pemain dibawa, " + result.receivedPlayers + " pemain diterima");
                shell.refresh();
            } catch (Exception e) {
                toast("Pergantian klub gagal: " + GameLabels.msg(e));
            }
        });
        card.addView(choose, ui.margins(0, 10, 0, 0));
        return card;
    }

    private void showClubSwitchPicker() {
        final List<NativeClubSwitchService.ClubOption> options;
        try {
            options = new ArrayList<>();
            long current = sd.myTeam();
            for (NativeClubSwitchService.ClubOption option : NativeClubSwitchService.availableClubs(host.save())) {
                if (option.id != current) options.add(option);
            }
        } catch (Exception e) {
            toast("Gagal membaca daftar klub: " + GameLabels.msg(e));
            return;
        }
        if (options.isEmpty()) {
            toast("Tidak ada klub tujuan di data save");
            return;
        }
        String[] labels = new String[options.size()];
        for (int i = 0; i < options.size(); i++) labels[i] = options.get(i).toString();
        new AlertDialog.Builder(a).setTitle("Pilih klub tujuan").setItems(labels, (dialog, which) -> {
            NativeClubSwitchService.ClubOption target = options.get(which);
            String[] budgetChoices = {"Bawa uangku (budget tetap)", "Pakai anggaran klub tujuan"};
            new AlertDialog.Builder(a).setTitle("Anggaran setelah pindah")
                    .setItems(budgetChoices, (d, budgetChoice) -> {
                        try {
                            NativeClubSwitchService.Result result = NativeClubSwitchService.switchClub(
                                    host.save(), target.id, budgetChoice == 1);
                            toast("Pindah ke " + result.clubName + " · " + result.movedPlayers
                                    + " pemain dibawa, " + result.receivedPlayers + " pemain diterima");
                            shell.refresh();
                        } catch (Exception e) {
                            toast("Pergantian klub gagal: " + GameLabels.msg(e));
                        }
                    }).setNegativeButton("Batal", null).show();
        }).setNegativeButton("Batal", null).show();
    }

    /** Kartu "Tindakan cepat" seperti index: dua kotak dana (+tombol) lalu lima aksi semua pemain. Aturan VIP sama dengan Editor > Aksi cepat. */
    private View quickCard() throws JSONException {
        LinearLayout c = idxCard("Tindakan cepat");
        double saldo = 0;
        try { saldo = repo.walletBalance(); } catch (Exception ignored) { }
        LinearLayout money = ui.vbox();
        money.setBackground(ui.rect(ui.BG2, 5, ui.LINE));
        money.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        money.addView(ui.single("Dana klub (budget)", 11, ui.MUTED, false));
        TextView bv = ui.single(KxUi.money(safeBudget()), 17, ui.TEXT, true);
        bv.setPadding(0, ui.dp(2), 0, ui.dp(8));
        money.addView(bv);
        LinearLayout br = ui.hbox();
        br.addView(quickBtn("+€1 M", () -> { if (VipStatus.require(a, NativeVipAccessPolicy.Feature.ADVANCED_CLUB_EDITOR)) host.career().quickAction("budget1"); }), ui.weight(1, 0));
        br.addView(quickBtn("+€10 M", () -> { if (VipStatus.require(a, NativeVipAccessPolicy.Feature.ADVANCED_CLUB_EDITOR)) host.career().quickAction("budget10"); }), ui.weight(1, 8));
        money.addView(br);
        LinearLayout wal = ui.vbox();
        wal.setBackground(ui.rect(ui.BG2, 12, ui.LINE));
        wal.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        wal.addView(ui.single("Saldo pelatih", 11, ui.MUTED, false));
        TextView wv = ui.single(KxUi.money(saldo), 17, ui.TEXT, true);
        wv.setPadding(0, ui.dp(2), 0, ui.dp(8));
        wal.addView(wv);
        LinearLayout wr = ui.hbox();
        wr.addView(quickBtn("+€1 M", () -> { if (VipStatus.require(a, NativeVipAccessPolicy.Feature.ADVANCED_CLUB_EDITOR)) host.career().quickAction("wallet1"); }), ui.weight(1, 0));
        wal.addView(wr);
        int contentWidthDp = Math.max(1, Math.round(a.getResources().getDisplayMetrics().widthPixels / ui.density) - 28);
        int moneyColumns = Math.max(1, Math.min(3, (contentWidthDp + 10) / 210));
        c.addView(idxGrid(new View[]{money, wal}, moneyColumns));
        String[][] items = {{"heal", "Pulihkan semua pemain"}, {"boost", "Naikkan kemampuan semua…"}, {"capa", "Set CA/PA semua pemain…"},
                {"contract", "Perpanjang semua kontrak…"}, {"age", "Ubah umur semua pemain…"}};
        View[] actionButtons = new View[items.length];
        for (int i = 0; i < items.length; i++) {
            final String action = items[i][0];
            android.widget.Button b = ui.button(items[i][1], false);
            b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            b.setMinHeight(ui.dp(46));
            b.setMinimumHeight(ui.dp(46));
            b.setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(10));
            b.setOnClickListener(v -> {
                if (!VipStatus.require(a, NativeVipAccessPolicy.Feature.ADVANCED_PLAYER_EDITOR)) return;
                host.career().quickAction(action);
            });
            actionButtons[i] = b;
        }
        c.addView(idxGrid(actionButtons, contentWidthDp >= 640 ? 2 : 1), ui.margins(0, 4, 0, 0));
        return c;
    }

    private android.widget.Button quickBtn(String label, Runnable r) {
        android.widget.Button b = ui.button(label, false);
        b.setOnClickListener(v -> r.run());
        return b;
    }

    /** Kartu laga berikutnya: dua lambang di pelat bundar, papan LED stadion di tengah. */
    private View matchHero(SeasonData.Match m) {
        long me = sd.myTeam();
        boolean home = m.home == me;
        LinearLayout box = ui.vbox();
        box.setBackground(heroBackground());
        box.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(16));
        LinearLayout top = ui.hbox();
        TextView tag = ui.caps("Matchday", 10.5f, ui.ON_ACCENT);
        tag.setBackground(ui.rect(ui.ACCENT, 11, 0));
        tag.setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6));
        top.addView(tag);
        String fixtureMeta = sd.myLeagueName() + "  ·  Pekan " + m.round + " dari " + sd.rounds();
        if (m.date != null && !m.date.trim().isEmpty()) fixtureMeta += "  ·  " + m.date;
        TextView comp = ui.single(fixtureMeta, 11.5f, ui.MUTED, true);
        comp.setPadding(ui.dp(10), 0, ui.dp(8), 0);
        top.addView(comp, new LinearLayout.LayoutParams(0, -2, 1f));
        top.addView(ui.outlineChip(home ? "Kandang" : "Tandang", ui.TEXT));
        box.addView(top);

        LinearLayout board = ui.hbox();
        board.setGravity(Gravity.TOP);
        board.setPadding(0, ui.dp(16), 0, ui.dp(2));
        board.addView(heroTeam(m.home), new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout led = ui.vbox();
        led.setGravity(Gravity.CENTER);
        led.setBackground(ui.ledBoard(12));
        led.setPadding(ui.dp(8), ui.dp(12), ui.dp(8), ui.dp(12));
        led.addView(ui.led(String.format(Locale.US, "P%02d", m.round), land ? 28 : 22, KxUi.LED));
        TextView vs = ui.led("VS", land ? 15 : 13, KxUi.mix(KxUi.LED, 0xFF000000, 0.8f));
        vs.setPadding(0, ui.dp(6), 0, 0);
        led.addView(vs);
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(ui.dp(land ? 118 : 90), -2);
        ll.leftMargin = ui.dp(6);
        ll.rightMargin = ui.dp(6);
        ll.topMargin = ui.dp(land ? 10 : 6);
        board.addView(led, ll);
        board.addView(heroTeam(m.away), new LinearLayout.LayoutParams(0, -2, 1f));
        box.addView(board);
        box.setOnClickListener(v -> shell.open("season", "Jadwal"));
        return box;
    }

    private android.graphics.drawable.Drawable heroBackground() {
        return ui.rect(ui.PANEL, 16, ui.LINE);
    }

    private View heroTeam(long id) {
        LinearLayout col = ui.vbox();
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        int sz = land ? 74 : 60;
        FrameLayout plate = new FrameLayout(a);
        plate.setBackground(new KxUi.Badge(KxUi.alpha(0xFFFFFFFF, 0.06f), KxUi.alpha(0xFFFFFFFF, 0.16f), Math.max(1, ui.dp(1))));
        CrestView c = crest(id, Math.round(sz * 0.7f));
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(ui.dp(sz * 0.7f), ui.dp(sz * 0.7f));
        cl.gravity = Gravity.CENTER;
        plate.addView(c, cl);
        col.addView(plate, new LinearLayout.LayoutParams(ui.dp(sz), ui.dp(sz)));
        TextView n = ui.text(sd.clubName(id), land ? 16 : 14, ui.TEXT, true);
        n.setGravity(Gravity.CENTER);
        n.setMaxLines(2);
        col.addView(n, ui.margins(0, 8, 0, 0));
        int rank = rankOf(id);
        TextView sub = ui.text(rank > 0 ? "Peringkat " + rank : SeasonData.leagueName(sd.leagueOfClub(id)), 11, ui.MUTED, false);
        sub.setGravity(Gravity.CENTER);
        col.addView(sub, ui.margins(0, 3, 0, 6));
        String f = sd.form(id, 5);
        if (!f.isEmpty()) {
            LinearLayout fr = (LinearLayout) formBoxes(f, 14);
            fr.setGravity(Gravity.CENTER);
            col.addView(fr, ui.match());
        }
        return col;
    }

    private int rankOf(long id) {
        if (id == sd.myTeam()) return sd.displayRank();
        JSONObject st = sd.myState();
        if (st == null) return 0;
        List<SeasonData.Row> rows = sd.standings(st, sd.competition());
        for (int i = 0; i < rows.size(); i++) if (rows.get(i).id == id) return rows.get(i).p > 0 ? i + 1 : 0;
        return 0;
    }

    private View seasonDoneHero() {
        LinearLayout box = ui.section("MUSIM " + sd.season(), null);
        box.addView(ui.num("Musim liga selesai", 24, ui.TEXT));
        box.addView(ui.text("Lanjutkan di game untuk memulai musim berikutnya.", 12, ui.MUTED, false), ui.margins(0, 6, 0, 0));
        return box;
    }

    private View recentResultsPanel(int n) {
        LinearLayout box = ui.section("HASIL TERBARU", "Semua ›");
        box.getChildAt(0).setOnClickListener(v -> shell.open("season", "Jadwal"));
        long me = sd.myTeam();
        List<SeasonData.Match> played = new ArrayList<>();
        for (SeasonData.Match m : sd.teamMatches(sd.myState(), me)) if (m.played()) played.add(m);
        Collections.reverse(played);
        if (played.isEmpty()) {
            box.addView(ui.text("Belum ada laga liga musim ini.", 12, ui.MUTED, false));
            return box;
        }
        for (int i = 0; i < Math.min(n, played.size()); i++) box.addView(resultRow(played.get(i), me));
        return box;
    }

    private View resultRow(SeasonData.Match m, long me) {
        LinearLayout r = ui.hbox();
        r.setPadding(0, ui.dp(6), 0, ui.dp(6));
        TextView wk = ui.num(String.valueOf(m.round), 14, ui.MUTED);
        wk.setMinWidth(ui.dp(30));
        r.addView(wk);
        boolean home = m.home == me;
        TextView ha = ui.text(home ? "K" : "T", 11, ui.MUTED, true);
        ha.setMinWidth(ui.dp(22));
        r.addView(ha);
        long opp = home ? m.away : m.home;
        r.addView(crest(opp, 24));
        TextView nm = ui.single(sd.clubName(opp), 13.5f, ui.TEXT, true);
        nm.setPadding(ui.dp(10), 0, 0, 0);
        r.addView(nm, new LinearLayout.LayoutParams(0, -2, 1f));
        if (m.played()) {
            char res = m.resultFor(me);
            int f = home ? m.hg : m.ag, ag = home ? m.ag : m.hg;
            TextView sc = ui.num(f + "-" + ag, 14, KxUi.INK);
            sc.setGravity(Gravity.CENTER);
            sc.setBackground(ui.rect(res == 'M' ? KxUi.GREEN : res == 'S' ? KxUi.YELLOW : KxUi.RED, 10, 0));
            sc.setPadding(ui.dp(10), ui.dp(4), ui.dp(10), ui.dp(4));
            r.addView(sc);
        } else {
            r.addView(ui.outlineChip("Pekan " + m.round, ui.MUTED));
        }
        return r;
    }

    private View notifications() throws JSONException {
        LinearLayout box = ui.section("PEMBERITAHUAN", null);
        int count = 0;
        List<String> injured = new ArrayList<>();
        List<String> expiring = new ArrayList<>();
        int season = sd.season();
        for (int i = 0; i < repo.playerCount(); i++) {
            String card = repo.cardAt(i);
            if (repo.isInjured(card)) injured.add(repo.displayName(i));
            JSONObject ct = repo.playerView(i).optJSONObject("_iml_contract");
            if (ct != null && ct.optInt("until", 999) <= season) expiring.add(repo.displayName(i));
        }
        if (!injured.isEmpty()) {
            box.addView(notice(KxUi.RED, injured.size() + " pemain cedera", GameLabels.join(injured, 3), "Pulihkan", v -> host.career().quickAction("heal")));
            count++;
        }
        if (!expiring.isEmpty()) {
            box.addView(notice(KxUi.YELLOW, expiring.size() + " kontrak habis musim ini", GameLabels.join(expiring, 3), "Kontrak", v -> shell.open("club", "Kontrak")), ui.margins(0, count > 0 ? 8 : 0, 0, 0));
            count++;
        }
        SaveFileCodec.SaveDocument d = host.save();
        if (d != null && d.hasUnexportedChanges()) {
            box.addView(notice(ui.ACCENT, "Perubahan belum diekspor", "Ekspor untuk membuat file .Xsave baru.", "Ekspor", v -> host.exportSave()), ui.margins(0, count > 0 ? 8 : 0, 0, 0));
            count++;
        }
        if (count == 0) {
            LinearLayout ok = ui.hbox();
            ok.addView(new KxIconView(a, "star", KxUi.GREEN), new LinearLayout.LayoutParams(ui.dp(20), ui.dp(20)));
            TextView t = ui.text("Semua aman.", 12.5f, ui.MUTED, false);
            t.setPadding(ui.dp(10), 0, 0, 0);
            ok.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            box.addView(ok);
        }
        return box;
    }

    private View notice(int color, String title, String text, String action, View.OnClickListener l) {
        FrameLayout f = new FrameLayout(a);
        LinearLayout row = ui.hbox();
        row.setBackground(ui.rect(KxUi.mix(color, ui.PANEL, 0.12f), 14, KxUi.alpha(color, 0.35f)));
        row.setPadding(ui.dp(12), ui.dp(10), ui.dp(10), ui.dp(10));
        View mark = new View(a);
        mark.setBackground(ui.rect(color, 2, 0));
        LinearLayout.LayoutParams markLp = new LinearLayout.LayoutParams(ui.dp(4), ui.dp(34));
        markLp.rightMargin = ui.dp(12);
        row.addView(mark, markLp);
        LinearLayout texts = ui.vbox();
        texts.addView(ui.text(title, 14, ui.TEXT, true));
        TextView t = ui.text(text, 12, ui.MUTED, false);
        t.setPadding(0, ui.dp(4), 0, 0);
        texts.addView(t);
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
        if (action != null) {
            android.widget.Button b = ui.button(action, true);
            b.setOnClickListener(l);
            row.addView(b);
        }
        f.addView(row, new FrameLayout.LayoutParams(-1, -2));
        return f;
    }

    /** Garis warna di sisi kiri, setinggi kartunya (tidak ikut menentukan ukuran kartu). */
    private android.graphics.drawable.Drawable stripe(int color, int widthDp) {
        android.graphics.drawable.LayerDrawable d = new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{new android.graphics.drawable.ColorDrawable(color)});
        d.setLayerWidth(0, ui.dp(widthDp));
        d.setLayerGravity(0, Gravity.START | Gravity.FILL_VERTICAL);
        return d;
    }

    private View quickPanel() {
        LinearLayout box = ui.section("PINTASAN EDITOR", null);
        String[][] items = {{"editor", "Edit pemain", "editor", "Pemain"}, {"pitch", "Susunan XI", "club", "Skuad"},
                {"coin", "Dana & saldo", "finance", "Dana"}, {"trophy", "Trofi", "club", "Penghargaan"}};
        LinearLayout row = null;
        for (int i = 0; i < items.length; i++) {
            if (i % 2 == 0) { row = ui.hbox(); box.addView(row, ui.margins(0, i == 0 ? 0 : 8, 0, 0)); }
            final String[] it = items[i];
            LinearLayout tile = ui.hbox();
            tile.setBackground(ui.card(ui.PANEL2, 14));
            tile.setPadding(ui.dp(10), ui.dp(10), ui.dp(10), ui.dp(10));
            FrameLayout iconWrap = new FrameLayout(a);
            iconWrap.setBackground(ui.rect(KxUi.alpha(ui.ACCENT, 0.16f), 18, 0));
            FrameLayout.LayoutParams icLp = new FrameLayout.LayoutParams(ui.dp(20), ui.dp(20));
            icLp.gravity = Gravity.CENTER;
            iconWrap.addView(new KxIconView(a, it[0], ui.ACCENT), icLp);
            tile.addView(iconWrap, new LinearLayout.LayoutParams(ui.dp(36), ui.dp(36)));
            TextView t = ui.single(it[1], 13.5f, ui.TEXT, true);
            t.setPadding(ui.dp(10), 0, 0, 0);
            tile.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            tile.setOnClickListener(v -> shell.open(it[2], it[3]));
            row.addView(tile, ui.weight(1f, i % 2 == 0 ? 0 : 8));
        }
        return box;
    }

    // =================================================================== KLUB

    private JSONObject myWorldClub() {
        try {
            JSONObject w = repo.metaObject("iml_world_v1");
            JSONObject clubs = w == null ? null : w.optJSONObject("clubs");
            return clubs == null ? null : clubs.optJSONObject(String.valueOf(sd.myTeam()));
        } catch (JSONException e) { return null; }
    }

    private int totalWeeklyWageK() throws JSONException {
        int sum = 0;
        for (int i = 0; i < repo.playerCount(); i++) {
            JSONObject ct = repo.playerView(i).optJSONObject("_iml_contract");
            if (ct != null) sum += ct.optInt("wage", 0);
        }
        return sum;
    }

    private View clubOverview() throws JSONException {
        LinearLayout p = newPage();
        addPageIntro(p, "KLUB / IKHTISAR", "Profil klub",
                "Identitas klub, posisi liga, performa, nilai skuad, dan pencetak gol.",
                "Musim " + sd.season());
        long me = sd.myTeam();
        JSONObject s = repo.summary();
        JSONObject wc = myWorldClub();

        LinearLayout card = ui.panel();
        LinearLayout profile = ui.hbox();
        profile.setGravity(Gravity.CENTER_VERTICAL);
        profile.addView(crest(me, 76), new LinearLayout.LayoutParams(ui.dp(76), ui.dp(76)));

        LinearLayout identity = ui.vbox();
        identity.setPadding(ui.dp(14), 0, 0, 0);
        TextView profileEyebrow = ui.caps("CLUB PROFILE", 9.5f, ui.ACCENT);
        profileEyebrow.setLetterSpacing(0.14f);
        identity.addView(profileEyebrow);
        TextView name = ui.text(sd.clubName(me), 20, ui.TEXT, true);
        name.setMaxLines(2);
        identity.addView(name, ui.margins(0, 4, 0, 0));
        TextView sub = ui.text(sd.myLeagueName() + " · Musim " + sd.season(), 11.5f, ui.MUTED, false);
        identity.addView(sub, ui.margins(0, 3, 0, 0));
        String form = sd.form(me, 5);
        if (!form.isEmpty()) {
            LinearLayout fr = ui.hbox();
            fr.addView(formBoxes(form, 20));
            identity.addView(fr, ui.margins(0, 8, 0, 0));
        }
        profile.addView(identity, new LinearLayout.LayoutParams(0, -2, 1f));
        card.addView(profile);
        View divider = new View(a);
        divider.setBackgroundColor(KxUi.alpha(ui.LINE, 0.82f));
        card.addView(divider, ui.margins(0, 14, 0, 8));        JSONObject coach = repo.coach();
        card.addView(kv("Pelatih", coach.optString("name", "-")));
        card.addView(kv("Tanggal game", s.optString("date", "-")));
        card.addView(kv("Trofi karier", String.valueOf(careerTrophyCount())));
        if (wc != null) {
            card.addView(kv("Nilai skuad", KxUi.moneyM(wc.optDouble("squad_value", 0))));
            card.addView(kv("Gaya klub", GameLabels.styleLabel(wc.optString("style", ""))));
        }

        JSONObject st = sd.myState();
        List<SeasonData.Row> table = st == null ? new ArrayList<>() : sd.standings(st, sd.competition());
        SeasonData.Row mine = null;
        int rank = 0;
        for (int i = 0; i < table.size(); i++) if (table.get(i).id == me) { mine = table.get(i); rank = i + 1; }
        int played = mine == null ? 0 : mine.p;
        LinearLayout tiles = ui.vbox();
        LinearLayout t1 = ui.hbox();
        t1.addView(ui.stat("Peringkat liga", sd.displayRank() + "/" + Math.max(table.size(), 1), ui.TEXT), ui.weight(1, 0));
        t1.addView(ui.stat("Poin", mine == null ? "0" : String.valueOf(mine.pts), ui.TEXT), ui.weight(1, 8));
        tiles.addView(t1);
        LinearLayout t2 = ui.hbox();
        t2.addView(ui.stat("Gol", mine == null ? "0" : mine.gf + (played > 0 ? String.format(Locale.US, " · %.1f/laga", mine.gf / (float) played) : ""), KxUi.GREEN), ui.weight(1, 0));
        t2.addView(ui.stat("Kebobolan", mine == null ? "0" : String.valueOf(mine.ga), KxUi.RED), ui.weight(1, 8));
        tiles.addView(t2, ui.margins(0, 8, 0, 0));
        LinearLayout t3 = ui.hbox();
        int wage = totalWeeklyWageK();
        t3.addView(ui.stat("Gaji / minggu", KxUi.moneyK(wage), KxUi.GOLD), ui.weight(1, 0));
        t3.addView(ui.stat("Batas gaji", wc == null ? "-" : KxUi.moneyK(wc.optDouble("wage_cap", 0)), ui.TEXT), ui.weight(1, 8));
        tiles.addView(t3, ui.margins(0, 8, 0, 0));

        LinearLayout middle = ui.vbox();
        middle.addView(tiles);
        middle.addView(recentResultsPanel(5), ui.margins(0, 10, 0, 0));
        middle.addView(upcomingPanel(5), ui.margins(0, 10, 0, 0));

        LinearLayout right = ui.vbox();
        right.addView(clubScorers());

        p.addView(ui.columns(land, new float[]{0.9f, 1.25f, 1f}, card, middle, right));
        return wrap(p);
    }

    private View kv(String k, String v) {
        LinearLayout r = ui.hbox();
        r.setPadding(0, ui.dp(8), 0, ui.dp(8));
        r.addView(ui.text(k, 13, ui.MUTED, false), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView val = ui.single(v, 13.5f, ui.TEXT, true);
        val.setGravity(Gravity.END);
        r.addView(val);
        LinearLayout wrapBox = ui.vbox();
        wrapBox.addView(ui.divider());
        wrapBox.addView(r);
        return wrapBox;
    }

    private int careerTrophyCount() throws JSONException {
        int n = 0;
        JSONArray h = repo.honors();
        for (int i = 0; i < h.length(); i++) {
            JSONObject x = h.optJSONObject(i);
            if (x == null) continue;
            for (String[] t : NativeCareerRepository.TROPHY_TYPES) if (repo.hasTrophy(x, t[0])) n++;
        }
        return n;
    }

    private View upcomingPanel(int n) {
        LinearLayout box = ui.section("SELANJUTNYA", "Jadwal ›");
        box.getChildAt(0).setOnClickListener(v -> shell.open("season", "Jadwal"));
        long me = sd.myTeam();
        int shown = 0;
        for (SeasonData.Match m : sd.teamMatches(sd.myState(), me)) {
            if (m.played()) continue;
            box.addView(resultRow(m, me));
            if (++shown >= n) break;
        }
        if (shown == 0) box.addView(ui.text("Tidak ada laga tersisa.", 12, ui.MUTED, false));
        return box;
    }

    private View clubScorers() throws JSONException {
        LinearLayout box = ui.section("PENCETAK GOL KLUB", "Karier");
        List<int[]> idx = new ArrayList<>();
        for (int i = 0; i < repo.playerCount(); i++) {
            JSONObject pl = repo.playerView(i);
            idx.add(new int[]{i, pl.optInt("goal", 0), pl.optInt("assist", 0)});
        }
        Collections.sort(idx, (x, y) -> y[1] != x[1] ? y[1] - x[1] : y[2] - x[2]);
        for (int k = 0; k < Math.min(6, idx.size()); k++) {
            int[] it = idx.get(k);
            LinearLayout r = ui.hbox();
            r.setPadding(0, ui.dp(8), 0, ui.dp(8));
            r.addView(avatar(repo.cardAt(it[0]), repo.displayName(it[0]), GameData.positionName(NativeCareerRepository.param(repo.playerView(it[0]), 0)), 34));
            TextView n = ui.single(repo.displayName(it[0]), 14, ui.TEXT, true);
            n.setPadding(ui.dp(10), 0, 0, 0);
            r.addView(n, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView v = ui.text(it[1] + " gol · " + it[2] + " assist", 12.5f, KxUi.GOLD, true);
            r.addView(v);
            final int index = it[0];
            r.setOnClickListener(x -> openEditor(index));
            box.addView(r);
        }
        return box;
    }

    /** Resolve provider photo identity separately from the internal career card ID. */
    private String photoProviderId(String card) {
        if (repo == null || card == null || card.trim().isEmpty()) return "";
        if (photoRepo != repo) {
            photoRepo = repo;
            playerPhotoIds.clear();
        }
        if (playerPhotoIds.containsKey(card)) return playerPhotoIds.get(card);
        String providerId = "";
        try {
            int index = repo.indexOfCard(card);
            if (index >= 0) providerId = repo.pesdbCardId(index);
        } catch (JSONException ignored) { }
        playerPhotoIds.put(card, providerId);
        return providerId;
    }

    /** Serial internal diperlukan agar mapping release tidak pernah cocok ke baris pemain yang salah. */
    private long photoPlayerSerial(String card) {
        if (repo == null || card == null || card.trim().isEmpty()) return -1L;
        try {
            int index = repo.indexOfCard(card);
            return index >= 0 ? repo.serialAt(index) : -1L;
        } catch (JSONException ignored) { return -1L; }
    }

    /** Real portrait when a PESDB identity/photo exists; otherwise the branded kit silhouette remains explicit fallback. */
    private View avatar(String card, String name, String pos, int sizeDp) {
        PlayerPhotoView v = new PlayerPhotoView(a);
        v.setPlayer(name, pos);
        int[] kit = kitColors();
        v.setKit(kit[0], kit[1]);
        // Set provider ID first so its auto-fetch path is ready when the internal card is assigned.
        v.setPesdbCard(photoProviderId(card));
        v.setGamePlayerSerial(photoPlayerSerial(card));
        v.setCard(card);
        v.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(sizeDp), ui.dp(sizeDp)));
        return v;
    }

    /** Warna kaus klub (warna utama + kedua) dari tema klub. */
    private int[] kitColors() {
        long team = sd == null ? -1 : sd.myTeam();
        List<String> sw = ThemeManager.clubSwatches(team);
        int k1 = sw.isEmpty() ? ui.ACCENT : ThemeManager.hex(sw.get(0));
        int k2 = sw.size() > 1 ? ThemeManager.hex(sw.get(1)) : KxUi.mix(k1, 0xFFFFFFFF, 0.5f);
        return new int[]{k1, k2};
    }

    /** Editor data pemain hanya untuk karier Offline dan akun VIP. Online tidak pernah membuka editor. */
    private void openEditor(int index) {
        if (!host.offlineCareerActive() || host.save() == null || repo == null || sd == null) {
            toast("Editor hanya tersedia pada karier Offline.");
            return;
        }
        if (!VipStatus.require(a, NativeVipAccessPolicy.Feature.ADVANCED_PLAYER_EDITOR)) return;
        final String sec = shell.section(), tb = shell.tab();
        host.career().showPlayerEditor(index, () -> shell.open(sec, tb));
    }

    // ------------------------------------------------------------------ Skuad (lapangan)

    private View squad() throws JSONException {
        LinearLayout p = newPage();
        NativeCareerRepository.SquadView sv = repo.squad();
        Map<String, Integer> idxOf = new HashMap<>();
        for (int i = 0; i < repo.playerCount(); i++) idxOf.put(repo.cardAt(i), i);
        String captainCard = sv.captain >= 0 ? sv.cardOf(sv.captain) : null;
        PitchView.Token[] tokens = new PitchView.Token[11];
        int ratingSum = 0, ratingN = 0;
        for (int s = 0; s < 11; s++) {
            PitchView.Token t = new PitchView.Token();
            JSONObject f = sv.formation.optJSONObject(s);
            double py = f == null ? 52 : f.optDouble("position_y", 52);
            double px = f == null ? 3 : f.optDouble("position_x", 3);
            t.leftPct = (float) (0.93 * py + 1.1);
            t.bottomPct = (float) (6.5 + 1.85 * px);
            t.role = f == null ? "?" : GameData.positionName(f.optInt("role", -1));
            int k = sv.listIndexOfSlot(s);
            String c = k < 0 ? null : sv.cardOf(k);
            Integer i = c == null ? null : idxOf.get(c);
            if (i == null) t.empty = true;
            else {
                String nm = repo.displayName(i);
                t.name = KxUi.shortName(nm);
                t.initials = KxUi.initials(nm);
                t.rating = repo.playerView(i).optInt("_overall", 0);
                ratingSum += t.rating; ratingN++;
                t.captain = c.equals(captainCard);
                t.injured = repo.isInjured(c);
                t.selected = c.equals(pitchSel);
            }
            tokens[s] = t;
        }
        FrameLayout pitchFrame = new FrameLayout(a);
        PitchView pitch = new PitchView(a);
        // Samakan proporsi lapangan dengan referensi legacy: 68:100 pada portrait.
        // Landscape tetap lebih ringkas agar kolom lapangan dan cadangan seimbang.
        pitch.setAspect(land ? 1.12f : 1.47f);
        pitch.setAccent(ui.ACCENT);
        int[] kit = kitColors();
        pitch.setKit(kit[0], kit[1]);
        pitch.setTokens(tokens);
        pitch.setListener(new PitchView.Listener() {
            @Override public void onSlotTapped(int slot) {
                try {
                    int k = sv.listIndexOfSlot(slot);
                    String c = k < 0 ? null : sv.cardOf(k);
                    if (pitchSel == null) {
                        if (c == null) { toast("Pilih pemain dulu, lalu ketuk slot kosong"); return; }
                        pitchSel = c;
                    } else if (c != null && c.equals(pitchSel)) {
                        pitchSel = null;
                    } else {
                        String err = c == null ? repo.placePlayer(pitchSel, slot) : repo.swapPlayers(pitchSel, c);
                        pitchSel = null;
                        toast(err != null ? err : "Susunan diperbarui");
                    }
                    shell.refresh();
                } catch (Exception e) { toast(GameLabels.msg(e)); }
            }
            @Override public void onSlotLongPressed(int slot) {
                try {
                    int k = sv.listIndexOfSlot(slot);
                    String c = k < 0 ? null : sv.cardOf(k);
                    if (c == null) return;
                    repo.setCaptainCard(c);
                    toast("Kapten diganti");
                    shell.refresh();
                } catch (Exception e) { toast(GameLabels.msg(e)); }
            }
        });
        float aspect = land ? 1.12f : 1.47f;
        FrameLayout.LayoutParams pitchLp;
        if (land) {
            // Lanskap: tinggikan selebar mungkin tapi jangan melebihi tinggi layar, lalu tengahkan.
            int availH = a.getResources().getConfiguration().screenHeightDp - 96;
            int pitchW = Math.max(ui.dp(230), Math.min(ui.dp(availH / aspect), ui.dp(360)));
            pitchLp = new FrameLayout.LayoutParams(pitchW, -2);
            pitchLp.gravity = Gravity.CENTER_HORIZONTAL;
        } else {
            pitchLp = new FrameLayout.LayoutParams(-1, -2);
        }
        pitchFrame.addView(pitch, pitchLp);
        TextView avg = ui.text("Rata-rata rating  " + (ratingN == 0 ? "-" : String.valueOf(Math.round(ratingSum / (float) ratingN))), 12, ui.TEXT, true);
        avg.setBackground(ui.rect(0xCC0B0D12, 12, 0));
        avg.setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6));
        FrameLayout.LayoutParams al = new FrameLayout.LayoutParams(-2, -2);
        al.leftMargin = ui.dp(16);
        al.topMargin = ui.dp(18);
        pitchFrame.addView(avg, al);

        LinearLayout leftCol = ui.vbox();
        leftCol.addView(pitchFrame);
        leftCol.addView(ui.text("Ketuk 2 pemain untuk tukar · tahan = kapten", 11, ui.MUTED, false), ui.margins(0, 8, 0, 0));

        LinearLayout bench = ui.panel();
        List<Integer> substitutes = new ArrayList<>();
        List<Integer> reserves = new ArrayList<>();
        java.util.HashSet<String> starters = new java.util.HashSet<>();
        for (int slot = 0; slot < 11; slot++) {
            int k = sv.listIndexOfSlot(slot);
            if (k >= 0) starters.add(sv.cardOf(k));
        }
        for (int i = 0; i < repo.playerCount(); i++) {
            String card = repo.cardAt(i);
            if (starters.contains(card)) continue;
            int listIndex = -1;
            for (int k = 0; k < sv.list.length(); k++) {
                if (card.equals(sv.cardOf(k))) { listIndex = k; break; }
            }
            int slot = listIndex < 0 ? -1 : sv.slotOf(listIndex);
            if (slot >= 11 && slot < 23) substitutes.add(i);
            else reserves.add(i);
        }
        final boolean gameDesc = gameSortDesc != null ? gameSortDesc
                : ("Lelah".equals(gameSort) || "Usia".equals(gameSort) || "OVR".equals(gameSort));
        Comparator<Integer> gameComparator = (x, y) -> {
            try {
                JSONObject px = repo.playerView(x), py = repo.playerView(y);
                int c;
                switch (gameSort) {
                    case "Nama": c = repo.displayName(x).compareToIgnoreCase(repo.displayName(y)); break;
                    case "Usia": c = NativeCareerRepository.age(px) - NativeCareerRepository.age(py); break;
                    case "Lelah": c = repo.fatigue(repo.cardAt(x)) - repo.fatigue(repo.cardAt(y)); break;
                    case "Posisi": c = NativeCareerRepository.param(px, 0) - NativeCareerRepository.param(py, 0); break;
                    case "OVR": c = px.optInt("_overall", 0) - py.optInt("_overall", 0); break;
                    default: c = 0;
                }
                return gameDesc ? -c : c;
            } catch (Exception ignored) { return x - y; }
        };
        if (!"Slot".equals(gameSort)) {
            Collections.sort(substitutes, gameComparator);
            Collections.sort(reserves, gameComparator);
        } else {
            Collections.sort(substitutes, (x, y) -> {
                int sx = 99, sy = 99;
                try { for (int k=0;k<sv.list.length();k++) { if (repo.cardAt(x).equals(sv.cardOf(k))) sx=sv.slotOf(k); if (repo.cardAt(y).equals(sv.cardOf(k))) sy=sv.slotOf(k); } } catch (Exception ignored) { }
                return sx - sy;
            });
        }
        bench.addView(ui.header("SUBSTITUTES  " + substitutes.size() + "/12", "OVR  ·  Status  ·  Lelah"));
        bench.addView(chipRow(new String[]{"Slot", "OVR", "Posisi", "Nama", "Usia", "Lelah"},
                gameSort, it -> { gameSort = it; gameSortDesc = null; shell.refresh(); }),
                ui.margins(0, 0, 0, 8));
        LinearLayout sortDirection = ui.hbox();
        TextView direction = ui.text(gameDesc ? "↓ Turun" : "↑ Naik", 11, ui.TEXT, true);
        direction.setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6));
        direction.setBackground(ui.rect(ui.PANEL2, 10, ui.LINE));
        direction.setOnClickListener(v -> { gameSortDesc = !gameDesc; shell.refresh(); });
        sortDirection.addView(direction);
        bench.addView(sortDirection, ui.margins(0, 0, 0, 8));
        JSONObject formX = null;
        try { JSONObject fm = repo.metaObject("iml_form_v1"); formX = fm == null ? null : fm.optJSONObject("x"); } catch (JSONException ignored) { }
        if ("Slot".equals(gameSort)) {
            for (int slot = 11; slot < 23; slot++) {
                int listIndex = sv.listIndexOfSlot(slot);
                if (listIndex >= 0) {
                    String card = sv.cardOf(listIndex);
                    Integer playerIndex = idxOf.get(card);
                    if (playerIndex != null) addGameSquadRow(bench, playerIndex, formX);
                } else {
                    final int emptySlot = slot;
                    TextView empty = ui.text("＋  Slot cadangan kosong  ·  " + (slot - 10), 11, ui.MUTED, false);
                    empty.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
                    empty.setBackground(ui.rect(ui.PANEL2, 10, ui.LINE));
                    empty.setOnClickListener(v -> {
                        if (pitchSel == null) { toast("Pilih pemain dari daftar, lalu ketuk slot kosong"); return; }
                        try {
                            String err = repo.placePlayer(pitchSel, emptySlot);
                            pitchSel = null;
                            toast(err == null ? "Pemain masuk slot cadangan" : err);
                            shell.refresh();
                        } catch (Exception e) { toast(GameLabels.msg(e)); }
                    });
                    bench.addView(empty, ui.margins(0, 0, 0, 6));
                }
            }
        } else {
            for (int i : substitutes) addGameSquadRow(bench, i, formX);
            for (int slot = 11; slot < 23; slot++) if (sv.listIndexOfSlot(slot) < 0) {
                final int emptySlot = slot;
                TextView empty = ui.text("＋  Slot cadangan kosong  ·  " + (slot - 10), 11, ui.MUTED, false);
                empty.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
                empty.setBackground(ui.rect(ui.PANEL2, 10, ui.LINE));
                empty.setOnClickListener(v -> {
                    if (pitchSel == null) { toast("Pilih pemain dari daftar, lalu ketuk slot kosong"); return; }
                    try {
                        String err = repo.placePlayer(pitchSel, emptySlot);
                        pitchSel = null;
                        toast(err == null ? "Pemain masuk slot cadangan" : err);
                        shell.refresh();
                    } catch (Exception e) { toast(GameLabels.msg(e)); }
                });
                bench.addView(empty, ui.margins(0, 0, 0, 6));
            }
        }
        if (!reserves.isEmpty()) {
            bench.addView(ui.header("RESERVES  " + reserves.size(), "Pemain di luar 23 slot"));
            for (int i : reserves) addGameSquadRow(bench, i, formX);
        }
        if (pitchSel != null) {
            LinearLayout actions = ui.hbox();
            TextView selected = ui.text("Pemain dipilih", 11, ui.MUTED, false);
            actions.addView(selected, new LinearLayout.LayoutParams(0, -2, 1f));
            android.widget.Button edit = ui.button("Edit", true);
            Integer selectedIndex = idxOf.get(pitchSel);
            edit.setEnabled(selectedIndex != null);
            edit.setOnClickListener(v -> { if (selectedIndex != null) openEditor(selectedIndex); });
            actions.addView(edit);
            android.widget.Button cancel = ui.button("Batal", false);
            cancel.setOnClickListener(v -> { pitchSel = null; shell.refresh(); });
            actions.addView(cancel, ui.margins(6, 0, 0, 0));
            bench.addView(actions, ui.margins(0, 10, 0, 0));
        }
        android.widget.Button full = ui.button("Formasi & slot lengkap", false);
        full.setOnClickListener(v -> shell.open("editor", "Formasi"));
        bench.addView(full, ui.margins(0, 10, 0, 0));
        p.addView(ui.columns(land, new float[]{1.1f, 1f}, leftCol, bench));
        return wrap(p);
    }

    private void addGameSquadRow(LinearLayout parent, int i, JSONObject formX) throws JSONException {
        String card = repo.cardAt(i);
        JSONObject pl = repo.playerView(i);
        String pos = GameData.positionName(NativeCareerRepository.param(pl, 0));
        boolean injured = repo.isInjured(card);
        LinearLayout row = ui.hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(ui.dp(9), ui.dp(9), ui.dp(9), ui.dp(9));
        row.setBackground(ui.rect(card.equals(pitchSel) ? KxUi.alpha(ui.ACCENT, 0.20f) : ui.PANEL,
                12, card.equals(pitchSel) ? ui.ACCENT : ui.LINE));
        row.addView(avatar(card, repo.displayName(i), pos, 48), sized(ui.dp(48), ui.dp(64), 0, 0));
        LinearLayout info = ui.vbox();
        info.setPadding(ui.dp(9), 0, ui.dp(4), 0);
        TextView name = ui.text(repo.displayName(i), 13, injured ? KxUi.RED : ui.TEXT, true);
        name.setMaxLines(2);
        info.addView(name);
        info.addView(ui.text(pos + "  ·  " + (injured ? "Cedera" : "Siap"), 10,
                injured ? KxUi.RED : ui.MUTED, false), ui.margins(0, 4, 0, 0));
        row.addView(info, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout metrics = ui.vbox();
        metrics.setGravity(Gravity.CENTER);
        metrics.addView(ui.rating(pl.optInt("_overall", 0), 15));
        String grade = "-";
        if (formX != null && formX.has(card)) {
            double value = formX.optDouble(card, 0);
            grade = value >= 1.35 ? "A" : value >= 0.45 ? "B" : value >= -0.45 ? "C" : value >= -1.35 ? "D" : "E";
        }
        TextView status = ui.num(grade, 13, GameLabels.gradeColor(grade));
        status.setGravity(Gravity.CENTER);
        metrics.addView(status, ui.margins(0, 3, 0, 0));
        TextView fatigue = ui.num("Lelah " + repo.fatigue(card), 10,
                repo.fatigue(card) > 0 ? KxUi.YELLOW : KxUi.GREEN);
        fatigue.setGravity(Gravity.CENTER);
        metrics.addView(fatigue, ui.margins(0, 2, 0, 0));
        row.addView(metrics);
        row.setOnClickListener(v -> { pitchSel = card.equals(pitchSel) ? null : card; shell.refresh(); });
        parent.addView(row, ui.margins(0, 0, 0, 6));
    }

    // ------------------------------------------------------------------ Editor › Formasi

    private int fmPreset;
    private boolean fmDefensive;
    private final java.util.ArrayDeque<int[]> fmUndo = new java.util.ArrayDeque<>(); // {preset, def, slot, x, y}
    private Object fmUndoSave;
    private android.widget.ScrollView fmScroll;
    private int fmScrollY = -1;

    /** Titik save (x = kedalaman 0–50, y = lebar 0–100) ⇄ persen papan, rumus sama dengan PitchView. */
    private static float fmLeft(double y) { return (float) Math.max(2, Math.min(98, 0.93 * y + 1.1)); }
    private static float fmBottom(double x) { return (float) Math.max(2, Math.min(98, 6.5 + 1.85 * x)); }
    private static int fmY(float left) { return NativeCareerRepository.clamp(Math.round((left - 1.1f) / 0.93f), 0, 100); }
    private static int fmX(float bottom) { return NativeCareerRepository.clamp(Math.round((bottom - 6.5f) / 1.85f), 0, 50); }

    private View formationEditor() throws JSONException {
        if (fmUndoSave != host.save()) { fmUndo.clear(); fmUndoSave = host.save(); }
        LinearLayout p = newPage();
        addPageIntro(p, "EDITOR / FORMASI", "Editor formasi",
                "Atur posisi starter di lapangan dan susunan pemain cadangan.",
                "Formasi klub aktif");
        int presets = repo.formationPresetCount();
        if (presets == 0) { p.addView(ui.text("Formasi tidak tersedia di save ini.", 13, ui.MUTED, false)); return wrap(p); }
        if (fmPreset >= presets) fmPreset = 0;
        final NativeCareerRepository.SquadView sv = repo.squad();
        final JSONArray pts = repo.formationPoints(fmPreset, fmDefensive);
        final Map<String, Integer> idxOf = new HashMap<>();
        for (int i = 0; i < repo.playerCount(); i++) idxOf.put(repo.cardAt(i), i);
        final String captainCard = sv.captain >= 0 ? sv.cardOf(sv.captain) : null;

        // ---- papan: geser titik pemain
        String style = repo.formationStyle(fmPreset).trim();
        if (style.matches("\\d*")) style = ""; // di save berupa kode angka, tidak berarti bagi pemain
        LinearLayout board = ui.section("FORMASI", style);
        if (presets > 1) {
            String[] names = new String[presets];
            for (int i = 0; i < presets; i++) names[i] = "Preset " + (i + 1);
            board.addView(chipRow(names, "Preset " + (fmPreset + 1), it -> {
                fmPreset = Integer.parseInt(it.substring(7).trim()) - 1;
                shell.refresh();
            }), ui.margins(0, 0, 0, 8));
        }
        board.addView(chipRow(new String[]{"Ofensif", "Defensif"}, fmDefensive ? "Defensif" : "Ofensif", it -> {
            fmDefensive = "Defensif".equals(it);
            shell.refresh();
        }), ui.margins(0, 0, 0, 10));
        final int n = Math.min(11, pts.length());
        final PitchView.Token[] tokens = new PitchView.Token[n];
        for (int s = 0; s < n; s++) {
            JSONObject f = pts.optJSONObject(s);
            PitchView.Token t = new PitchView.Token();
            t.leftPct = fmLeft(f == null ? 52 : f.optDouble("position_y", 52));
            t.bottomPct = fmBottom(f == null ? 3 : f.optDouble("position_x", 3));
            t.role = f == null ? "?" : GameData.positionName(f.optInt("role", -1));
            int k = sv.listIndexOfSlot(s);
            String c = k < 0 ? null : sv.cardOf(k);
            Integer i = c == null ? null : idxOf.get(c);
            if (i == null) t.empty = true;
            else {
                String nm = repo.displayName(i);
                t.name = KxUi.shortName(nm);
                t.initials = KxUi.initials(nm);
                t.rating = repo.playerView(i).optInt("_overall", 0);
                t.captain = c.equals(captainCard);
            }
            tokens[s] = t;
        }
        final TextView info = ui.text("Geser pemain untuk memindah · tahan = atur angka", 11.5f, ui.MUTED, false);
        final android.widget.Button undo = ui.button("Urungkan", false);
        undo.setEnabled(!fmUndo.isEmpty());
        undo.setAlpha(fmUndo.isEmpty() ? 0.45f : 1f);
        undo.setOnClickListener(v -> fmUndoLast());
        PitchView pitch = new PitchView(a);
        float aspect = land ? 1.12f : 1.08f;
        pitch.setAspect(aspect);
        pitch.setAccent(ui.ACCENT);
        int[] kit = kitColors();
        pitch.setKit(kit[0], kit[1]);
        pitch.setTokens(tokens);
        pitch.setDraggable(true, true);
        pitch.setListener(new PitchView.Listener() {
            @Override public void onSlotTapped(int slot) { info.setText(fmPointInfo(slot, pts.optJSONObject(slot), tokens[slot])); }
            @Override public void onSlotLongPressed(int slot) { fmEditNumbers(slot, pts.optJSONObject(slot)); }
            @Override public void onSlotMoved(int slot, float left, float bottom) {
                JSONObject f = pts.optJSONObject(slot);
                if (f == null) return;
                int ox = f.optInt("position_x"), oy = f.optInt("position_y");
                int nx = fmX(bottom), ny = fmY(left);
                tokens[slot].leftPct = fmLeft(ny);
                tokens[slot].bottomPct = fmBottom(nx);
                pitch.invalidate();
                if (nx == ox && ny == oy) return;
                try {
                    repo.setFormationPoint(fmPreset, fmDefensive, slot, nx, ny);
                    f.put("position_x", nx);
                    f.put("position_y", ny);
                    fmUndo.push(new int[]{fmPreset, fmDefensive ? 1 : 0, slot, ox, oy});
                    info.setText(fmPointInfo(slot, f, tokens[slot]));
                    undo.setEnabled(true);
                    undo.setAlpha(1f);
                    shell.refreshStatus();
                } catch (Exception e) { toast(GameLabels.msg(e)); shell.refresh(); }
            }
        });
        FrameLayout pitchFrame = new FrameLayout(a);
        FrameLayout.LayoutParams pitchLp;
        if (land) {
            int availH = a.getResources().getConfiguration().screenHeightDp - 96;
            int pitchW = Math.max(ui.dp(230), Math.min(ui.dp(availH / aspect), ui.dp(360)));
            pitchLp = new FrameLayout.LayoutParams(pitchW, -2);
            pitchLp.gravity = Gravity.CENTER_HORIZONTAL;
        } else {
            pitchLp = new FrameLayout.LayoutParams(-1, -2);
        }
        pitchFrame.addView(pitch, pitchLp);
        board.addView(pitchFrame);
        LinearLayout under = ui.hbox();
        under.setGravity(Gravity.CENTER_VERTICAL);
        under.addView(info, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams ul = new LinearLayout.LayoutParams(-2, -2);
        ul.leftMargin = ui.dp(8);
        under.addView(undo, ul);
        board.addView(under, ui.margins(0, 10, 0, 0));

        // ---- susunan: slot, cadangan, kapten
        Integer capIdx = captainCard == null ? null : idxOf.get(captainCard);
        LinearLayout lineup = ui.section("SUSUNAN", capIdx == null ? "Kapten belum dipilih"
                : Lang.t("Kapten") + ": " + KxUi.shortName(repo.displayName(capIdx)));
        java.util.HashSet<String> placed = new java.util.HashSet<>();
        lineup.addView(fmGroup("STARTER"));
        for (int s = 0; s < 24; s++) {
            if (s == 11) lineup.addView(fmGroup("CADANGAN"), ui.margins(0, 12, 0, 0));
            int k = sv.listIndexOfSlot(s);
            String c = k < 0 ? null : sv.cardOf(k);
            if (c != null) placed.add(c);
            JSONObject f = s < n ? pts.optJSONObject(s) : null;
            String role = s < 11 && f != null ? GameData.positionName(f.optInt("role", -1)) : null;
            lineup.addView(fmRow(s < 11 ? String.valueOf(s + 1) : "S" + (s - 10), c, c == null ? null : idxOf.get(c), role, s, captainCard));
            lineup.addView(ui.divider());
        }
        List<Integer> rest = new ArrayList<>();
        for (int i = 0; i < repo.playerCount(); i++) if (!placed.contains(repo.cardAt(i))) rest.add(i);
        Collections.sort(rest, (x, y) -> {
            try { return repo.playerView(y).optInt("_overall") - repo.playerView(x).optInt("_overall"); }
            catch (JSONException e) { return 0; }
        });
        if (!rest.isEmpty()) {
            lineup.addView(fmGroup("TIDAK DIPASANG"), ui.margins(0, 12, 0, 0));
            for (int i : rest) {
                lineup.addView(fmRow("–", repo.cardAt(i), i, null, -1, captainCard));
                lineup.addView(ui.divider());
            }
        }
        p.addView(ui.columns(land, new float[]{1.1f, 1f}, board, lineup));
        View w = wrap(p);
        if (w instanceof android.widget.ScrollView) {
            final android.widget.ScrollView sc = (android.widget.ScrollView) w;
            fmScroll = sc;
            final int y = fmScrollY;
            fmScrollY = -1;
            if (y > 0) sc.post(() -> sc.scrollTo(0, y));
        }
        return w;
    }

    private View fmGroup(String label) {
        TextView t = ui.text(label, 11, ui.ACCENT, true);
        t.setPadding(ui.dp(4), ui.dp(4), 0, ui.dp(4));
        return t;
    }

    private String fmPointInfo(int slot, JSONObject f, PitchView.Token t) {
        if (f == null) return "";
        String who = t == null || t.empty ? "" : " · " + t.name;
        return Lang.t("Titik") + " " + (slot + 1) + " · " + GameData.positionName(f.optInt("role", -1)) + who
                + "   X " + f.optInt("position_x") + " / Y " + f.optInt("position_y");
    }

    private View fmRow(String badge, final String card, Integer i, String role, final int slot, String captainCard) {
        LinearLayout row = ui.hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(ui.dp(2), ui.dp(8), ui.dp(4), ui.dp(8));
        TextView b = ui.num(badge, 12, ui.MUTED);
        b.setGravity(Gravity.CENTER);
        row.addView(b, new LinearLayout.LayoutParams(ui.dp(30), -2));
        if (i == null) {
            if (role != null) row.addView(ui.posChip(role));
            TextView nm = ui.single(card == null ? "Kosong" : "Pemain tidak dikenal", 13, ui.MUTED, false);
            nm.setPadding(ui.dp(10), 0, 0, 0);
            row.addView(nm, new LinearLayout.LayoutParams(0, -2, 1f));
            if (slot >= 0) row.setOnClickListener(v -> fmFillSlot(slot));
            return row;
        }
        JSONObject pl;
        try { pl = repo.playerView(i); } catch (JSONException e) { pl = new JSONObject(); }
        String pos = role != null ? role : GameData.positionName(NativeCareerRepository.param(pl, 0));
        row.addView(ui.posChip(pos));
        String nm0;
        boolean inj;
        try { nm0 = repo.displayName(i); inj = repo.isInjured(card); } catch (JSONException e) { nm0 = card; inj = false; }
        final String name = nm0;
        TextView nm = ui.single(name, 14, inj ? KxUi.RED : ui.TEXT, true);
        nm.setPadding(ui.dp(10), 0, ui.dp(6), 0);
        row.addView(nm, new LinearLayout.LayoutParams(0, -2, 1f));
        final boolean cap = card.equals(captainCard);
        if (cap) {
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
            cl.rightMargin = ui.dp(8);
            row.addView(ui.chip("C", KxUi.INK, KxUi.YELLOW), cl);
        }
        row.addView(ui.rating(pl.optInt("_overall", 0), 15));
        row.setOnClickListener(v -> fmActions(card, name, slot, cap));
        return row;
    }

    private void fmRefresh() {
        fmScrollY = fmScroll == null ? -1 : fmScroll.getScrollY();
        shell.refresh();
    }

    private void fmActions(final String card, String name, int slot, boolean captain) {
        final List<String> opts = new ArrayList<>();
        opts.add("Pindah ke slot…");
        if (slot >= 0) opts.add("Keluarkan dari susunan");
        if (!captain) opts.add("Jadikan kapten");
        String[] labels = new String[opts.size()];
        for (int j = 0; j < labels.length; j++) labels[j] = Lang.t(opts.get(j));
        new KxDialog(a)
                .setTitle(name)
                .setItems(labels, (d, w) -> {
                    String o = opts.get(w);
                    try {
                        if (o.startsWith("Pindah")) { fmPickSlot(card); return; }
                        String err = null;
                        if (o.startsWith("Keluarkan")) err = repo.reservePlayer(card);
                        else repo.setCaptainCard(card);
                        toast(Lang.t(err != null ? err : o.startsWith("Jadikan") ? "Kapten diganti" : "Susunan diperbarui"));
                        fmRefresh();
                    } catch (Exception e) { toast(GameLabels.msg(e)); }
                })
                .setNegativeButton(Lang.t("Batal"), null)
                .show();
    }

    private void fmPickSlot(final String card) {
        try {
            NativeCareerRepository.SquadView sv = repo.squad();
            JSONArray pts = repo.formationPoints(fmPreset, fmDefensive);
            Map<String, Integer> idxOf = new HashMap<>();
            for (int i = 0; i < repo.playerCount(); i++) idxOf.put(repo.cardAt(i), i);
            String[] labels = new String[24];
            for (int s = 0; s < 24; s++) {
                int k = sv.listIndexOfSlot(s);
                String c = k < 0 ? null : sv.cardOf(k);
                Integer i = c == null ? null : idxOf.get(c);
                String occ = i == null ? Lang.t("kosong") : KxUi.shortName(repo.displayName(i));
                JSONObject f = s < 11 ? pts.optJSONObject(s) : null;
                labels[s] = (s < 11 ? Lang.t("Starter") + " " + (s + 1) + (f == null ? "" : " · " + GameData.positionName(f.optInt("role", -1)))
                        : Lang.t("Cadangan") + " " + (s - 10)) + "  —  " + occ;
            }
            new KxDialog(a)
                    .setTitle(Lang.t("Pindah ke slot"))
                    .setItems(labels, (d, w) -> {
                        try {
                            String err = repo.placePlayer(card, w);
                            toast(Lang.t(err != null ? err : "Susunan diperbarui"));
                            fmRefresh();
                        } catch (Exception e) { toast(GameLabels.msg(e)); }
                    })
                    .setNegativeButton(Lang.t("Batal"), null)
                    .show();
        } catch (Exception e) { toast(GameLabels.msg(e)); }
    }

    /** Slot kosong: pilih pemain untuk mengisinya. */
    private void fmFillSlot(final int slot) {
        try {
            final List<Integer> cand = new ArrayList<>();
            for (int i = 0; i < repo.playerCount(); i++) cand.add(i);
            Collections.sort(cand, (x, y) -> {
                try { return repo.playerView(y).optInt("_overall") - repo.playerView(x).optInt("_overall"); }
                catch (JSONException e) { return 0; }
            });
            String[] labels = new String[cand.size()];
            for (int j = 0; j < labels.length; j++) {
                int i = cand.get(j);
                JSONObject pl = repo.playerView(i);
                labels[j] = GameData.positionName(NativeCareerRepository.param(pl, 0)) + "   " + repo.displayName(i) + "   " + pl.optInt("_overall", 0);
            }
            new KxDialog(a)
                    .setTitle(slot < 11 ? Lang.t("Starter") + " " + (slot + 1) : Lang.t("Cadangan") + " " + (slot - 10))
                    .setItems(labels, (d, w) -> {
                        try {
                            String err = repo.placePlayer(repo.cardAt(cand.get(w)), slot);
                            toast(Lang.t(err != null ? err : "Susunan diperbarui"));
                            fmRefresh();
                        } catch (Exception e) { toast(GameLabels.msg(e)); }
                    })
                    .setNegativeButton(Lang.t("Batal"), null)
                    .show();
        } catch (Exception e) { toast(GameLabels.msg(e)); }
    }

    /** Tahan titik: isi angka persis (x kedalaman, y lebar). */
    private void fmEditNumbers(final int slot, final JSONObject f) {
        if (f == null) return;
        LinearLayout form = ui.vbox();
        form.setPadding(ui.dp(20), ui.dp(8), ui.dp(20), 0);
        form.addView(ui.text("X · kedalaman (0–50)", 12, ui.MUTED, true));
        final EditText xi = new EditText(a);
        ui.styleInput(xi);
        xi.setInputType(InputType.TYPE_CLASS_NUMBER);
        xi.setSingleLine(true);
        xi.setText(String.valueOf(f.optInt("position_x")));
        form.addView(xi, ui.match());
        form.addView(ui.text("Y · lebar (0–100)", 12, ui.MUTED, true), ui.margins(0, 8, 0, 0));
        final EditText yi = new EditText(a);
        ui.styleInput(yi);
        yi.setInputType(InputType.TYPE_CLASS_NUMBER);
        yi.setSingleLine(true);
        yi.setText(String.valueOf(f.optInt("position_y")));
        form.addView(yi, ui.match());
        new KxDialog(a)
                .setTitle(Lang.t("Titik") + " " + (slot + 1) + " · " + GameData.positionName(f.optInt("role", -1)))
                .setView(form)
                .setNegativeButton(Lang.t("Batal"), null)
                .setPositiveButton(Lang.t("Simpan"), (d, w) -> {
                    try {
                        int x = Integer.parseInt(xi.getText().toString().trim());
                        int y = Integer.parseInt(yi.getText().toString().trim());
                        if (x < 0 || x > 50 || y < 0 || y > 100) { toast(Lang.t("X 0–50, Y 0–100")); return; }
                        int ox = f.optInt("position_x"), oy = f.optInt("position_y");
                        repo.setFormationPoint(fmPreset, fmDefensive, slot, x, y);
                        fmUndo.push(new int[]{fmPreset, fmDefensive ? 1 : 0, slot, ox, oy});
                        fmRefresh();
                    } catch (NumberFormatException e) {
                        toast(Lang.t("X 0–50, Y 0–100"));
                    } catch (Exception e) { toast(GameLabels.msg(e)); }
                })
                .show();
    }

    private void fmUndoLast() {
        int[] u = fmUndo.poll();
        if (u == null) return;
        try {
            repo.setFormationPoint(u[0], u[1] == 1, u[2], u[3], u[4]);
            fmPreset = u[0];
            fmDefensive = u[1] == 1;
            toast(Lang.t("Diurungkan"));
        } catch (Exception e) { toast(GameLabels.msg(e)); }
        fmRefresh();
    }

    // ------------------------------------------------------------------ Pemain (tabel)

    private void deleteCareerPlayer(int index) {
        if (!host.offlineCareerActive() || host.save() == null
                || !VipStatus.require(a, NativeVipAccessPolicy.Feature.ADVANCED_PLAYER_EDITOR)) return;
        try {
            String card = repo.cardAt(index);
            String name = repo.displayName(index);
            new KxDialog(a).setTitle("Hapus pemain")
                    .setMessage("Hapus " + name + " dari karier ini? Referensi skuad, World, kontrak, keuangan, dan data kesehatan terkait akan dibersihkan.")
                    .setNegativeButton("Batal", null)
                    .setPositiveButton("Hapus", (d, w) -> {
                        try {
                            repo.removePlayersByCard(Collections.singletonList(card));
                            repo = NativeCareerRepository.of(host.save());
                            sd = SeasonData.of(repo);
                            toast(name + " dihapus dari karier.");
                            shell.refresh();
                        } catch (Exception e) { toast(GameLabels.msg(e)); }
                    }).show();
        } catch (Exception e) { toast(GameLabels.msg(e)); }
    }

    private void deduplicateCareerPlayers() {
        if (!host.offlineCareerActive() || host.save() == null
                || !VipStatus.require(a, NativeVipAccessPolicy.Feature.ADVANCED_PLAYER_EDITOR)) return;
        new KxDialog(a).setTitle("Bersihkan kartu ganda")
                .setMessage("Untuk setiap nama yang sama, kartu dengan overall tertinggi dipertahankan. Jika nilainya sama, kartu yang lebih dulu tersimpan dipertahankan. Semua relasi kartu yang dihapus ikut dibersihkan.")
                .setNegativeButton("Batal", null)
                .setPositiveButton("Bersihkan", (d, w) -> {
                    try {
                        int removed = repo.deduplicatePlayersByName();
                        repo = NativeCareerRepository.of(host.save());
                        sd = SeasonData.of(repo);
                        toast(removed == 0 ? "Tidak ada kartu ganda." : removed + " kartu ganda dibersihkan.");
                        shell.refresh();
                    } catch (Exception e) { toast(GameLabels.msg(e)); }
                }).show();
    }

    private View playersTable() throws JSONException {
        LinearLayout p = newPage();
        addPageIntro(p, "PEMAIN / DATABASE", "Database pemain",
                "Cari, filter, urutkan, dan buka detail pemain dari satu daftar. Data mengikuti file karier aktif.",
                repo.playerCount() + " pemain");
        if (host.offlineCareerActive() && repo.freshCareer()) {
            android.widget.Button sync = ui.button("Sinkron pemain dari PESDB", false);
            sync.setOnClickListener(v -> host.career().showPesdbSyncDialog());
            p.addView(sync, ui.margins(0, 0, 0, 10));
        }
        NativeCareerRepository.SquadView sv = null;
        try { sv = repo.squad(); } catch (JSONException ignored) { }

        // ---- peringatan kartu bernama sama (index.html vPlayers; hanya tanpa pencarian)
        if (playerQuery.trim().isEmpty()) {
            Map<String, Integer> seen = new HashMap<>();
            int dup = 0;
            for (int i = 0; i < repo.playerCount(); i++) {
                String nm = NativeCareerRepository.normalizePlayerName(repo.resolvedName(i));
                if (nm.isEmpty()) continue;
                Integer c = seen.get(nm);
                if (c != null) dup++;
                seen.put(nm, c == null ? 1 : c + 1);
            }
            if (dup > 0) {
                LinearLayout w = ui.vbox();
                w.setBackground(ui.rect(ui.PANEL, 12, ui.LINE));
                w.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(12));
                w.addView(ui.text(dup + " kartu bernama sama (ganda).", 13, KxUi.YELLOW, false));
                if (host.offlineCareerActive() && VipStatus.active(a)) {
                    android.widget.Button clean = ui.button("Bersihkan · pertahankan overall terbaik", false);
                    clean.setOnClickListener(v -> deduplicateCareerPlayers());
                    w.addView(clean, ui.margins(0, 8, 0, 0));
                }
                p.addView(w, ui.margins(0, 0, 0, 10));
            }
        }

        // ---- bilah atas (index.html vPlayers): cari, urut, arah urutan
        android.widget.EditText q = new android.widget.EditText(a);
        q.setHint("Cari nama, posisi, negara, ID…");
        q.setText(playerQuery);
        q.setSingleLine(true);
        q.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        ui.styleInput(q);
        q.setOnEditorActionListener((tv, action, ev) -> {
            playerQuery = tv.getText().toString().trim();
            shell.refresh();
            return true;
        });
        p.addView(q, new LinearLayout.LayoutParams(-1, -2));
        final boolean desc = playerDesc != null ? playerDesc : !PLAYER_SORT_ASC.contains(playerSort);
        LinearLayout bar = ui.hbox();
        bar.addView(chipRow(new String[]{"Squad", "Usia", "CA", "PA", "Gaji", "Habis", "Main", "Gol", "Assist", "Skill", "Nomor", "Posisi", "Cedera", "Nama"}, playerSort, it -> { playerSort = it; playerDesc = null; shell.refresh(); }), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView dir = ui.text(desc ? "↓ Turun" : "↑ Naik", 12, ui.TEXT, true);
        dir.setGravity(Gravity.CENTER);
        dir.setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(10));
        dir.setBackground(ui.rect(ui.PANEL2, 10, ui.LINE));
        dir.setOnClickListener(v -> { playerDesc = !desc; shell.refresh(); });
        bar.addView(dir, ui.margins(6, 0, 0, 0));
        p.addView(bar, ui.margins(0, 8, 0, 0));
        p.addView(chipRow(new String[]{"Semua", "GK", "DF", "MF", "FW"}, playerFilter, it -> { playerFilter = it; shell.refresh(); }), ui.margins(0, 8, 0, 12));

        // ---- kumpulkan baris
        final String needle = playerQuery.toLowerCase(Locale.ROOT);
        List<Object[]> rows = new ArrayList<>();
        for (int i = 0; i < repo.playerCount(); i++) {
            JSONObject pl = repo.playerView(i);
            String pos = GameData.positionName(NativeCareerRepository.param(pl, 0));
            if (!"Semua".equals(playerFilter) && !GameLabels.group(pos).equals(playerFilter)) continue;
            String card = repo.cardAt(i);
            if (!needle.isEmpty()) {
                StringBuilder hay = new StringBuilder(repo.displayName(i)).append(' ')
                        .append(pos).append(' ')
                        .append(GameData.nationName(pl.optInt("_nation_id", -1))).append(' ')
                        .append(card).append(' ')
                        .append(repo.serialAt(i)).append(' ')
                        .append(pl.optString("_pesdb_card_id", ""));
                for (String skill : NativeCareerRepository.skills(pl))
                    hay.append(' ').append(GameData.skillName(skill));
                JSONArray styles = pl.optJSONArray("play_style");
                if (styles != null) {
                    int attack = styles.optInt(0, 0), defence = styles.optInt(1, 0);
                    if (attack > 0) hay.append(' ').append(GameData.PLAY_STYLE_ATTACK.get(attack));
                    if (defence > 0) hay.append(' ').append(GameData.PLAY_STYLE_DEFENCE.get(defence));
                }
                if (!hay.toString().toLowerCase(Locale.ROOT).contains(needle)) continue;
            }
            int num = -1, slot = 100000 + i;
            int grp = 2;
            if (sv != null) for (int k = 0; k < sv.list.length(); k++) {
                if (card.equals(sv.cardOf(k))) {
                    num = sv.list.optJSONObject(k).optInt("uniform_number", -1);
                    int sl = sv.slotOf(k);
                    if (sl >= 0 && sl < 23) { slot = sl * 100 + k; grp = sl < 11 ? 0 : 1; }
                    else slot = 50000 + k;
                    break;
                }
            }
            JSONObject ct = pl.optJSONObject("_iml_contract");
            rows.add(new Object[]{i, pl, pos, num, grp, ct == null ? 0 : ct.optInt("wage"), ct == null ? 9999 : ct.optInt("until", 9999), slot});
        }
        Collections.sort(rows, (x, y) -> {
            JSONObject px = (JSONObject) x[1], py = (JSONObject) y[1];
            int c;
            switch (playerSort) {
                case "Usia": c = NativeCareerRepository.age(px) - NativeCareerRepository.age(py); break;
                case "Posisi": c = GameData.positionId((String) x[2]) - GameData.positionId((String) y[2]); break;
                case "Gaji": c = (Integer) x[5] - (Integer) y[5]; break;
                case "Habis": c = (Integer) x[6] - (Integer) y[6]; break;
                case "Gol": c = px.optInt("goal") - py.optInt("goal"); break;
                case "Main": c = px.optInt("games") - py.optInt("games"); break;
                case "Assist": c = px.optInt("assist") - py.optInt("assist"); break;
                case "CA": c = caOf(px, "ca") - caOf(py, "ca"); break;
                case "PA": c = caOf(px, "pa") - caOf(py, "pa"); break;
                case "Skill": c = (px.optJSONArray("_skills") == null ? 0 : px.optJSONArray("_skills").length()) - (py.optJSONArray("_skills") == null ? 0 : py.optJSONArray("_skills").length()); break;
                case "Cedera": c = injuredInt(x[0]) - injuredInt(y[0]); break;
                case "Nama": try { c = repo.displayName((Integer) x[0]).toLowerCase(Locale.ROOT).compareTo(repo.displayName((Integer) y[0]).toLowerCase(Locale.ROOT)); } catch (JSONException e) { c = 0; } break;
                case "Nomor": c = ((Integer) x[3] < 0 ? 999 : (Integer) x[3]) - ((Integer) y[3] < 0 ? 999 : (Integer) y[3]); break;
                case "Rating": c = px.optInt("_overall") - py.optInt("_overall"); break;
                default: c = (Integer) x[7] - (Integer) y[7];
            }
            if (desc) c = -c;
            return c != 0 ? c : (Integer) x[0] - (Integer) y[0];
        });

        // Ringkasan skuad mengikuti hasil pencarian/filter aktif, bukan jumlah statis seluruh save.
        boolean grouped = sv != null && needle.isEmpty();
        int starters = 0, substitutes = 0, reserves = 0;
        for (Object[] row : rows) {
            int group = (Integer) row[4];
            if (group == 0) starters++;
            else if (group == 1) substitutes++;
            else reserves++;
        }
        View[] playerStats = grouped
                ? new View[]{idxStat("TERFILTER", String.valueOf(rows.size())),
                        idxStat("STARTER", String.valueOf(starters)),
                        idxStat("CADANGAN", String.valueOf(substitutes)),
                        idxStat("RESERVE", String.valueOf(reserves))}
                : new View[]{idxStat("HASIL", String.valueOf(rows.size())),
                        idxStat("TOTAL DATABASE", String.valueOf(repo.playerCount()))};
        p.addView(idxGrid(playerStats, land ? playerStats.length : Math.min(2, playerStats.length)),
                ui.margins(0, 0, 0, 12));

        // On wide landscape screens use the reference dashboard: roster, live player preview, profile.
        // Compact landscape and portrait retain the original readable player-card list.
        boolean wideDashboard = land && a.getResources().getDisplayMetrics().widthPixels / ui.density >= 760f;
        if (wideDashboard) {
            p.addView(playerDashboard(rows), ui.margins(0, 0, 0, 8));
        } else {
            String[] gname = {"Starters", "Substitutes", "Reserves"};
            for (int g = 0; g < (grouped ? 3 : 1); g++) {
                int n = 0;
                LinearLayout list = ui.vbox();
                for (Object[] r : rows) {
                    if (grouped && (Integer) r[4] != g) continue;
                    list.addView(playerCard((Integer) r[0], (JSONObject) r[1], (String) r[2], (Integer) r[3]), ui.margins(0, 0, 0, 8));
                    n++;
                }
                if (grouped) {
                    TextView h = ui.text(gname[g] + "  (" + n + ")", 15, ui.ACCENT2, true);
                    h.setLetterSpacing(0.02f);
                    p.addView(h, ui.margins(0, g == 0 ? 0 : 10, 0, 8));
                }
                if (n == 0) p.addView(ui.text(grouped ? (g == 2 ? "Tidak ada pemain reserve." : "Kosong.") : "Tidak ada hasil.", 12.5f, ui.MUTED, false), ui.margins(0, 0, 0, 8));
                else p.addView(list);
            }
        }
        p.addView(ui.text(repo.playerCount() + " kartu pemain.", 12, ui.MUTED, false), ui.margins(0, 4, 0, 0));
        return wrap(p);
    }

    /** Tiga area ringkas untuk layar Pemain landscape; semua data tetap berasal dari save aktif. */
    private View playerDashboard(List<Object[]> rows) throws JSONException {
        Object[] focus = null;
        if (selectedPlayerCard != null) {
            for (Object[] row : rows) {
                int index = (Integer) row[0];
                if (selectedPlayerCard.equals(repo.cardAt(index))) { focus = row; break; }
            }
        }
        if (focus == null && !rows.isEmpty()) {
            focus = rows.get(0);
            selectedPlayerCard = repo.cardAt((Integer) focus[0]);
        }

        int screenHeightDp = (int) (a.getResources().getDisplayMetrics().heightPixels / ui.density);
        int boardHeight = Math.max(300, Math.min(520, screenHeightDp - 190));
        LinearLayout board = ui.hbox();
        board.setGravity(Gravity.TOP);
        board.setClipChildren(false);
        board.setClipToPadding(false);

        // Left: compact selectable roster.
        LinearLayout roster = ui.vbox();
        roster.setPadding(ui.dp(10), ui.dp(10), ui.dp(10), ui.dp(8));
        roster.setBackground(ui.rect(ui.PANEL, 10, ui.LINE));
        roster.addView(ui.text("SKUAD  ·  " + rows.size(), 12, ui.TEXT, true));
        roster.addView(ui.text("Pilih pemain untuk melihat profil.", 10, ui.MUTED, false),
                ui.margins(0, 3, 0, 8));
        ScrollView rosterScroll = new ScrollView(a);
        rosterScroll.setVerticalScrollBarEnabled(false);
        LinearLayout rosterItems = ui.vbox();
        for (Object[] row : rows) {
            int index = (Integer) row[0];
            String card = repo.cardAt(index);
            rosterItems.addView(playerRosterRow(index, (JSONObject) row[1], (String) row[2],
                    (Integer) row[3], card, card.equals(selectedPlayerCard)),
                    ui.margins(0, 0, 0, 5));
        }
        rosterScroll.addView(rosterItems, new ScrollView.LayoutParams(-1, -2));
        roster.addView(rosterScroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        board.addView(roster, new LinearLayout.LayoutParams(0, ui.dp(boardHeight), 1.12f));

        // Center: live 2.5D figure that reuses the player's installed PESDB/Data Pack face.
        LinearLayout preview = ui.vbox();
        preview.setGravity(Gravity.CENTER_HORIZONTAL);
        preview.setPadding(ui.dp(8), ui.dp(10), ui.dp(8), ui.dp(8));
        preview.setBackground(ui.rect(ui.BG2, 10, ui.LINE));
        preview.addView(ui.caps("PREVIEW PEMAIN", 9, ui.ACCENT));
        if (focus != null) {
            int index = (Integer) focus[0];
            JSONObject player = (JSONObject) focus[1];
            String name = repo.displayName(index);
            String pos = (String) focus[2];
            int number = (Integer) focus[3];
            KxPlayerFigure figure = new KxPlayerFigure(a);
            int[] kit = kitColors();
            figure.setKit(kit[0], kit[1]);
            figure.setPlayer(name, number, "GK".equals(pos));
            figure.setCard(repo.cardAt(index));
            preview.addView(figure, new LinearLayout.LayoutParams(-1, 0, 1f));
            preview.addView(ui.text(name, 12.5f, ui.TEXT, true), ui.margins(0, 5, 0, 0));
            preview.addView(ui.text("Geser model untuk memutar", 9, ui.MUTED, false),
                    ui.margins(0, 3, 0, 0));
        } else {
            preview.addView(ui.text("Belum ada pemain untuk ditampilkan.", 11, ui.MUTED, false),
                    ui.margins(0, 24, 0, 0));
        }
        board.addView(preview, new LinearLayout.LayoutParams(0, ui.dp(boardHeight), 0.86f));

        // Right: player identity, core stats and actual PES parameters.
        board.addView(playerProfilePanel(focus), new LinearLayout.LayoutParams(0, ui.dp(boardHeight), 1.28f));
        return board;
    }

    private View playerRosterRow(int index, JSONObject player, String pos, int number,
            String card, boolean selected) throws JSONException {
        LinearLayout row = ui.hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(ui.dp(6), ui.dp(5), ui.dp(6), ui.dp(5));
        row.setBackground(ui.rect(selected ? KxUi.alpha(ui.ACCENT, 0.18f) : ui.PANEL2,
                8, selected ? ui.ACCENT : ui.LINE));
        row.addView(avatar(card, repo.displayName(index), pos, 38),
                new LinearLayout.LayoutParams(ui.dp(38), ui.dp(38)));
        LinearLayout info = ui.vbox();
        info.setPadding(ui.dp(7), 0, ui.dp(3), 0);
        info.addView(ui.single(repo.displayName(index), 10.5f, ui.TEXT, true));
        LinearLayout meta = ui.hbox();
        meta.setGravity(Gravity.CENTER_VERTICAL);
        meta.addView(ui.single(pos, 9.5f, ui.ACCENT, true));
        meta.addView(ui.single("  " + NativeCareerRepository.age(player) + " th", 9, ui.MUTED, false));
        if (number > 0) meta.addView(ui.single("  #" + number, 9, ui.MUTED, false));
        info.addView(meta);
        row.addView(info, new LinearLayout.LayoutParams(0, -2, 1f));
        int overall = player.optInt("_overall", 0);
        if (overall > 0) {
            TextView rating = ui.num(String.valueOf(overall), 13, ui.ACCENT);
            rating.setGravity(Gravity.CENTER);
            row.addView(rating, new LinearLayout.LayoutParams(ui.dp(26), -2));
        }
        row.setContentDescription("Pilih " + repo.displayName(index));
        row.setOnClickListener(v -> {
            try { selectedPlayerCard = repo.cardAt(index); shell.refresh(); }
            catch (JSONException e) { toast(GameLabels.msg(e)); }
        });
        return row;
    }

    private View playerProfilePanel(Object[] focus) throws JSONException {
        LinearLayout content = ui.vbox();
        content.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        content.setBackground(ui.rect(ui.PANEL, 10, ui.LINE));
        if (focus == null) {
            content.addView(ui.text("PROFIL PEMAIN", 12, ui.TEXT, true));
            content.addView(ui.text("Tidak ada pemain yang cocok dengan filter saat ini.", 11, ui.MUTED, false),
                    ui.margins(0, 10, 0, 0));
            return content;
        }

        int index = (Integer) focus[0];
        JSONObject player = (JSONObject) focus[1];
        String pos = (String) focus[2];
        int number = (Integer) focus[3];
        String name = repo.displayName(index);
        int overall = player.optInt("_overall", 0);
        int age = NativeCareerRepository.age(player);
        String nation = GameData.nationName(player.optInt("_nation_id", -1));
        content.addView(ui.caps("PROFIL PEMAIN", 9, ui.ACCENT));
        LinearLayout identity = ui.hbox();
        identity.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout names = ui.vbox();
        names.addView(ui.text(name, 17, ui.TEXT, true));
        names.addView(ui.text(pos + "  ·  " + age + " th  ·  " + (nation == null ? "-" : nation),
                10.5f, ui.MUTED, false), ui.margins(0, 3, 0, 0));
        identity.addView(names, new LinearLayout.LayoutParams(0, -2, 1f));
        if (overall > 0) {
            LinearLayout ratingBox = ui.vbox();
            ratingBox.setGravity(Gravity.CENTER);
            ratingBox.setBackground(ui.rect(KxUi.alpha(ui.ACCENT, 0.16f), 9,
                    KxUi.alpha(ui.ACCENT, 0.55f)));
            ratingBox.setPadding(ui.dp(9), ui.dp(5), ui.dp(9), ui.dp(5));
            ratingBox.addView(ui.caps("OVR", 8, ui.ACCENT));
            ratingBox.addView(ui.num(String.valueOf(overall), 24, ui.ACCENT));
            identity.addView(ratingBox, ui.margins(8, 0, 0, 0));
        }
        content.addView(identity, ui.margins(0, 7, 0, 0));

        int height = NativeCareerRepository.param(player, 47);
        int weight = NativeCareerRepository.param(player, 48);
        String foot = NativeCareerRepository.param(player, 43) == 1 ? "Kiri" : "Kanan";
        String meta = "Tinggi " + (height > 0 ? height + " cm" : "-")
                + "  ·  Berat " + (weight > 0 ? weight + " kg" : "-")
                + "  ·  Kaki " + foot;
        content.addView(ui.text(meta, 10, ui.MUTED, false), ui.margins(0, 7, 0, 0));

        LinearLayout record = ui.hbox();
        record.setPadding(0, ui.dp(8), 0, ui.dp(8));
        record.addView(idxStat("MAIN", String.valueOf(player.optInt("games"))), ui.weight(1, 6));
        record.addView(idxStat("GOL", String.valueOf(player.optInt("goal"))), ui.weight(1, 6));
        record.addView(idxStat("ASSIST", String.valueOf(player.optInt("assist"))), ui.weight(1, 6));
        content.addView(record, ui.margins(0, 5, 0, 0));

        JSONObject ca = player.optJSONObject("_iml_ca");
        if (ca != null) {
            content.addView(ui.text("CA  " + ca.optInt("ca") + "     PA  " + ca.optInt("pa"),
                    10.5f, ui.MUTED, true), ui.margins(0, 0, 0, 5));
        }
        content.addView(ui.caps("ATRIBUT UTAMA", 9, ui.MUTED), ui.margins(0, 4, 0, 5));
        int[][] attrs = {{14, 18}, {17, 20}, {21, 34}, {35, 40}};
        for (int[] group : attrs) {
            LinearLayout pair = ui.hbox();
            pair.setGravity(Gravity.CENTER_VERTICAL);
            pair.addView(playerAttributeBar(player, group[0]), new LinearLayout.LayoutParams(0, -2, 1f));
            pair.addView(playerAttributeBar(player, group[1]), ui.margins(7, 0, 0, 0));
            content.addView(pair, ui.margins(0, 0, 0, 5));
        }

        LinearLayout actions = ui.hbox();
        actions.setGravity(Gravity.CENTER_VERTICAL);
        if (host.offlineCareerActive() && host.save() != null) {
            android.widget.Button edit = ui.button("Edit Pemain", true);
            edit.setOnClickListener(v -> openEditor(index));
            actions.addView(edit, new LinearLayout.LayoutParams(0, ui.dp(40), 1f));
        } else {
            actions.addView(ui.text("Editor tersedia pada karier Offline.", 9.5f, ui.MUTED, false),
                    new LinearLayout.LayoutParams(0, -2, 1f));
        }
        if (number > 0) {
            android.widget.Button shirt = ui.button("#" + number, false);
            shirt.setOnClickListener(v -> editShirt(index, number));
            actions.addView(shirt, ui.margins(6, 0, 0, 0));
        }
        content.addView(actions, ui.margins(0, 8, 0, 0));
        return content;
    }

    private View playerAttributeBar(JSONObject player, int attribute) {
        String name = GameData.ABILITY_NAMES.get(attribute);
        if (name == null) name = "Atribut " + attribute;
        int value = Math.max(0, Math.min(99, NativeCareerRepository.param(player, attribute)));
        LinearLayout item = ui.vbox();
        LinearLayout title = ui.hbox();
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.addView(ui.single(name, 8.5f, ui.MUTED, false),
                new LinearLayout.LayoutParams(0, -2, 1f));
        title.addView(ui.num(String.valueOf(value), 10.5f, ui.TEXT));
        item.addView(title);
        android.widget.ProgressBar bar = new android.widget.ProgressBar(a, null,
                android.R.attr.progressBarStyleHorizontal);
        bar.setMax(99);
        bar.setProgress(value);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(ui.ACCENT));
        bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(ui.LINE));
        item.addView(bar, new LinearLayout.LayoutParams(-1, ui.dp(5)));
        return item;
    }

    private static int caOf(JSONObject pl, String key) {
        JSONObject c = pl.optJSONObject("_iml_ca");
        return c == null ? 0 : c.optInt(key, 0);
    }

    private int injuredInt(Object idx) {
        try { return repo.isInjured(repo.cardAt((Integer) idx)) ? 1 : 0; } catch (JSONException e) { return 0; }
    }

    /** Jenis kartu seperti index guessType(): dari awalan ID kartu; null bila tidak dikenal. */
    private static String cardTypeOf(String c) {
        if (c.length() <= 7) return "Standard";
        if (c.length() >= 14) {
            if (c.startsWith("89")) return "Big Time";
            if (c.startsWith("88")) return "Epic";
            if (c.startsWith("105")) return "Highlight";
            if (c.startsWith("106")) return "Show Time";
            if (c.startsWith("52")) return "Trending";
        }
        return null;
    }

    private static int[] cardTypeColors(String t) {
        String l = t.toLowerCase(Locale.ROOT);
        if (l.contains("show")) return new int[]{0xFF7B3FE4, 0xFFFFFFFF};
        if (l.contains("highlight")) return new int[]{0xFF0F8F83, 0xFFFFFFFF};
        if (l.contains("big")) return new int[]{0xFFC2410C, 0xFFFFFFFF};
        if (l.contains("epic")) return new int[]{0xFFE0B43A, 0xFF201600};
        if (l.contains("trending")) return new int[]{0xFF2E8B3D, 0xFFFFFFFF};
        return new int[]{0xFF4B5563, 0xFFFFFFFF};
    }

    /** Huruf form A–E dari iml_form_v1 (ambang sama dengan kolom Status di Susunan); null bila tidak ada. */
    private String formGrade(String card) {
        try {
            JSONObject fm = repo.metaObject("iml_form_v1");
            JSONObject x = fm == null ? null : fm.optJSONObject("x");
            if (x == null || !x.has(card)) return null;
            double v = x.optDouble(card, 0);
            return v >= 1.35 ? "A" : v >= 0.45 ? "B" : v >= -0.45 ? "C" : v >= -1.35 ? "D" : "E";
        } catch (JSONException e) { return null; }
    }

    /** Dialog ganti nomor punggung (1–99); bila bentrok, nomor ditukar dengan pemain lain (repo.setUniformNumber). */
    private void editShirt(final int index, int current) {
        final EditText in = new EditText(a);
        in.setInputType(InputType.TYPE_CLASS_NUMBER);
        in.setText(String.valueOf(current));
        in.setSelectAllOnFocus(true);
        ui.styleInput(in);
        try {
            new KxDialog(a)
                    .setTitle("Nomor punggung · " + repo.displayName(index))
                    .setView(in)
                    .setNegativeButton("Batal", null)
                    .setPositiveButton("Simpan", (d, w) -> {
                        try {
                            int n = Integer.parseInt(in.getText().toString().trim());
                            String swapped = repo.setUniformNumber(index, n);
                            toast(swapped == null ? "Nomor diganti" : "Nomor ditukar dengan " + swapped);
                            shell.refresh();
                        } catch (Exception e) { toast(GameLabels.msg(e)); }
                    }).show();
        } catch (Exception e) { toast(GameLabels.msg(e)); }
    }

    private static final java.util.Set<String> PLAYER_SORT_ASC = new java.util.HashSet<>(Arrays.asList("Squad", "Usia", "Nama", "Nomor", "Habis", "Posisi"));

    /** Kartu pemain seperti index.html `.pl`: foto, nama, posisi/umur/negara, statistik, nomor + kaki, dan tombol Detail. */
    private View playerCard(final int i, JSONObject pl, String pos, int num) throws JSONException {
        LinearLayout card = ui.vbox();
        card.setBackground(ui.rect(ui.PANEL, 12, ui.LINE));
        card.setPadding(ui.dp(12), ui.dp(11), ui.dp(12), ui.dp(11));
        card.setOnClickListener(v -> openEditor(i));

        LinearLayout top = ui.hbox();
        top.setGravity(Gravity.CENTER_VERTICAL);
        // index.html .pl .thumb: foto pemain portrait 66x90dp.
        View av = avatar(repo.cardAt(i), repo.displayName(i), pos, 66);
        top.addView(av, new LinearLayout.LayoutParams(ui.dp(66), ui.dp(90)));

        LinearLayout mid = ui.vbox();
        mid.setPadding(ui.dp(12), 0, ui.dp(8), 0);
        mid.addView(ui.single(repo.displayName(i), 15.5f, ui.TEXT, true));
        LinearLayout sub = ui.hbox();
        sub.setGravity(Gravity.CENTER_VERTICAL);
        sub.addView(crest(sd.myTeam(), 16), ui.margins(0, 0, 6, 0)); // index .clubmini
        sub.addView(ui.posChip(pos));
        int age = NativeCareerRepository.age(pl);
        sub.addView(ui.single("  " + age + " th", 12, age > GameData.AGE_MAX_OK ? KxUi.RED : ui.MUTED, false));
        String nat = GameData.nationName(pl.optInt("_nation_id", -1));
        TextView natTx = ui.single("  ·  " + (nat == null ? "-" : nat), 12, ui.MUTED, false);
        natTx.setEllipsize(android.text.TextUtils.TruncateAt.END);
        sub.addView(natTx, new LinearLayout.LayoutParams(0, -2, 1f));
        mid.addView(sub, ui.margins(0, 4, 0, 0));
        String ctype = cardTypeOf(repo.cardAt(i));
        boolean injured = repo.isInjured(repo.cardAt(i));
        if (ctype != null || injured) {
            LinearLayout l2 = ui.hbox();
            if (ctype != null) {
                int[] tc = cardTypeColors(ctype);
                l2.addView(ui.chip(ctype, tc[1], tc[0]), ui.margins(0, 0, 4, 0));
            }
            if (injured) l2.addView(ui.chip("cedera", KxUi.RED, KxUi.alpha(KxUi.RED, 0.14f)));
            mid.addView(l2, ui.margins(0, 4, 0, 0));
        }
        // gaya main (index .lps/.ps): serang (cyan) dan bertahan (merah muda); "–" bila kosong
        LinearLayout lps = ui.hbox();
        for (int k = 0; k < 2; k++) {
            JSONArray psa = pl.optJSONArray("play_style");
            int id = psa == null ? 0 : psa.optInt(k, 0);
            String nm = id > 0 ? (k == 0 ? GameData.PLAY_STYLE_ATTACK : GameData.PLAY_STYLE_DEFENCE).get(id) : null;
            TextView ps = ui.single((id > 0 ? "◼ " + (nm == null ? "ID " + id : nm) : "◼ –"), 11.5f, id > 0 ? ui.MUTED : ui.DIM, false);
            ps.setEllipsize(android.text.TextUtils.TruncateAt.END);
            ps.setBackground(ui.rect(ui.BG, 99, ui.LINE));
            ps.setPadding(ui.dp(8), ui.dp(1), ui.dp(8), ui.dp(1));
            lps.addView(ps, ui.margins(0, 0, 4, 0));
        }
        mid.addView(lps, ui.margins(0, 5, 0, 0));
        mid.addView(ui.text("Main " + pl.optInt("games") + "   Gol " + pl.optInt("goal") + "   Assist " + pl.optInt("assist"), 12, ui.MUTED, false), ui.margins(0, 5, 0, 0));
        top.addView(mid, new LinearLayout.LayoutParams(0, -2, 1f));

        LinearLayout side = ui.vbox();
        side.setGravity(Gravity.CENTER);
        side.setPadding(ui.dp(4), 0, 0, 0);
        int overall = pl.optInt("_overall", 0);
        if (overall > 0) {
            TextView rating = ui.num(String.valueOf(overall), 21, ui.ACCENT);
            rating.setGravity(Gravity.CENTER);
            rating.setBackground(ui.rect(KxUi.alpha(ui.ACCENT, 0.13f), 10,
                    KxUi.alpha(ui.ACCENT, 0.42f)));
            rating.setPadding(ui.dp(8), ui.dp(4), ui.dp(8), ui.dp(4));
            side.addView(rating, new LinearLayout.LayoutParams(ui.dp(54), -2));
        }
        if (num > 0) {
            TextView sn = ui.num(String.valueOf(num), 22, ui.TEXT);
            sn.setGravity(Gravity.CENTER);
            sn.setPadding(ui.dp(8), ui.dp(2), ui.dp(8), ui.dp(2));
            sn.setOnClickListener(v -> editShirt(i, num)); // index: tombol .shirt "Ganti nomor punggung"
            side.addView(sn);
        }
        side.addView(ui.text(NativeCareerRepository.param(pl, 43) == 1 ? "Kaki kiri" : "Kaki kanan", 10.5f, ui.MUTED, false));
        String grade = formGrade(repo.cardAt(i));
        if (grade != null) {
            TextView fm = ui.num(grade, 15, GameLabels.gradeColor(grade));
            fm.setGravity(Gravity.CENTER);
            fm.setBackground(ui.rect(ui.BG, 99, GameLabels.gradeColor(grade)));
            side.addView(fm, sized(ui.dp(30), ui.dp(30), 0, 0));
            ((LinearLayout.LayoutParams) fm.getLayoutParams()).topMargin = ui.dp(6);
        }
        top.addView(side, new LinearLayout.LayoutParams(ui.dp(72), -2));
        card.addView(top);

        // baris Detail (garis putus-putus index diganti garis tipis)
        View line = new View(a);
        line.setBackgroundColor(ui.LINE);
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-1, Math.max(1, ui.dp(1)));
        ll.topMargin = ui.dp(10);
        card.addView(line, ll);
        JSONObject ca = pl.optJSONObject("_iml_ca");
        JSONArray sk = pl.optJSONArray("_skills");
        LinearLayout det = ui.hbox();
        det.setGravity(Gravity.CENTER_VERTICAL);
        det.setBackground(ui.rect(ui.BG, 10, ui.LINE));
        det.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(8));
        det.addView(ui.text("Detail", 13, ui.TEXT, true));
        TextView stat = ui.text("   CA " + (ca == null ? "-" : String.valueOf(ca.optInt("ca"))) + " · PA " + (ca == null ? "-" : String.valueOf(ca.optInt("pa")))
                + " · Skill " + (sk == null ? 0 : sk.length()) + "/5", 12, ui.MUTED, false);
        det.addView(stat, new LinearLayout.LayoutParams(0, -2, 1f));
        det.addView(ui.text("›", 16, ui.MUTED, true));
        det.setOnClickListener(v -> openEditor(i));
        if (host.offlineCareerActive() && VipStatus.active(a)) {
            android.widget.Button remove = ui.button("Hapus", false);
            remove.setOnClickListener(v -> deleteCareerPlayer(i));
            det.addView(remove, ui.margins(8, 0, 0, 0));
        }
        card.addView(det, ui.margins(0, 8, 0, 0));
        return card;
    }

    // ------------------------------------------------------------------ Kontrak

    private View contractsTable() throws JSONException {
        LinearLayout p = newPage();
        addPageIntro(p, "KLUB / KONTRAK", "Kontrak pemain",
                "Pantau masa kontrak, gaji, nilai pemain, dan ruang payroll klub.",
                "Musim " + sd.season());
        int season = sd.season();
        int expiring = 0;
        int total = 0;
        Map<String, Double> values = worldValues();
        List<Object[]> rows = new ArrayList<>();
        for (int i = 0; i < repo.playerCount(); i++) {
            JSONObject pl = repo.playerView(i);
            JSONObject ct = pl.optJSONObject("_iml_contract");
            int wage = ct == null ? 0 : ct.optInt("wage");
            int until = ct == null ? 0 : ct.optInt("until");
            total += wage;
            if (ct != null && until <= season) expiring++;
            rows.add(new Object[]{i, pl, wage, until});
        }
        JSONObject wc = myWorldClub();
        LinearLayout box = ui.section("KONTRAK", "Habis musim ini " + expiring + " · gaji " + KxUi.moneyK(total) + "/mgg"
                + (wc == null ? "" : " / batas " + KxUi.moneyK(wc.optDouble("wage_cap"))));
        box.addView(chipRow(new String[]{"Habis", "Rating", "Usia", "Posisi", "Gaji"}, contractSort, it -> { contractSort = it; shell.refresh(); }), ui.margins(0, 0, 0, 10));
        Collections.sort(rows, (x, y) -> {
            JSONObject px = (JSONObject) x[1], py = (JSONObject) y[1];
            switch (contractSort) {
                case "Rating": return py.optInt("_overall") - px.optInt("_overall");
                case "Usia": return NativeCareerRepository.age(py) - NativeCareerRepository.age(px);
                case "Posisi": return NativeCareerRepository.param(px, 0) - NativeCareerRepository.param(py, 0);
                case "Gaji": return (Integer) y[2] - (Integer) x[2];
                default: return (Integer) x[3] - (Integer) y[3];
            }
        });
        Table t = new Table()
                .fixed("Pos", 50, Gravity.CENTER)
                .col("Pemain", 2.2f, Gravity.START)
                .fixed("Usia", 44, Gravity.CENTER)
                .fixed("Rating", 58, Gravity.CENTER).landOnly()
                .fixed("Gaji", 72, Gravity.END)
                .fixed("Nilai", 76, Gravity.END).landOnly()
                .col("Peran", 1.2f, Gravity.CENTER).landOnly()
                .fixed("Habis", 70, Gravity.CENTER)
                .fixed("", 96, Gravity.END).landOnly();
        t.header();
        for (Object[] r : rows) {
            int i = (Integer) r[0];
            JSONObject pl = (JSONObject) r[1];
            int wage = (Integer) r[2], until = (Integer) r[3];
            String pos = GameData.positionName(NativeCareerRepository.param(pl, 0));
            Double val = values.get(repo.cardAt(i));
            JSONObject role = pl.optJSONObject("_iml_role");
            String roleTxt = role == null ? "-" : GameLabels.roleLabel(role.optString("role"));
            boolean exp = until <= season;
            android.widget.Button adj = ui.button("Sesuaikan", false);
            adj.setTextSize(12);
            adj.setOnClickListener(v -> editContract(i));
            LinearLayout row = t.row(exp, exp ? KxUi.YELLOW : 0,
                    ui.posChip(pos), cell(repo.displayName(i), ui.TEXT, true),
                    cellNum(String.valueOf(NativeCareerRepository.age(pl)), ui.TEXT),
                    ui.rating(pl.optInt("_overall"), 15),
                    cellNum(KxUi.moneyK(wage), KxUi.GOLD),
                    cellNum(val == null ? "-" : KxUi.moneyM(val), ui.TEXT),
                    cell(roleTxt, ui.MUTED, false),
                    cellNum(until > 0 ? sd.seasonEndYear(until) + ".06" : "-", exp ? KxUi.YELLOW : ui.TEXT),
                    adj);
            row.setOnClickListener(v -> editContract(i));
        }
        box.addView(t.box);
        p.addView(box);
        return wrap(p);
    }

    private Map<String, Double> worldValues() {
        Map<String, Double> out = new HashMap<>();
        try {
            for (int i = 0; i < repo.playerCount(); i++) {
                JSONObject rec = repo.worldRecord(repo.cardAt(i));
                if (rec != null && rec.has("value")) out.put(repo.cardAt(i), rec.optDouble("value"));
            }
        } catch (JSONException ignored) { }
        return out;
    }

    private void editContract(int index) {
        // Kontrak adalah pengelolaan skuad normal: tersedia untuk Free, tetapi hanya pada save Offline.
        if (!host.offlineCareerActive() || host.save() == null || repo == null || sd == null) {
            toast("Pengelolaan kontrak hanya tersedia pada karier Offline.");
            return;
        }
        try {
            JSONObject pl = repo.player(index);
            JSONObject ct = pl.optJSONObject("_iml_contract");
            LinearLayout f = ui.vbox();
            f.setPadding(ui.dp(20), ui.dp(8), ui.dp(20), 0);
            EditText wage = numberField(f, "Gaji (ribu € per minggu)", ct == null ? "0" : ct.optString("wage", "0"));
            EditText until = numberField(f, "Berakhir di akhir musim ke- (sekarang musim " + sd.season() + ")", ct == null ? String.valueOf(sd.season() + 3) : ct.optString("until", "0"));
            TextView hint = ui.text("", 12, 0xFF666666, false);
            f.addView(hint, ui.margins(0, 6, 0, 0));
            new KxDialog(a)
                    .setTitle("Kontrak · " + repo.displayName(index))
                    .setView(f)
                    .setNegativeButton("Batal", null)
                    .setPositiveButton("Simpan", (d, w) -> {
                        if (!host.offlineCareerActive() || host.save() == null) {
                            toast("Pengelolaan kontrak hanya tersedia pada karier Offline.");
                            return;
                        }
                        try {
                            int wv = Integer.parseInt(wage.getText().toString().trim());
                            int uv = Integer.parseInt(until.getText().toString().trim());
                            int years = uv - sd.season();
                            if (years < 1 || years > 5)
                                throw new IllegalArgumentException("Durasi kontrak harus 1–5 musim dari sekarang");
                            String cardId = repo.cardAt(index);
                            JSONObject result = new NativeContractRepository(host.save())
                                    .commitRenewal(cardId, wv, years);
                            if (!result.optBoolean("committed"))
                                throw new IllegalStateException("Perpanjangan kontrak belum tersimpan");
                            toast("Kontrak diperbarui: habis " + sd.seasonEndYear(uv)
                                    + ".06 · payroll " + KxUi.moneyK(result.optDouble("payroll_after")));
                            shell.refresh();
                        } catch (Exception e) { toast("Gagal: " + GameLabels.msg(e)); }
                    }).show();
        } catch (Exception e) { toast(GameLabels.msg(e)); }
    }

    private EditText numberField(LinearLayout parent, String label, String value) {
        TextView l = ui.text(label, 12, ui.MUTED, true);
        parent.addView(l, ui.margins(0, 8, 0, 2));
        EditText e = new EditText(a);
        ui.styleInput(e);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setText(value);
        parent.addView(e, ui.match());
        return e;
    }

    // ------------------------------------------------------------------ Penghargaan

    private View honors() throws JSONException {
        LinearLayout p = newPage();
        JSONArray h = repo.honors();
        addPageIntro(p, "SEJARAH / TROFI", "Riwayat klub",
                "Lihat perjalanan setiap musim, posisi liga, statistik akhir, dan koleksi trofi.",
                h.length() + " musim tercatat");
        List<NativeCareerRepository.ArchiveTarget> archive = repo.archiveReport();
        int archiveCount = 0;
        for (NativeCareerRepository.ArchiveTarget target : archive) archiveCount += target.count;
        LinearLayout archiveBox = ui.section("PENGELOLAAN ARSIP",
                archiveCount + " item riwayat terdeteksi");
        archiveBox.addView(ui.text(archiveCount > 0
                ? "Arsip lama dapat dirapikan dari pengelola riwayat. Trofi dan hasil musim yang tercatat tetap dipertahankan."
                : "Tidak ada item arsip lama yang cocok untuk dibersihkan.",
                12, ui.MUTED, false));
        android.widget.Button manageArchive = ui.button("Kelola trofi & arsip", false);
        manageArchive.setOnClickListener(v -> host.career().showHistory());
        archiveBox.addView(manageArchive, ui.margins(0, 8, 0, 0));
        p.addView(archiveBox, ui.margins(0, 0, 0, 12));
        int[] counts = new int[NativeCareerRepository.TROPHY_TYPES.length];
        for (int i = 0; i < h.length(); i++) {
            JSONObject x = h.optJSONObject(i);
            if (x == null) continue;
            for (int k = 0; k < counts.length; k++) if (repo.hasTrophy(x, NativeCareerRepository.TROPHY_TYPES[k][0])) counts[k]++;
        }
        LinearLayout room = ui.section("RUANG TROFI", h.length() + " musim karier");
        android.graphics.drawable.GradientDrawable shelf = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF2A1A12, 0xFF120C09});
        shelf.setCornerRadius(ui.dp(4));
        LinearLayout grid = ui.hbox();
        grid.setBackground(shelf);
        grid.setPadding(ui.dp(8), ui.dp(16), ui.dp(8), ui.dp(12));
        int[] colors = {0xFFF2C14E, 0xFF3ECF8E, 0xFFB8C4DC, 0xFF6EA8FF, 0xFFFF9F43};
        for (int k = 0; k < counts.length; k++) {
            LinearLayout cell = ui.vbox();
            cell.setGravity(Gravity.CENTER);
            KxIconView cup = new KxIconView(a, "trophy", counts[k] > 0 ? colors[k] : 0xFF4A4036);
            cell.addView(cup, new LinearLayout.LayoutParams(ui.dp(land ? 54 : 40), ui.dp(land ? 54 : 40)));
            TextView n = ui.num("×" + counts[k], land ? 22 : 18, counts[k] > 0 ? ui.TEXT : ui.DIM);
            n.setPadding(0, ui.dp(6), 0, ui.dp(2));
            cell.addView(n);
            TextView l = ui.text(NativeCareerRepository.TROPHY_TYPES[k][1], 10.5f, ui.MUTED, true);
            l.setGravity(Gravity.CENTER);
            cell.addView(l);
            grid.addView(cell, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        room.addView(grid);
        View ledge = new View(a);
        ledge.setBackgroundColor(0xFF5A3A22);
        room.addView(ledge, new LinearLayout.LayoutParams(-1, ui.dp(5)));
        LinearLayout trend = ui.section("TREN POSISI LIGA", "Karier");
        List<int[]> pts = new ArrayList<>();
        for (int i = 0; i < h.length(); i++) {
            JSONObject x = h.optJSONObject(i);
            if (x != null) pts.add(new int[]{x.optInt("season"), x.optInt("rank"), x.optInt("teams", 20), repo.hasTrophy(x, "league") ? 1 : 0});
        }
        TrendView tv = new TrendView(a, pts, ui.ACCENT, ui.LINE, ui.MUTED);
        trend.addView(tv, new LinearLayout.LayoutParams(-1, ui.dp(150)));

        LinearLayout list = ui.section("MUSIM-MUSIM LALU", null);
        for (int i = h.length() - 1; i >= 0; i--) {
            JSONObject x = h.optJSONObject(i);
            if (x == null) continue;
            LinearLayout r = ui.hbox();
            r.setPadding(0, ui.dp(8), 0, ui.dp(8));
            TextView s = ui.num("S" + x.optInt("season"), 15, ui.MUTED);
            s.setMinWidth(ui.dp(38));
            r.addView(s);
            r.addView(crest(x.optLong("team"), 26));
            LinearLayout mid = ui.vbox();
            mid.setPadding(ui.dp(10), 0, 0, 0);
            mid.addView(ui.text("Peringkat " + x.optInt("rank") + " · " + x.optInt("points") + " poin · " + x.optInt("won") + "-" + x.optInt("drawn") + "-" + x.optInt("lost"), 13, ui.TEXT, true));
            JSONObject sc = x.optJSONObject("my_scorer");
            mid.addView(ui.text("Gol " + x.optInt("gf") + ":" + x.optInt("ga") + (sc == null ? "" : " · Top skor " + sc.optString("name") + " (" + sc.optInt("n") + ")"), 11.5f, ui.MUTED, false));
            r.addView(mid, new LinearLayout.LayoutParams(0, -2, 1f));
            LinearLayout cups = ui.hbox();
            for (int k = 0; k < NativeCareerRepository.TROPHY_TYPES.length; k++) {
                boolean on = repo.hasTrophy(x, NativeCareerRepository.TROPHY_TYPES[k][0]);
                KxIconView c = new KxIconView(a, "trophy", on ? colors[k] : 0xFF2E3036);
                cups.addView(c, new LinearLayout.LayoutParams(ui.dp(18), ui.dp(18)));
            }
            r.addView(cups);
            list.addView(r);
            list.addView(ui.divider());
        }
        LinearLayout left = ui.vbox();
        left.addView(room);
        left.addView(list, ui.margins(0, 10, 0, 0));
        p.addView(ui.columns(land, new float[]{1.3f, 1f}, left, trend));
        return wrap(p);
    }

    /** Grafik garis peringkat per musim (1 = atas). */
    static final class TrendView extends View {
        private final List<int[]> pts;
        private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int accent, grid, muted;
        private final float dens;

        TrendView(Context c, List<int[]> pts, int accent, int grid, int muted) {
            super(c);
            this.pts = pts; this.accent = accent; this.grid = grid; this.muted = muted;
            dens = c.getResources().getDisplayMetrics().density;
            pen.setStyle(Paint.Style.STROKE);
            pen.setStrokeWidth(2f * dens);
            txt.setTextSize(10f * dens);
            txt.setTypeface(Typeface.DEFAULT_BOLD);
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), pad = 18f * dens, top = 10f * dens, bottom = h - 18f * dens;
            pen.setColor(grid);
            pen.setStrokeWidth(1f * dens);
            for (int i = 0; i < 4; i++) { float y = top + (bottom - top) * i / 3f; c.drawLine(pad, y, w - pad / 2f, y, pen); }
            if (pts.isEmpty()) return;
            int maxTeams = 20;
            for (int[] p : pts) maxTeams = Math.max(maxTeams, p[2]);
            Path path = new Path();
            float step = pts.size() > 1 ? (w - pad * 1.5f) / (pts.size() - 1) : 0;
            for (int i = 0; i < pts.size(); i++) {
                float x = pad + step * i;
                float y = top + (bottom - top) * (Math.max(1, pts.get(i)[1]) - 1) / (float) Math.max(1, maxTeams - 1);
                if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            pen.setColor(accent);
            pen.setStrokeWidth(2f * dens);
            c.drawPath(path, pen);
            txt.setColor(muted);
            txt.setTextAlign(Paint.Align.CENTER);
            for (int i = 0; i < pts.size(); i++) {
                float x = pad + step * i;
                float y = top + (bottom - top) * (Math.max(1, pts.get(i)[1]) - 1) / (float) Math.max(1, maxTeams - 1);
                dot.setColor(pts.get(i)[3] == 1 ? 0xFFF2C14E : accent);
                c.drawCircle(x, y, 4.2f * dens, dot);
                c.drawText("S" + pts.get(i)[0], x, h - 4f * dens, txt);
            }
        }
    }

    // =================================================================== MUSIM

    private int zoneColor(long comp, int pos, int teams) {
        boolean top = comp == 113 || comp == 119 || comp == 116 || comp == 122 || comp == 900307;
        if (top) {
            if (pos <= 4) return KxUi.BLUE;
            if (pos <= 6) return 0xFFFF9F43;
            if (pos > teams - 3) return KxUi.RED;
        } else {
            if (pos <= 2) return KxUi.GREEN;
            if (pos > teams - 3) return KxUi.RED;
        }
        return 0;
    }

    private View standingsTable(JSONObject state, long comp, boolean compact) {
        List<SeasonData.Row> rows = sd.standings(state, comp);
        long me = sd.myTeam();
        Table t = new Table()
                .fixed("#", 34, Gravity.CENTER)
                .col("Tim", 2.6f, Gravity.START)
                .fixed("Main", 44, Gravity.CENTER)
                .fixed("M", 34, Gravity.CENTER).landOnly()
                .fixed("S", 34, Gravity.CENTER).landOnly()
                .fixed("K", 34, Gravity.CENTER).landOnly()
                .fixed("GM:GK", 64, Gravity.CENTER).landOnly()
                .fixed("SG", 44, Gravity.CENTER)
                .fixed("Poin", 48, Gravity.CENTER)
                .fixed("Performa", compact ? 0 : 118, Gravity.START).landOnly();
        if (compact) t.cols.remove(t.cols.size() - 1);
        t.header();
        for (int i = 0; i < rows.size(); i++) {
            SeasonData.Row r = rows.get(i);
            boolean mine = r.id == me;
            View form = compact ? null : formBoxes(r.form, 18);
            t.row(mine, zoneColor(comp, i + 1, rows.size()),
                    cellNum(String.valueOf(i + 1), mine ? ui.TEXT : ui.MUTED), clubCell(r.id, mine),
                    cellNum(String.valueOf(r.p), ui.TEXT), cellNum(String.valueOf(r.w), ui.TEXT),
                    cellNum(String.valueOf(r.d), ui.TEXT), cellNum(String.valueOf(r.l), ui.TEXT),
                    cellNum(r.gf + ":" + r.ga, ui.TEXT), cellNum(KxUi.signed(r.gd()), ui.TEXT),
                    cellNum(String.valueOf(r.pts), ui.TEXT), form);
        }
        return t.box;
    }

    private View standings() {
        LinearLayout p = newPage();
        addPageIntro(p, "MUSIM / KLASEMEN", "Klasemen liga",
                "Posisi seluruh klub, poin, selisih gol, dan performa musim berjalan.",
                sd.myLeagueName() + " · Musim " + sd.season());
        JSONObject st = sd.myState();
        if (st == null) return noData(p, "Data liga musim ini belum ada di save.");
        LinearLayout box = ui.section("KLASEMEN " + sd.myLeagueName().toUpperCase(Locale.ROOT), "Musim " + sd.season());
        box.addView(standingsTable(st, sd.competition(), false));
        box.addView(legend(sd.competition()), ui.margins(0, 10, 0, 0));
        LinearLayout mine = ui.section("JADWALKU", "Pekan " + sd.currentRound(st) + " / " + sd.totalRounds(st));
        long me = sd.myTeam();
        List<SeasonData.Match> all = sd.teamMatches(st, me);
        int cur = sd.currentRound(st);
        for (SeasonData.Match m : all) {
            if (m.round < cur - 4 || m.round > cur + 4) continue;
            View r = resultRow(m, me);
            if (m.round == cur) r.setBackground(ui.rect(KxUi.alpha(ui.ACCENT, 0.2f), 2, 0));
            mine.addView(r);
        }
        p.addView(ui.columns(land, new float[]{2.2f, 1f}, box, mine));
        return wrap(p);
    }

    private View legend(long comp) {
        LinearLayout l = ui.hbox();
        boolean top = comp == 113 || comp == 119 || comp == 116 || comp == 122 || comp == 900307;
        String[][] items = top ? new String[][]{{"Liga Champions", "b"}, {"Liga Europa", "o"}, {"Degradasi", "r"}}
                : new String[][]{{"Promosi", "g"}, {"Degradasi", "r"}};
        for (String[] it : items) {
            View sw = new View(a);
            int c = it[1].equals("b") ? KxUi.BLUE : it[1].equals("o") ? 0xFFFF9F43 : it[1].equals("g") ? KxUi.GREEN : KxUi.RED;
            sw.setBackgroundColor(c);
            l.addView(sw, new LinearLayout.LayoutParams(ui.dp(10), ui.dp(10)));
            TextView t = ui.text(it[0], 11, ui.MUTED, false);
            t.setPadding(ui.dp(6), 0, ui.dp(14), 0);
            l.addView(t);
        }
        return l;
    }

    private View noData(LinearLayout p, String m) {
        LinearLayout box = ui.section("BELUM ADA DATA", null);
        box.addView(ui.text(m, 13, ui.MUTED, false));
        p.addView(box);
        return wrap(p);
    }

    private String formatOnlineSchedule(String iso) {
        if (iso == null || iso.trim().isEmpty()) return "Waktu belum ditentukan";
        try {
            return DateTimeFormatter.ofPattern("dd MMM · HH:mm", Locale.getDefault())
                .withZone(ZoneId.systemDefault()).format(Instant.parse(iso));
        } catch (Exception ignored) { return iso; }
    }

    private View fixtures() {
        LinearLayout p = newPage();
        addPageIntro(p, "MUSIM / JADWAL", "Jadwal pertandingan",
                "Telusuri hasil dan pertandingan mendatang berdasarkan pekan liga.",
                sd.myLeagueName() + " · Musim " + sd.season());
        JSONObject st = sd.myState();
        if (st == null) return noData(p, "Jadwal musim ini belum ada di save.");
        int total = sd.totalRounds(st);
        long me = sd.myTeam();
        if (fixtureRound < 1 || fixtureRound > total) {
            int cur = sd.currentRound(st);
            fixtureRound = Math.max(1, Math.min(total, cur > 1 ? cur - 1 : 1));
        }
        Map<Integer, Character> myRes = new HashMap<>();
        for (SeasonData.Match m : sd.teamMatches(st, me)) if (m.played()) myRes.put(m.round, m.resultFor(me));
        p.addView(seasonStrip(st, me), ui.margins(0, 0, 0, 12));
        if (repo.readOnlyReason() == null && MatchDay.nextRound(repo) > 0) p.addView(skipButton(), ui.margins(0, 0, 0, 12));

        LinearLayout weeks = ui.panel();
        weeks.setPadding(0, ui.dp(4), 0, ui.dp(4));
        if (land) {
            for (int r = total; r >= 1; r--) {
                final int rr = r;
                LinearLayout row = ui.hbox();
                row.setPadding(ui.dp(14), ui.dp(10), ui.dp(12), ui.dp(10));
                boolean on = r == fixtureRound;
                if (on) row.setBackgroundColor(KxUi.alpha(ui.ACCENT, 0.22f));
                row.addView(ui.text("Pekan " + r, 14, on ? ui.TEXT : ui.MUTED, true), new LinearLayout.LayoutParams(0, -2, 1f));
                Character c = myRes.get(r);
                if (c != null) row.addView(ui.formBox(c, 20));
                row.setOnClickListener(v -> { fixtureRound = rr; shell.refresh(); });
                weeks.addView(row);
            }
        }
        LinearLayout box = ui.vbox();
        box.setBackground(ui.rect(ui.PANEL, 14, ui.LINE));
        box.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12));
        LinearLayout head = ui.hbox();
        android.widget.Button prev = ui.button("‹", false);
        prev.setOnClickListener(v -> { if (fixtureRound > 1) { fixtureRound--; shell.refresh(); } });
        android.widget.Button nextB = ui.button("›", false);
        nextB.setOnClickListener(v -> { if (fixtureRound < total) { fixtureRound++; shell.refresh(); } });
        TextView title = ui.caps("Pekan " + fixtureRound + " · semua laga", 13, ui.TEXT);
        title.setGravity(Gravity.CENTER);
        head.addView(prev, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(40)));
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        head.addView(nextB, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(40)));
        box.addView(head, ui.margins(0, 0, 0, 10));
        for (SeasonData.Match m : sd.round(st, fixtureRound)) box.addView(matchLine(m, m.home == me || m.away == me));
        if (land) {
            LinearLayout row = ui.hbox();
            row.setGravity(Gravity.TOP);
            android.widget.ScrollView ws = new android.widget.ScrollView(a);
            ws.setVerticalScrollBarEnabled(false);
            ws.addView(weeks);
            row.addView(ws, new LinearLayout.LayoutParams(ui.dp(190), ui.dp(Math.max(260, a.getResources().getConfiguration().screenHeightDp - 110))));
            row.addView(box, ui.weight(1f, 12));
            p.addView(row);
        } else {
            p.addView(box);
        }
        addSavedMatchStatsArchive(p);
        return wrap(p);
    }


    /** Daftar snapshot pertandingan yang benar-benar tersimpan di musim aktif/arsip. */
    private void addSavedMatchStatsArchive(LinearLayout page) {
        LinearLayout section = ui.section("ARSIP STATISTIK PERTANDINGAN", "Hanya pertandingan dengan snapshot tersimpan");
        int count = 0;
        try {
            JSONObject active = sd.myState();
            count += addSavedMatchStatsForSeason(section, active,
                    sd.season(), sd.myTeam(), "Musim aktif");
            JSONObject keys = repo.metaKeysHolder();
            java.util.Iterator<String> it = keys.keys();
            java.util.List<String> archiveKeys = new java.util.ArrayList<>();
            while (it.hasNext()) {
                String key = it.next();
                if (key.startsWith("my_league_history_")) archiveKeys.add(key);
            }
            java.util.Collections.sort(archiveKeys, (x, y) -> {
                int sx = parseSeasonKey(x), sy = parseSeasonKey(y);
                return Integer.compare(sy, sx);
            });
            for (String key : archiveKeys) {
                JSONObject archived = repo.metaObject(key);
                if (archived == null) continue;
                count += addSavedMatchStatsForSeason(section, archived,
                        archived.optInt("season", parseSeasonKey(key)),
                        archived.optLong("team", sd.myTeam()), "Arsip");
            }
        } catch (Exception e) {
            section.addView(ui.text("Arsip statistik belum dapat dibaca: " + GameLabels.msg(e),
                    11, ui.MUTED, false));
        }
        if (count == 0) section.addView(ui.text(
                "Belum ada snapshot statistik pertandingan pada musim ini atau arsip yang tersedia.",
                12, ui.MUTED, false));
        page.addView(section, ui.margins(0, 14, 0, 0));
    }

    private int parseSeasonKey(String key) {
        try { return Integer.parseInt(key.substring("my_league_history_".length())); }
        catch (Exception ignored) { return 0; }
    }

    private int addSavedMatchStatsForSeason(LinearLayout section, JSONObject state,
                                             int season, long myTeam, String source) throws JSONException {
        if (state == null) return 0;
        JSONObject played = state.optJSONObject("played");
        if (played == null) return 0;
        java.util.List<Integer> rounds = new java.util.ArrayList<>();
        java.util.Iterator<String> it = played.keys();
        while (it.hasNext()) {
            try { rounds.add(Integer.parseInt(it.next())); } catch (NumberFormatException ignored) { }
        }
        java.util.Collections.sort(rounds, java.util.Collections.reverseOrder());
        int added = 0;
        for (int round : rounds) {
            JSONObject entry = played.optJSONObject(String.valueOf(round));
            JSONObject snapshot = entry == null ? null : entry.optJSONObject("match_stats_v1");
            if (snapshot == null) continue;
            try { snapshot = MatchStatsSnapshot.parse(snapshot); }
            catch (Exception invalid) { continue; }
            long homeId = snapshot.optLong("home_team_id", -1);
            long awayId = snapshot.optLong("away_team_id", -1);
            if (myTeam > 0 && homeId != myTeam && awayId != myTeam) continue;
            JSONObject score = snapshot.optJSONObject("score");
            if (score == null) continue;
            String homeName = sd.clubName(homeId), awayName = sd.clubName(awayId);
            String line = "S" + season + " · Pekan " + round + "   "
                    + homeName + " " + score.optInt("home") + "–" + score.optInt("away") + " " + awayName;
            android.widget.Button open = ui.button(line, false);
            open.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            final JSONObject saved = snapshot;
            final String sourceLabel = source + " · Musim " + season + " · Pekan " + round;
            open.setOnClickListener(v -> showStoredMatchStats(saved, sourceLabel, homeName, awayName));
            section.addView(open, ui.margins(0, 5, 0, 5));
            added++;
        }
        return added;
    }

    private void showStoredMatchStats(JSONObject snapshot, String source,
                                      String homeName, String awayName) {
        try {
            JSONObject s = MatchStatsSnapshot.parse(snapshot);
            JSONObject teams = s.getJSONObject("team_stats");
            JSONObject players = s.getJSONObject("player_stats");
            JSONObject provenance = s.getJSONObject("provenance");
            JSONObject score = s.getJSONObject("score");
            LinearLayout body = ui.vbox();
            body.setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(12));
            body.addView(ui.text(source + " · " + s.optString("mode"), 11, ui.MUTED, false));
            body.addView(ui.text(homeName + "  " + score.optInt("home") + " – "
                    + score.optInt("away") + "  " + awayName, 16, ui.TEXT, true),
                    ui.margins(0, 8, 0, 12));
            body.addView(ui.text("STATISTIK TIM", 11, ui.MUTED, true));
            addStoredStat(body, "Penguasaan bola", percentFromTicks(teams, "possession_home_ticks", "possession_away_ticks"), "%");
            addStoredPair(body, teams, "Tembakan", "shots_home", "shots_away");
            addStoredPair(body, teams, "Tepat sasaran", "on_target_home", "on_target_away");
            addStoredPair(body, teams, "Operan", "passes_home", "passes_away");
            addStoredPair(body, teams, "Operan sukses", "passes_completed_home", "passes_completed_away");
            addStoredPair(body, teams, "Tekel", "tackles_home", "tackles_away");
            addStoredPair(body, teams, "Penyelamatan", "saves_home", "saves_away");
            addStoredPair(body, teams, "Sepak pojok", "corners_home", "corners_away");
            addStoredPair(body, teams, "Gol", "goals_home", "goals_away");
            body.addView(ui.text("SUMBER DATA", 11, ui.MUTED, true), ui.margins(0, 14, 0, 4));
            body.addView(ui.text("Tim: " + provenance.optString("team_stats", "unavailable")
                    + " · Pemain: " + provenance.optString("player_stats", "unavailable")
                    + " · xG: " + provenance.optString("xg", "unavailable"), 11, ui.MUTED, false));
            body.addView(ui.text("STATISTIK PEMAIN", 11, ui.MUTED, true), ui.margins(0, 14, 0, 4));
            java.util.List<String> playerKeys = new java.util.ArrayList<>();
            java.util.Iterator<String> pit = players.keys();
            while (pit.hasNext()) playerKeys.add(pit.next());
            java.util.Collections.sort(playerKeys);
            if (playerKeys.isEmpty()) body.addView(ui.text("Data pemain tidak tersedia.", 12, ui.MUTED, false));
            for (String key : playerKeys) {
                JSONObject stats = players.optJSONObject(key);
                if (stats == null) continue;
                String playerName = resolveSnapshotPlayerName(key, stats);
                String detail = "Gol " + storedPlayerMetric(stats, "goals")
                        + " · Assist " + storedPlayerMetric(stats, "assists")
                        + " · Tembakan " + storedPlayerMetric(stats, "shots")
                        + " · Operan sukses " + storedPlayerMetric(stats, "passes_completed")
                        + " · Tekel " + storedPlayerMetric(stats, "tackles")
                        + " · Menit " + storedPlayerMetric(stats, "minutes_played");
                body.addView(ui.text(playerName + "  (" + key + ")", 12, ui.TEXT, true),
                        ui.margins(0, 6, 0, 1));
                body.addView(ui.text(detail, 11, ui.MUTED, false));
            }
            android.widget.ScrollView scroll = new android.widget.ScrollView(a);
            scroll.addView(body);
            new KxDialog(a).setTitle("STATISTIK PERTANDINGAN").setView(scroll)
                    .setPositiveButton("Tutup", null).show();
        } catch (Exception e) {
            toast("Snapshot statistik tidak valid: " + GameLabels.msg(e));
        }
    }

    private String storedPlayerMetric(JSONObject stats, String key) {
        if (stats == null || !stats.has(key) || stats.isNull(key)) return "—";
        return String.valueOf(stats.optInt(key));
    }

    private String resolveSnapshotPlayerName(String stableKey) {
        return resolveSnapshotPlayerName(stableKey, null);
    }

    private String resolveSnapshotPlayerName(String stableKey, JSONObject savedStats) {
        String historical = savedStats == null ? null : savedStats.optString("display_name", "");
        if (historical != null && !historical.trim().isEmpty()) return historical.trim();
        int split = stableKey.indexOf(':');
        if (split < 0) return stableKey;
        String raw = stableKey.substring(split + 1);
        if (raw.startsWith("c")) {
            String card = raw.substring(1);
            try {
                for (int i = 0; i < repo.playerCount(); i++)
                    if (card.equals(repo.cardAt(i))) return repo.displayName(i);
            } catch (Exception ignored) { }
        } else if (raw.startsWith("n")) {
            String name = sd.playerName(raw.substring(1));
            if (name != null && !name.isEmpty()) return name;
        }
        return raw;
    }

    private String percentFromTicks(JSONObject teams, String homeKey, String awayKey) {
        if (!teams.has(homeKey) || !teams.has(awayKey)
                || teams.isNull(homeKey) || teams.isNull(awayKey)) return "—";
        int home = teams.optInt(homeKey, -1), away = teams.optInt(awayKey, -1);
        if (home < 0 || away < 0 || home + away <= 0) return "—";
        return Math.round(home * 100f / (home + away)) + "–"
                + Math.round(away * 100f / (home + away));
    }

    private void addStoredPair(LinearLayout body, JSONObject teams, String label,
                               String homeKey, String awayKey) {
        String home = teams.has(homeKey) && !teams.isNull(homeKey)
                ? String.valueOf(teams.optInt(homeKey)) : "—";
        String away = teams.has(awayKey) && !teams.isNull(awayKey)
                ? String.valueOf(teams.optInt(awayKey)) : "—";
        addStoredStat(body, label, home + "–" + away, "");
    }

    private void addStoredStat(LinearLayout body, String label, String value, String unit) {
        LinearLayout row = ui.hbox();
        row.addView(ui.text(label, 12, ui.MUTED, false), ui.weight(1, 0));
        TextView v = ui.text(value + unit, 12, ui.TEXT, true);
        v.setGravity(Gravity.END);
        row.addView(v);
        body.addView(row, ui.margins(0, 4, 0, 2));
    }

    /** Perjalanan musim: semua lawan klubmu berurutan per pekan, warna = hasil. */
    private View seasonStrip(JSONObject st, long me) {
        LinearLayout box = ui.section("PERJALANAN MUSIM", "Ketuk pekan untuk melihat semua laga");
        LinearLayout row = ui.hbox();
        row.setGravity(Gravity.TOP);
        for (SeasonData.Match m : sd.teamMatches(st, me)) {
            final int r = m.round;
            boolean home = m.home == me;
            long opp = home ? m.away : m.home;
            LinearLayout cell = ui.vbox();
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setPadding(ui.dp(4), ui.dp(6), ui.dp(4), ui.dp(6));
            boolean sel = r == fixtureRound;
            if (sel) cell.setBackground(ui.rect(KxUi.alpha(ui.ACCENT, 0.22f), 12, ui.ACCENT));
            cell.addView(ui.num(String.valueOf(r), 11, sel ? ui.TEXT : ui.MUTED));
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ui.dp(26), ui.dp(26));
            cl.topMargin = ui.dp(4);
            cell.addView(crest(opp, 26), cl);
            View bar = new View(a);
            char res = m.played() ? m.resultFor(me) : ' ';
            int color = res == 'M' ? KxUi.GREEN : res == 'S' ? KxUi.YELLOW : res == 'K' ? KxUi.RED : ui.LINE;
            bar.setBackground(ui.rect(color, 2, 0));
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ui.dp(22), ui.dp(4));
            bl.topMargin = ui.dp(5);
            cell.addView(bar, bl);
            TextView ha = ui.text(home ? "K" : "T", 9.5f, ui.MUTED, true);
            ha.setPadding(0, ui.dp(4), 0, 0);
            cell.addView(ha);
            cell.setOnClickListener(v -> { fixtureRound = r; shell.refresh(); });
            row.addView(cell, new LinearLayout.LayoutParams(ui.dp(44), -2));
        }
        box.addView(ui.hscroll(row));
        return box;
    }

    /** Satu laga: tuan rumah (rata kanan) – skor – tamu. */
    private View matchLine(SeasonData.Match m, boolean mine) {
        LinearLayout r = ui.hbox();
        r.setPadding(ui.dp(6), ui.dp(10), ui.dp(6), ui.dp(10));
        if (mine) r.setBackground(ui.rect(KxUi.alpha(ui.ACCENT, 0.2f), 2, 0));
        TextView hn = ui.single(sd.clubName(m.home), 14, ui.TEXT, mine);
        hn.setGravity(Gravity.END);
        r.addView(hn, new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(crest(m.home, 26), sized(ui.dp(26), ui.dp(26), 8, 8));
        TextView sc = ui.num(m.played() ? m.hg + " - " + m.ag : "vs", 16, m.played() ? ui.TEXT : ui.MUTED);
        sc.setGravity(Gravity.CENTER);
        sc.setBackground(ui.rect(ui.PANEL2, 8, ui.LINE));
        r.addView(sc, new LinearLayout.LayoutParams(ui.dp(70), ui.dp(30)));
        r.addView(crest(m.away, 26), sized(ui.dp(26), ui.dp(26), 8, 8));
        TextView an = ui.single(sd.clubName(m.away), 14, ui.TEXT, mine);
        r.addView(an, new LinearLayout.LayoutParams(0, -2, 1f));
        return r;
    }

    private View statBoards() throws JSONException {
        LinearLayout p = newPage();
        addPageIntro(p, "MUSIM / STATISTIK", "Statistik liga",
                "Papan pencetak gol, assist, kontribusi, dan performa yang tersimpan.",
                sd.myLeagueName() + " · Musim " + sd.season());
        List<SeasonData.Scorer> goals = sd.scorers(false, 15);
        List<SeasonData.Scorer> assists = sd.scorers(true, 15);
        View g = board("TOP SKOR", goals, false, KxUi.GOLD);
        View as = board("ASSIST TERBANYAK", assists, true, 0xFF4A90E2);
        View cb = contributionBoard(goals);
        View rt = ratingBoard();
        p.addView(ui.columns(land, new float[]{1f, 1f, 1f, 1f}, g, as, cb, rt));
        p.addView(seasonClubMatchPerformance(), ui.margins(0, 12, 0, 0));
        p.addView(seasonClubHistoryComparison(), ui.margins(0, 12, 0, 0));
        p.addView(seasonMatchPlayerPerformance(), ui.margins(0, 12, 0, 0));
        return wrap(p);
    }

    /** Rekap klub dan perbandingan antar-laga; hanya statistik tim aktual. */
    private View seasonClubMatchPerformance() throws JSONException {
        JSONObject state = sd.myState();
        JSONObject played = state == null ? null : state.optJSONObject("played");
        LinearLayout box = ui.section("PERFORMA KLUB · PERBANDINGAN LAGA",
                "Musim " + sd.season() + " · data statistik tim aktual");
        if (played == null) {
            box.addView(ui.text("Belum ada snapshot statistik klub.", 12, ui.MUTED, false));
            return box;
        }
        final String[] metrics = {"shots", "on_target", "passes", "passes_completed", "tackles", "saves", "corners"};
        final String[] labels = {"Tembakan", "Tepat sasaran", "Operan", "Operan sukses", "Tekel", "Penyelamatan", "Sepak pojok"};
        double[] sums = new double[metrics.length];
        int[] counts = new int[metrics.length];
        long possessionFor = 0, possessionAgainst = 0;
        int possessionMatches = 0, wins = 0, draws = 0, losses = 0, goalsFor = 0, goalsAgainst = 0;
        List<Object[]> matchRows = new ArrayList<>();
        java.util.Iterator<String> it = played.keys();
        while (it.hasNext()) {
            String roundKey = it.next();
            JSONObject entry = played.optJSONObject(roundKey);
            JSONObject raw = entry == null ? null : entry.optJSONObject("match_stats_v1");
            if (raw == null) continue;
            JSONObject snap;
            try { snap = MatchStatsSnapshot.parse(raw); }
            catch (Exception invalid) { continue; }
            JSONObject provenance = snap.optJSONObject("provenance");
            if (provenance == null || !MatchStatsSnapshot.ACTUAL.equals(provenance.optString("team_stats"))) continue;
            long homeId = snap.optLong("home_team_id"), awayId = snap.optLong("away_team_id"), me = sd.myTeam();
            if (me != homeId && me != awayId) continue;
            JSONObject stats = snap.optJSONObject("team_stats");
            JSONObject score = snap.optJSONObject("score");
            if (stats == null || score == null) continue;
            boolean home = me == homeId;
            int gf = score.optInt(home ? "home" : "away", -1);
            int ga = score.optInt(home ? "away" : "home", -1);
            if (gf < 0 || ga < 0) continue;
            goalsFor += gf; goalsAgainst += ga;
            if (gf > ga) wins++; else if (gf == ga) draws++; else losses++;
            String suffix = home ? "_home" : "_away";
            String opponent = sd.clubName(home ? awayId : homeId);
            for (int m = 0; m < metrics.length; m++) {
                String field = metrics[m] + suffix;
                if (stats.has(field) && !stats.isNull(field)) {
                    sums[m] += stats.optDouble(field);
                    counts[m]++;
                }
            }
            String ownPoss = "possession_" + (home ? "home" : "away") + "_ticks";
            String oppPoss = "possession_" + (home ? "away" : "home") + "_ticks";
            if (stats.has(ownPoss) && stats.has(oppPoss) && !stats.isNull(ownPoss) && !stats.isNull(oppPoss)) {
                long own = stats.optLong(ownPoss, -1), opp = stats.optLong(oppPoss, -1);
                if (own >= 0 && opp >= 0 && own + opp > 0) {
                    possessionFor += own; possessionAgainst += opp; possessionMatches++;
                }
            }
            int round = 0;
            try { round = Integer.parseInt(roundKey); } catch (NumberFormatException ignored) { }
            matchRows.add(new Object[]{round, opponent, gf, ga, stats, home});
        }
        if (matchRows.isEmpty()) {
            box.addView(ui.text("Belum ada snapshot statistik tim aktual. Hasil simulasi dan riwayat tanpa snapshot tidak dicampur.", 12, ui.MUTED, false));
            return box;
        }
        Collections.sort(matchRows, (x, y) -> Integer.compare((Integer) x[0], (Integer) y[0]));
        box.addView(ui.text(matchRows.size() + " laga · " + wins + " menang · " + draws
                + " seri · " + losses + " kalah · Gol " + goalsFor + ":" + goalsAgainst,
                12, ui.TEXT, true), ui.margins(0, 0, 0, 8));
        if (possessionMatches > 0) {
            int pct = (int) Math.round(possessionFor * 100.0 / (possessionFor + possessionAgainst));
            box.addView(ui.text("Rata-rata penguasaan berbobot: " + pct + "% · tersedia " + possessionMatches
                    + "/" + matchRows.size() + " laga", 11, ui.MUTED, false));
        } else {
            box.addView(ui.text("Penguasaan bola: — (data tidak tersedia)", 11, ui.MUTED, false));
        }
        for (int m = 0; m < metrics.length; m++) {
            String value = counts[m] == 0 ? "—" : String.format(Locale.US, "%.1f", sums[m] / counts[m]);
            box.addView(ui.text(labels[m] + " · rata-rata " + value
                    + (counts[m] == 0 ? "" : " / laga · " + counts[m] + " laga"),
                    11, ui.MUTED, false), ui.margins(0, 3, 0, 0));
        }
        box.addView(ui.text("PERBANDINGAN PER PERTANDINGAN", 11, ui.MUTED, true),
                ui.margins(0, 12, 0, 5));
        for (Object[] item : matchRows) {
            int round = (Integer) item[0], gf = (Integer) item[2], ga = (Integer) item[3];
            String opponent = (String) item[1];
            JSONObject stats = (JSONObject) item[4];
            boolean home = (Boolean) item[5];
            String side = home ? "_home" : "_away";
            String result = gf > ga ? "M" : gf == ga ? "S" : "K";
            int color = gf > ga ? KxUi.GREEN : gf == ga ? KxUi.YELLOW : KxUi.RED;
            LinearLayout row = ui.vbox();
            row.setPadding(ui.dp(8), ui.dp(7), ui.dp(8), ui.dp(7));
            row.setBackground(ui.rect(ui.PANEL2, 9, ui.LINE));
            LinearLayout top = ui.hbox();
            top.addView(ui.text("P" + round + " · " + (home ? "Kandang" : "Tandang")
                    + " vs " + opponent, 12, ui.TEXT, true), ui.weight(1, 0));
            top.addView(ui.text(result + "  " + gf + "–" + ga, 12, color, true));
            row.addView(top);
            String possKey = "possession_" + (home ? "home" : "away") + "_ticks";
            String oppKey = "possession_" + (home ? "away" : "home") + "_ticks";
            String possession = "—";
            if (stats.has(possKey) && stats.has(oppKey) && !stats.isNull(possKey) && !stats.isNull(oppKey)) {
                long own = stats.optLong(possKey, -1), opp = stats.optLong(oppKey, -1);
                if (own >= 0 && opp >= 0 && own + opp > 0) possession = Math.round(own * 100f / (own + opp)) + "%";
            }
            String shotKey = "shots" + side, targetKey = "on_target" + side;
            String passKey = "passes_completed" + side, tackleKey = "tackles" + side;
            row.addView(ui.text("Penguasaan " + possession
                    + " · Tembakan " + statValue(stats, shotKey)
                    + " · Tepat sasaran " + statValue(stats, targetKey)
                    + " · Operan sukses " + statValue(stats, passKey)
                    + " · Tekel " + statValue(stats, tackleKey), 10.5f, ui.MUTED, false));
            box.addView(row, ui.margins(0, 3, 0, 3));
        }
        return box;
    }

    private String statValue(JSONObject stats, String key) {
        return stats.has(key) && !stats.isNull(key) ? String.valueOf(stats.optInt(key)) : "—";
    }

    /** Perbandingan lintas musim dari snapshot tim aktual yang tersimpan. */
    private View seasonClubHistoryComparison() throws JSONException {
        LinearLayout box = ui.section("RIWAYAT PERFORMA KLUB · ANTARMUSIM",
                "Hanya snapshot statistik tim aktual dari musim aktif dan arsip .Xsave");
        List<Object[]> seasons = new ArrayList<>();
        JSONObject active = sd.myState();
        ClubSeasonStats current = ClubSeasonStats.from(active, sd.season(), sd.myTeam());
        if (current != null) seasons.add(new Object[]{current, "Aktif", sd.clubName(current.teamId)});
        JSONObject keys = repo.metaKeysHolder();
        java.util.Iterator<String> it = keys.keys();
        while (it.hasNext()) {
            String key = it.next();
            if (!key.startsWith("my_league_history_")) continue;
            JSONObject archived = repo.metaObject(key);
            if (archived == null || !archived.optBoolean("archived", false)) continue;
            int season = archived.optInt("season", parseSeasonKey(key));
            long team = archived.optLong("team", -1);
            ClubSeasonStats summary = ClubSeasonStats.from(archived, season, team);
            if (summary != null) {
                JSONObject career = archived.optJSONObject("career_summary");
                String archivedName = career == null || career.optLong("team", -1) != team
                        || career.optInt("season", -1) != season ? "" : SeasonData.cleanClubName(
                        career.optString("team_name", ""));
                if (archivedName.isEmpty()) archivedName = sd.clubName(team);
                seasons.add(new Object[]{summary, "Arsip", archivedName});
            }
        }
        if (seasons.isEmpty()) {
            box.addView(ui.text("Belum ada statistik klub aktual yang tersimpan pada musim aktif atau arsip.", 12, ui.MUTED, false));
            return box;
        }
        Collections.sort(seasons, (a, b) -> Integer.compare(
                ((ClubSeasonStats) b[0]).season, ((ClubSeasonStats) a[0]).season));
        box.addView(ui.text("Musim dengan snapshot aktual: " + seasons.size()
                + ". Musim tanpa snapshot tidak ditampilkan.", 11, ui.MUTED, false),
                ui.margins(0, 0, 0, 7));
        for (Object[] item : seasons) {
            ClubSeasonStats s = (ClubSeasonStats) item[0];
            LinearLayout row = ui.vbox();
            row.setPadding(ui.dp(9), ui.dp(8), ui.dp(9), ui.dp(8));
            row.setBackground(ui.rect(ui.PANEL2, 9, ui.LINE));
            row.addView(ui.text("Musim " + s.season + " · " + item[1]
                    + " · " + String.valueOf(item[2]), 12, ui.TEXT, true));
            double pointsPerMatch = s.points() / (double) s.matches;
            double goalsForPerMatch = s.goalsFor / (double) s.matches;
            double goalsAgainstPerMatch = s.goalsAgainst / (double) s.matches;
            row.addView(ui.text(s.matches + " laga aktual · " + s.wins + " menang · "
                    + s.draws + " seri · " + s.losses + " kalah · "
                    + s.points() + " poin · " + String.format(Locale.US, "%.2f", pointsPerMatch) + " poin/laga"
                    + " · SG " + (s.goalDifference() > 0 ? "+" : "") + s.goalDifference()
                    + " · Gol " + s.goalsFor + ":" + s.goalsAgainst,
                    11, ui.MUTED, false), ui.margins(0, 3, 0, 0));
            row.addView(ui.text("Rata-rata per laga · Gol memasukkan "
                    + String.format(Locale.US, "%.2f", goalsForPerMatch)
                    + " · Kebobolan " + String.format(Locale.US, "%.2f", goalsAgainstPerMatch),
                    10.5f, ui.MUTED, false), ui.margins(0, 3, 0, 0));
            row.addView(ui.text("Form 5 laga terakhir · " + (s.recentForm.isEmpty() ? "—" : s.recentForm)
                    + "   (M menang · S seri · K kalah)", 10.5f, ui.MUTED, false),
                    ui.margins(0, 3, 0, 0));
            box.addView(row, ui.margins(0, 3, 0, 3));
        }
        return box;
    }

    /** Ringkasan statistik pemain dari snapshot laga aktual musim aktif saja. */
    private View seasonMatchPlayerPerformance() throws JSONException {
        JSONObject state = sd.myState();
        JSONObject played = state == null ? null : state.optJSONObject("played");
        LinearLayout box = ui.section("PERFORMA PEMAIN · STATISTIK LAGA",
                "Musim " + sd.season() + " · snapshot aktual tersimpan");
        if (played == null) {
            box.addView(ui.text("Belum ada statistik laga tersimpan untuk musim ini.", 12, ui.MUTED, false));
            return box;
        }
        Map<String, JSONObject> totals = new LinkedHashMap<>();
        Map<String, Long> teams = new HashMap<>();
        Map<String, Integer> appearances = new HashMap<>();
        int actualMatches = 0;
        java.util.Iterator<String> rounds = played.keys();
        while (rounds.hasNext()) {
            String round = rounds.next();
            JSONObject entry = played.optJSONObject(round);
            JSONObject raw = entry == null ? null : entry.optJSONObject("match_stats_v1");
            if (raw == null) continue;
            JSONObject snap;
            try { snap = MatchStatsSnapshot.parse(raw); }
            catch (Exception invalid) { continue; }
            JSONObject provenance = snap.optJSONObject("provenance");
            if (provenance == null || !MatchStatsSnapshot.ACTUAL.equals(provenance.optString("player_stats"))) continue;
            JSONObject players = snap.optJSONObject("player_stats");
            if (players == null || players.length() == 0) continue;
            actualMatches++;
            java.util.Iterator<String> playerKeys = players.keys();
            while (playerKeys.hasNext()) {
                String key = playerKeys.next();
                JSONObject one = players.optJSONObject(key);
                if (one == null || one.optInt("minutes_played", 0) <= 0) continue;
                JSONObject sum = totals.get(key);
                if (sum == null) { sum = new JSONObject(); totals.put(key, sum); }
                java.util.Iterator<String> fields = one.keys();
                while (fields.hasNext()) {
                    String field = fields.next();
                    Object value = one.opt(field);
                    if (value instanceof Number) {
                        sum.put(field, sum.optDouble(field, 0) + ((Number) value).doubleValue());
                    } else if ("display_name".equals(field) && value instanceof String
                            && !((String) value).trim().isEmpty() && !sum.has("display_name")) {
                        sum.put("display_name", ((String) value).trim());
                    }
                }
                appearances.put(key, appearances.containsKey(key) ? appearances.get(key) + 1 : 1);
                int split = key.indexOf(':');
                if (split > 0) {
                    try { teams.put(key, Long.parseLong(key.substring(0, split))); }
                    catch (NumberFormatException ignored) { }
                }
            }
        }
        if (actualMatches == 0 || totals.isEmpty()) {
            box.addView(ui.text("Belum ada statistik pemain aktual yang tersimpan. Simulasi dan data lama tanpa snapshot tidak dicampur.", 12, ui.MUTED, false));
            return box;
        }
        box.addView(ui.text(actualMatches + " pertandingan dengan statistik pemain aktual.", 11, ui.MUTED, false),
                ui.margins(0, 0, 0, 8));
        List<String> keys = new ArrayList<>(totals.keySet());
        Collections.sort(keys, (x, y) -> {
            JSONObject a = totals.get(x), b = totals.get(y);
            double av = a.optDouble("goals") + a.optDouble("assists");
            double bv = b.optDouble("goals") + b.optDouble("assists");
            if (av != bv) return Double.compare(bv, av);
            double as = a.optDouble("shots"), bs = b.optDouble("shots");
            return Double.compare(bs, as);
        });
        for (int i = 0; i < Math.min(30, keys.size()); i++) {
            String key = keys.get(i);
            JSONObject v = totals.get(key);
            String name = resolveSnapshotPlayerName(key, v);
            long team = teams.containsKey(key) ? teams.get(key) : -1;
            LinearLayout row = ui.vbox();
            row.setPadding(ui.dp(8), ui.dp(7), ui.dp(8), ui.dp(7));
            row.setBackground(ui.rect(i % 2 == 0 ? ui.PANEL2 : ui.PANEL, 9, 0));
            LinearLayout head = ui.hbox();
            head.addView(ui.text((i + 1) + ". " + name, 13, ui.TEXT, true), ui.weight(1, 0));
            head.addView(ui.text("G " + Math.round(v.optDouble("goals"))
                    + " · A " + Math.round(v.optDouble("assists")), 12, KxUi.GOLD, true));
            row.addView(head);
            row.addView(ui.text((team > 0 ? sd.clubName(team) + " · " : "")
                    + "Laga tercatat " + appearances.get(key)
                    + " · Menit " + Math.round(v.optDouble("minutes_played"))
                    + " · Tembakan " + Math.round(v.optDouble("shots"))
                    + " · Operan sukses " + Math.round(v.optDouble("passes_completed"))
                    + " · Tekel " + Math.round(v.optDouble("tackles"))
                    + " · Saves " + Math.round(v.optDouble("saves")), 10.5f, ui.MUTED, false));
            row.addView(ui.text("Lihat tren per pertandingan  ›", 10.5f, ui.ACCENT2, true),
                    ui.margins(0, 5, 0, 0));
            row.setOnClickListener(view -> showSeasonPlayerMatchLog(key));
            box.addView(row, ui.margins(0, 3, 0, 3));
        }
        return box;
    }

    /** Rincian kronologis per pemain; hanya snapshot aktual yang valid. */
    private void showSeasonPlayerMatchLog(String playerKey) {
        try {
            JSONObject state = sd.myState();
            JSONObject played = state == null ? null : state.optJSONObject("played");
            if (played == null) { toast("Belum ada riwayat pertandingan."); return; }
            final class PlayerMatchEntry {
                JSONObject snapshot;
                JSONObject stats;
                int round;
                long timestamp;
            }
            List<PlayerMatchEntry> entries = new ArrayList<>();
            java.util.Iterator<String> it = played.keys();
            while (it.hasNext()) {
                String roundKey = it.next();
                JSONObject entry = played.optJSONObject(roundKey);
                JSONObject raw = entry == null ? null : entry.optJSONObject("match_stats_v1");
                if (raw == null) continue;
                JSONObject snap;
                try { snap = MatchStatsSnapshot.parse(raw); }
                catch (Exception invalid) { continue; }
                JSONObject provenance = snap.optJSONObject("provenance");
                if (provenance == null || !MatchStatsSnapshot.ACTUAL.equals(provenance.optString("player_stats"))) continue;
                JSONObject players = snap.optJSONObject("player_stats");
                JSONObject stats = players == null ? null : players.optJSONObject(playerKey);
                if (stats == null || stats.optInt("minutes_played", 0) <= 0) continue;
                PlayerMatchEntry item = new PlayerMatchEntry();
                item.snapshot = snap;
                item.stats = stats;
                item.round = Integer.parseInt(roundKey);
                item.timestamp = snap.optLong("captured_at_epoch_ms");
                entries.add(item);
            }
            Collections.sort(entries, (x, y) -> {
                int cmp = Long.compare(x.timestamp, y.timestamp);
                return cmp != 0 ? cmp : Integer.compare(x.round, y.round);
            });
            LinearLayout body = ui.vbox();
            body.setPadding(ui.dp(14), ui.dp(8), ui.dp(14), ui.dp(12));
            JSONObject latestPlayerStats = entries.isEmpty() ? null : entries.get(entries.size() - 1).stats;
            body.addView(ui.text(resolveSnapshotPlayerName(playerKey, latestPlayerStats) + " · " + entries.size()
                    + " catatan pertandingan", 13, ui.TEXT, true));
            int cumulativeGoals = 0, cumulativeAssists = 0;
            if (entries.isEmpty()) body.addView(ui.text("Belum ada snapshot aktual untuk pemain ini.", 12, ui.MUTED, false));
            for (PlayerMatchEntry item : entries) {
                JSONObject snap = item.snapshot, stats = item.stats;
                long teamId;
                try { teamId = Long.parseLong(playerKey.substring(0, playerKey.indexOf(':'))); }
                catch (Exception badKey) { teamId = -1; }
                long home = snap.optLong("home_team_id"), away = snap.optLong("away_team_id");
                boolean isHome = teamId == home;
                long opponent = isHome ? away : home;
                JSONObject score = snap.optJSONObject("score");
                String scoreText = score == null ? "—" : score.optInt("home") + "–" + score.optInt("away");
                String date = new java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault())
                        .format(new java.util.Date(item.timestamp));
                cumulativeGoals += stats.optInt("goals");
                cumulativeAssists += stats.optInt("assists");
                LinearLayout card = ui.vbox();
                card.setPadding(ui.dp(9), ui.dp(8), ui.dp(9), ui.dp(8));
                card.setBackground(ui.rect(ui.PANEL2, 9, ui.LINE));
                card.addView(ui.text("Pekan " + item.round + " · " + date + " · " + snap.optString("mode"),
                        10.5f, ui.MUTED, false));
                card.addView(ui.text((isHome ? "Kandang" : "Tandang") + " vs " + sd.clubName(opponent)
                        + "   " + scoreText, 12, ui.TEXT, true), ui.margins(0, 3, 0, 3));
                card.addView(ui.text("G " + stats.optInt("goals") + " · A " + stats.optInt("assists")
                        + " · Tembakan " + stats.optInt("shots")
                        + " · Operan sukses " + stats.optInt("passes_completed")
                        + " · Tekel " + stats.optInt("tackles")
                        + " · Menit " + stats.optInt("minutes_played")
                        + " · Kumulatif G/A " + cumulativeGoals + "/" + cumulativeAssists,
                        10.5f, ui.MUTED, false));
                body.addView(card, ui.margins(0, 4, 0, 4));
            }
            android.widget.ScrollView scroll = new android.widget.ScrollView(a);
            scroll.addView(body);
            new KxDialog(a).setTitle("TREN PERFORMA PEMAIN").setView(scroll)
                    .setPositiveButton("Tutup", null).show();
        } catch (Exception e) {
            toast("Riwayat performa belum dapat dibaca: " + GameLabels.msg(e));
        }
    }

    /** Kontribusi gol dihitung dari data gol + assist yang sudah tersimpan; tanpa field save baru. */
    private View contributionBoard(List<SeasonData.Scorer> source) {
        List<SeasonData.Scorer> list = new ArrayList<>(source);
        Collections.sort(list, (x, y) -> {
            int d = (y.goals + y.assists) - (x.goals + x.assists);
            if (d != 0) return d;
            d = y.goals - x.goals;
            return d != 0 ? d : x.name.compareToIgnoreCase(y.name);
        });
        if (list.size() > 15) list = new ArrayList<>(list.subList(0, 15));
        int top = list.isEmpty() ? 0 : list.get(0).goals + list.get(0).assists;
        LinearLayout box = ui.section("KONTRIBUSI GOL", list.isEmpty() ? "" : "Gol + assist · " + top);
        if (list.isEmpty()) box.addView(ui.text("Belum ada data musim ini.", 12, ui.MUTED, false));
        for (int i = 0; i < list.size(); i++) {
            SeasonData.Scorer player = list.get(i);
            int total = player.goals + player.assists;
            box.addView(boardRow(i + 1, player.team, player.name, total, top,
                    KxUi.GREEN, player.mine, total + "  (" + player.goals + "G · " + player.assists + "A)"));
        }
        return box;
    }

    private View board(String title, List<SeasonData.Scorer> list, boolean assists, int color) {
        int top = list.isEmpty() ? 0 : (assists ? list.get(0).assists : list.get(0).goals);
        LinearLayout box = ui.section(title, list.isEmpty() ? "" : "Peringkat 1 · " + top);
        if (list.isEmpty()) box.addView(ui.text("Belum ada data musim ini.", 12, ui.MUTED, false));
        for (int i = 0; i < list.size(); i++) {
            SeasonData.Scorer s = list.get(i);
            int v = assists ? s.assists : s.goals;
            box.addView(boardRow(i + 1, s.team, s.name, v, top, color, s.mine, String.valueOf(v)));
        }
        return box;
    }

    private View boardRow(int rank, long team, String name, double value, double max, int color, boolean mine, String label) {
        FrameLayout f = new FrameLayout(a);
        LinearLayout r = ui.hbox();
        r.setPadding(ui.dp(6), ui.dp(6), ui.dp(4), ui.dp(6));
        if (mine) r.setBackgroundColor(KxUi.alpha(ui.ACCENT, 0.14f));
        TextView rk = ui.num(String.valueOf(rank), 14, rank <= 3 ? KxUi.GOLD : ui.MUTED);
        rk.setMinWidth(ui.dp(24));
        r.addView(rk);
        r.addView(crest(team, 22));
        LinearLayout mid = ui.vbox();
        mid.setPadding(ui.dp(8), 0, ui.dp(8), 0);
        mid.addView(ui.single(name, 13, ui.TEXT, true));
        LinearLayout barBg = ui.hbox();
        barBg.setBackground(ui.rect(ui.PANEL2, 2, 0));
        View bar = new View(a);
        bar.setBackground(ui.rect(color, 2, 0));
        float frac = max <= 0 ? 0 : (float) Math.max(0.04, Math.min(1, value / max));
        barBg.addView(bar, new LinearLayout.LayoutParams(0, ui.dp(5), frac));
        barBg.addView(new View(a), new LinearLayout.LayoutParams(0, ui.dp(5), 1f - frac));
        mid.addView(barBg, ui.margins(0, 5, 0, 0));
        r.addView(mid, new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(ui.num(label, 17, ui.TEXT));
        f.addView(r, new FrameLayout.LayoutParams(-1, -2));
        if (mine) {
            View b = new View(a);
            b.setBackgroundColor(ui.ACCENT);
            FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(ui.dp(3), -1);
            bl.gravity = Gravity.START;
            f.addView(b, bl);
        }
        return f;
    }

    private View ratingBoard() throws JSONException {
        LinearLayout box = ui.section("RATING", "Rata-rata · ≥3 laga");
        JSONObject data = host.save().getData();
        JSONObject t = data.optJSONObject("tables");
        JSONObject rt = t == null ? null : t.optJSONObject("iml_player_ratings");
        JSONArray rows = rt == null ? null : rt.optJSONArray("rows");
        int season = sd.season();
        Map<String, double[]> agg = new LinkedHashMap<>();
        Map<String, Long> teamOf = new HashMap<>();
        if (rows != null) for (int i = 0; i < rows.length(); i++) {
            JSONArray r = rows.optJSONArray(i);
            if (r == null || r.optInt(1) != season) continue;
            String key = String.valueOf(r.opt(4));
            double[] v = agg.get(key);
            if (v == null) { v = new double[2]; agg.put(key, v); }
            v[0] += r.optDouble(6, 0);
            v[1] += 1;
            teamOf.put(key, r.optLong(3));
        }
        Map<String, String> own = new HashMap<>();
        for (int i = 0; i < repo.playerCount(); i++) own.put("c" + repo.cardAt(i), repo.displayName(i));
        List<Object[]> list = new ArrayList<>();
        for (Map.Entry<String, double[]> e : agg.entrySet()) {
            if (e.getValue()[1] < 3) continue;
            String k = e.getKey();
            String name = own.get(k);
            if (name == null && k.startsWith("n")) name = sd.playerName(k.substring(1));
            if (name == null) name = "#" + k.replaceAll("^[cn]", "");
            list.add(new Object[]{name, e.getValue()[0] / e.getValue()[1], teamOf.get(k), own.containsKey(k)});
        }
        Collections.sort(list, (x, y) -> Double.compare((Double) y[1], (Double) x[1]));
        if (list.isEmpty()) box.addView(ui.text("Belum ada rating musim ini.", 12, ui.MUTED, false));
        for (int i = 0; i < Math.min(15, list.size()); i++) {
            Object[] o = list.get(i);
            double v = (Double) o[1];
            box.addView(boardRow(i + 1, o[2] == null ? -1 : (Long) o[2], (String) o[0], v - 5, 5, KxUi.GREEN, (Boolean) o[3], String.format(Locale.US, "%.1f", v)));
        }
        return box;
    }

    private View otherLeagues() {
        LinearLayout p = newPage();
        List<Long> leagues = sd.availableLeagues();
        if (leagues.isEmpty()) return noData(p, "Data liga lain belum ada di save.");
        if (leagueSel < 0 || !leagues.contains(leagueSel)) leagueSel = leagues.contains(sd.competition()) ? sd.competition() : leagues.get(0);
        LinearLayout sel = ui.hbox();
        for (long id : leagues) {
            boolean on = id == leagueSel;
            LinearLayout chip = ui.vbox();
            chip.setPadding(ui.dp(14), ui.dp(8), ui.dp(14), ui.dp(8));
            chip.setBackground(ui.rect(on ? KxUi.alpha(ui.ACCENT, 0.25f) : ui.PANEL, 12, on ? ui.ACCENT : ui.LINE));
            chip.addView(ui.text(SeasonData.leagueName(id), 13, ui.TEXT, true));
            JSONObject os = sd.otherState(id);
            chip.addView(ui.text("Pekan " + Math.max(1, sd.currentRound(os) - 1) + " · " + SeasonData.leagueCountry(id), 10.5f, ui.MUTED, false));
            chip.setOnClickListener(v -> { leagueSel = id; shell.refresh(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = ui.dp(8);
            sel.addView(chip, lp);
        }
        p.addView(ui.hscroll(sel), ui.margins(0, 0, 0, 10));
        JSONObject st = sd.otherState(leagueSel);
        LinearLayout table = ui.section("KLASEMEN " + SeasonData.leagueName(leagueSel).toUpperCase(Locale.ROOT), "Musim " + sd.season());
        table.addView(standingsTable(st, leagueSel, true));
        int last = Math.max(1, sd.currentRound(st) - 1);
        List<SeasonData.Match> ms = sd.round(st, last);
        boolean anyPlayed = false;
        for (SeasonData.Match m : ms) anyPlayed |= m.played();
        if (!anyPlayed) ms = sd.round(st, 1);
        LinearLayout round = ui.section(anyPlayed ? "HASIL PEKAN " + last : "PEKAN 1 · JADWAL", null);
        long me = sd.myTeam();
        for (SeasonData.Match m : ms) round.addView(matchLine(m, m.home == me || m.away == me));
        p.addView(ui.columns(land, new float[]{1.15f, 1f}, table, round));
        return wrap(p);
    }

    private View europe() {
        LinearLayout p = newPage();
        List<String> keys = sd.europeKeys();
        if (keys.isEmpty()) return noData(p, "Data kompetisi Eropa belum ada di save.");
        if (euroSel == null || !keys.contains(euroSel)) euroSel = keys.get(0);
        String[] labels = new String[keys.size()];
        for (int i = 0; i < keys.size(); i++) labels[i] = SeasonData.europeName(keys.get(i));
        p.addView(chipRow(labels, SeasonData.europeName(euroSel), it -> {
            for (String k : keys) if (SeasonData.europeName(k).equals(it)) euroSel = k;
            euroMd = -1;
            shell.refresh();
        }), ui.margins(0, 0, 0, 10));
        List<SeasonData.Row> rows = sd.europeTable(euroSel);
        long me = sd.myTeam();
        LinearLayout table = ui.section("FASE LIGA · " + SeasonData.europeName(euroSel).toUpperCase(Locale.ROOT), rows.size() + " tim");
        Table t = new Table()
                .fixed("#", 34, Gravity.CENTER)
                .col("Tim", 2.6f, Gravity.START)
                .fixed("Main", 44, Gravity.CENTER)
                .fixed("M", 32, Gravity.CENTER).landOnly()
                .fixed("S", 32, Gravity.CENTER).landOnly()
                .fixed("K", 32, Gravity.CENTER).landOnly()
                .fixed("SG", 44, Gravity.CENTER)
                .fixed("Poin", 46, Gravity.CENTER);
        t.header();
        for (int i = 0; i < rows.size(); i++) {
            SeasonData.Row r = rows.get(i);
            int pos = i + 1;
            int bar = pos <= 8 ? KxUi.GREEN : pos <= 24 ? KxUi.YELLOW : 0xFF555861;
            LinearLayout tc = ui.hbox();
            tc.addView(crest(r.id, 24));
            LinearLayout names = ui.vbox();
            names.setPadding(ui.dp(10), 0, 0, 0);
            names.addView(ui.single(sd.clubName(r.id), 13.5f, ui.TEXT, r.id == me));
            String origin = sd.europeOrigin(euroSel, r.id);
            if (!origin.isEmpty()) names.addView(ui.single(origin, 10.5f, ui.MUTED, false));
            tc.addView(names, new LinearLayout.LayoutParams(0, -2, 1f));
            t.row(r.id == me, bar, cellNum(String.valueOf(pos), ui.MUTED), tc, cellNum(String.valueOf(r.p), ui.TEXT),
                    cellNum(String.valueOf(r.w), ui.TEXT), cellNum(String.valueOf(r.d), ui.TEXT), cellNum(String.valueOf(r.l), ui.TEXT),
                    cellNum(KxUi.signed(r.gd()), ui.TEXT), cellNum(String.valueOf(r.pts), ui.TEXT));
        }
        table.addView(t.box);
        table.addView(ui.text("Hijau: langsung 16 besar · Kuning: play-off · Abu: tersingkir", 11, ui.MUTED, false), ui.margins(0, 8, 0, 0));

        List<SeasonData.Match> all = sd.europeMatches(euroSel);
        int maxMd = 0, lastPlayed = 0;
        for (SeasonData.Match m : all) { maxMd = Math.max(maxMd, m.round); if (m.played()) lastPlayed = Math.max(lastPlayed, m.round); }
        if (euroMd < 1 || euroMd > maxMd) euroMd = Math.max(1, lastPlayed > 0 ? lastPlayed : 1);
        LinearLayout md = ui.section("MATCHDAY " + euroMd, "");
        LinearLayout mdRow = ui.hbox();
        for (int i = 1; i <= maxMd; i++) {
            final int k = i;
            TextView c = ui.num(String.valueOf(i), 14, i == euroMd ? KxUi.INK : ui.TEXT);
            c.setGravity(Gravity.CENTER);
            c.setBackground(ui.rect(i == euroMd ? KxUi.WHITE : ui.PANEL2, 2, ui.LINE));
            c.setOnClickListener(v -> { euroMd = k; shell.refresh(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ui.dp(40), ui.dp(32));
            lp.rightMargin = ui.dp(5);
            mdRow.addView(c, lp);
        }
        md.addView(ui.hscroll(mdRow), ui.margins(0, 0, 0, 8));
        for (SeasonData.Match m : all) if (m.round == euroMd) md.addView(matchLine(m, m.home == me || m.away == me));
        p.addView(ui.columns(land, new float[]{1.2f, 1f}, table, md));
        return wrap(p);
    }

    // =================================================================== PERKEMBANGAN

    private View growthLog() throws JSONException {
        LinearLayout p = newPage();
        JSONObject g = repo.metaObject("iml_growth_v1");
        JSONArray ev = g == null ? null : g.optJSONArray("events");
        LinearLayout box = ui.section("CATATAN PERKEMBANGAN", (ev == null ? 0 : ev.length()) + " item");
        if (ev == null || ev.length() == 0) { box.addView(ui.text("Belum ada catatan perkembangan.", 12, ui.MUTED, false)); p.addView(box); return wrap(p); }
        Map<String, Integer> idx = new HashMap<>();
        for (int i = 0; i < repo.playerCount(); i++) idx.put(repo.cardAt(i), i);
        // Kelompokkan per pemain + pekan (terbaru dulu).
        LinkedHashMap<String, List<JSONObject>> groups = new LinkedHashMap<>();
        for (int i = ev.length() - 1; i >= 0; i--) {
            JSONObject e = ev.optJSONObject(i);
            if (e == null) continue;
            String key = e.optString("card") + "|" + e.optInt("season") + "|" + e.optInt("fixture");
            List<JSONObject> l = groups.get(key);
            if (l == null) { l = new ArrayList<>(); groups.put(key, l); }
            l.add(e);
        }
        for (List<JSONObject> l : groups.values()) {
            JSONObject e0 = l.get(0);
            String card = e0.optString("card");
            Integer i = idx.get(card);
            String name = i == null ? "#" + card : repo.displayName(i);
            String pos = i == null ? "?" : GameData.positionName(NativeCareerRepository.param(repo.playerView(i), 0));
            LinearLayout r = ui.hbox();
            r.setPadding(0, ui.dp(8), 0, ui.dp(8));
            r.addView(ui.posChip(pos));
            r.addView(avatar(card, name, pos, 32), sized(ui.dp(32), ui.dp(32), 10, 0));
            LinearLayout mid = ui.vbox();
            mid.setPadding(ui.dp(10), 0, 0, 0);
            mid.addView(ui.single(name, 14, ui.TEXT, true));
            mid.addView(ui.text("Musim " + e0.optInt("season") + " · Pekan " + e0.optInt("fixture"), 11, ui.MUTED, false));
            r.addView(mid, new LinearLayout.LayoutParams(0, -2, 1f));
            LinearLayout chips = ui.hbox();
            for (JSONObject e : l) {
                String label;
                if ("potential".equals(e.optString("kind"))) label = "Potensi " + (e.optDouble("delta") >= 0 ? "+" : "") + String.format(Locale.US, "%.1f", e.optDouble("delta"));
                else label = GameData.abilityName(e.optInt("index")) + " " + KxUi.signed(e.optInt("delta"));
                TextView c = ui.chip(label, e.optDouble("delta") >= 0 ? KxUi.GREEN : KxUi.RED, KxUi.mix(e.optDouble("delta") >= 0 ? KxUi.GREEN : KxUi.RED, ui.PANEL, 0.16f));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
                lp.leftMargin = ui.dp(5);
                chips.addView(c, lp);
            }
            r.addView(land ? chips : ui.hscroll(chips), new LinearLayout.LayoutParams(land ? -2 : ui.dp(150), -2));
            if (i != null) { final int ii = i; r.setOnClickListener(v -> openEditor(ii)); }
            box.addView(r);
            box.addView(ui.divider());
        }
        p.addView(box);
        return wrap(p);
    }

    private View academy() throws JSONException {
        LinearLayout p = newPage();
        JSONObject y = repo.metaObject("iml_youth_v1");
        JSONObject seasons = y == null ? null : y.optJSONObject("seasons");
        if (seasons == null) return noData(p, "Data akademi belum ada di save.");
        String latestKey = null;
        int latestSeason = -1;
        Iterator<String> it = seasons.keys();
        int totalDrawn = 0;
        while (it.hasNext()) {
            String k = it.next();
            JSONObject s = seasons.optJSONObject(k);
            JSONArray dr = s == null ? null : s.optJSONArray("drawn");
            if (dr != null) totalDrawn += dr.length();
            try {
                int n = Integer.parseInt(k.replaceAll("[^0-9].*$", ""));
                if (n > latestSeason || (n == latestSeason && k.length() > (latestKey == null ? 0 : latestKey.length()))) { latestSeason = n; latestKey = k; }
            } catch (NumberFormatException ignored) { }
        }
        JSONObject cur = latestKey == null ? null : seasons.optJSONObject(latestKey);
        JSONArray drawn = cur == null ? new JSONArray() : cur.optJSONArray("drawn");
        if (drawn == null) drawn = new JSONArray();

        LinearLayout head = ui.panel();
        LinearLayout hr = ui.hbox();
        hr.addView(crest(sd.myTeam(), 64));
        LinearLayout ht = ui.vbox();
        ht.setPadding(ui.dp(14), 0, 0, 0);
        ht.addView(ui.caps("Academy", 11, ui.MUTED));
        ht.addView(ui.num("Akademi pemuda", 26, ui.TEXT));
        ht.addView(ui.text(sd.clubName(sd.myTeam()), 12, ui.MUTED, false));
        hr.addView(ht, new LinearLayout.LayoutParams(0, -2, 1f));
        head.addView(hr);
        LinearLayout stats = ui.hbox();
        stats.addView(ui.stat("Angkatan terbaru", String.valueOf(drawn.length()), ui.TEXT), ui.weight(1, 0));
        stats.addView(ui.stat("Total pemain", String.valueOf(totalDrawn), ui.TEXT), ui.weight(1, 8));
        stats.addView(ui.stat("Tanggal", cur == null ? "-" : cur.optString("date", "-"), ui.TEXT), ui.weight(1.3f, 8));
        head.addView(stats, ui.margins(0, 12, 0, 0));

        LinearLayout list = ui.section("PEMAIN AKADEMI", latestKey == null ? "" : "Angkatan " + latestKey);
        for (int i = 0; i < drawn.length(); i++) {
            JSONObject d = drawn.optJSONObject(i);
            if (d == null) continue;
            LinearLayout card = ui.hbox();
            card.setBackground(ui.rect(ui.PANEL2, 12, ui.LINE));
            card.setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12));
            String pos = d.optString("position", "?");
            card.addView(avatar(d.optString("card"), d.optString("name"), pos, 52));
            LinearLayout mid = ui.vbox();
            mid.setPadding(ui.dp(12), 0, 0, 0);
            LinearLayout top = ui.hbox();
            top.addView(ui.posChip(pos));
            JSONObject club = d.optJSONObject("club");
            TextView from = ui.single(club == null ? "" : "  dari " + club.optString("name"), 11, ui.MUTED, false);
            top.addView(from, new LinearLayout.LayoutParams(0, -2, 1f));
            mid.addView(top);
            mid.addView(ui.text(d.optString("name"), 16, ui.TEXT, true), ui.margins(0, 6, 0, 4));
            LinearLayout pr = ui.hbox();
            pr.addView(ui.caps("Potensi", 10, ui.MUTED));
            pr.addView(ui.rating(d.optInt("pa"), 15), sized(-2, -2, 8, 0));
            pr.addView(ui.chip(d.optString("tier_key", "-"), ui.TEXT, ui.PANEL), sized(-2, -2, 8, 0));
            mid.addView(pr);
            card.addView(mid, new LinearLayout.LayoutParams(0, -2, 1f));
            String state = d.optString("state");
            card.addView(ui.outlineChip("joined".equals(state) ? "Bergabung" : "released".equals(state) ? "Dilepas" : state, "joined".equals(state) ? KxUi.GREEN : ui.MUTED));
            list.addView(card, ui.margins(0, i == 0 ? 0 : 8, 0, 0));
        }
        if (drawn.length() == 0) list.addView(ui.text("Belum ada pemain akademi.", 12, ui.MUTED, false));
        p.addView(ui.columns(land, new float[]{1f, 1.6f}, head, list));

        // Kandidat yang masih menunggu direkrut ditampilkan terpisah dari riwayat angkatan.
        LinearLayout waitingPanel = ui.section("KANDIDAT MENUNGGU", "Rekrutmen ke skuad Offline");
        JSONArray waitingCandidates = new JSONArray();
        try {
            if (host.save() != null) {
                waitingCandidates = new NativeAcademyRepository(host.save()).listWaitingCandidates();
            }
        } catch (Exception e) {
            waitingPanel.addView(ui.text("Data kandidat tidak dapat dibaca: " + GameLabels.msg(e),
                    12, KxUi.GOLD, false));
        }
        boolean canRecruit = host.offlineCareerActive() && repo != null
                && repo.readOnlyReason() == null && host.save() != null;
        if (!canRecruit) {
            waitingPanel.addView(ui.text("Rekrutmen hanya tersedia pada karier Offline dengan save yang dapat diubah.",
                    12, ui.MUTED, false));
        }
        if (waitingCandidates.length() == 0) {
            waitingPanel.addView(ui.text("Tidak ada kandidat yang sedang menunggu.",
                    12, ui.MUTED, false));
        }
        for (int i = 0; i < waitingCandidates.length(); i++) {
            JSONObject candidate = waitingCandidates.optJSONObject(i);
            if (candidate == null) continue;
            final String seasonKey = candidate.optString("season_key", "");
            final String candidateId = candidate.optString("candidate_id", "");
            final String candidateName = candidate.optString("name", "Pemain akademi");
            String position = candidate.optString("position", "?");
            LinearLayout row = ui.vbox();
            row.setBackground(ui.rect(ui.PANEL2, 12, ui.LINE));
            row.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
            row.addView(ui.text(candidateName, 14, ui.TEXT, true));
            row.addView(ui.text(position + "  ·  OVR " + candidate.optInt("overall")
                            + "  ·  CA " + candidate.optInt("ca") + " / PA " + candidate.optInt("pa"),
                    11.5f, ui.MUTED, false), ui.margins(0, 4, 0, 0));
            android.widget.Button recruit = ui.button("Rekrut ke skuad", true);
            recruit.setAllCaps(false);
            boolean eligible = canRecruit && candidate.optBoolean("recruitable")
                    && !seasonKey.isEmpty() && !candidateId.isEmpty();
            recruit.setEnabled(eligible);
            if (eligible) {
                recruit.setOnClickListener(v -> new AlertDialog.Builder(a)
                        .setTitle("Rekrut " + candidateName + "?")
                        .setMessage("Pemain akan ditambahkan ke gameplayers, skuad, World, keuangan, dan riwayat akademi. Tindakan ini menyimpan perubahan pada karier Offline aktif.")
                        .setNegativeButton("Batal", null)
                        .setPositiveButton("Rekrut", (dialog, which) -> {
                            try {
                                JSONObject result = new NativeAcademyRepository(host.save())
                                        .recruit(seasonKey, candidateId, sd.myTeam());
                                toast("Berhasil merekrut " + candidateName
                                        + " · nomor punggung " + result.optInt("shirt_number"));
                                shell.refresh();
                            } catch (Exception failure) {
                                toast("Rekrutmen gagal: " + GameLabels.msg(failure));
                            }
                        }).show());
            } else {
                String reason = candidate.optString("blocked_reason",
                        canRecruit ? "Kandidat belum memenuhi syarat." : "Mode hanya-baca.");
                row.addView(ui.text(reason, 11, KxUi.GOLD, false), ui.margins(0, 5, 0, 0));
            }
            row.addView(recruit, ui.margins(0, 8, 0, 0));
            waitingPanel.addView(row, ui.margins(0, i == 0 ? 0 : 8, 0, 0));
        }
        p.addView(waitingPanel, ui.margins(0, 12, 0, 0));
        return wrap(p);
    }

    private View training() throws JSONException {
        LinearLayout p = newPage();
        JSONObject t = repo.metaObject("iml_training_v1");
        JSONObject plan = t == null ? null : t.optJSONObject("plan");
        if (plan == null) return noData(p, "Rencana latihan belum ada di save.");
        JSONArray days = plan.optJSONArray("days");
        LinearLayout box = ui.section("JADWAL PEKAN INI", plan.optBoolean("auto") ? "Otomatis" : "Manual");
        LinearLayout bars = ui.hbox();
        bars.setGravity(Gravity.BOTTOM);
        String[] names = {"Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min"};
        for (int i = 0; i < 7; i++) {
            String d = i < 5 && days != null ? days.optString(i, "rest") : (i == 5 ? "match" : "rest");
            LinearLayout col = ui.vbox();
            col.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
            col.setBackground(ui.rect(i == 5 ? KxUi.mix(ui.ACCENT, ui.PANEL, 0.3f) : ui.PANEL2, 12, i == 5 ? ui.ACCENT : ui.LINE));
            col.setPadding(ui.dp(4), ui.dp(8), ui.dp(4), ui.dp(8));
            col.addView(ui.text(names[i], 12, ui.MUTED, true));
            if (i == 5) {
                TextView m = ui.text("Laga", 15, ui.TEXT, true);
                col.addView(m, ui.margins(0, 40, 0, 40));
            } else {
                int h = GameLabels.intensity(d);
                View bar = new View(a);
                bar.setBackground(ui.rect(intensityColor(d), 2, 0));
                LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ui.dp(land ? 44 : 26), ui.dp(h));
                bl.topMargin = ui.dp(110 - h);
                col.addView(bar, bl);
            }
            TextView lbl = ui.single(GameLabels.dayLabel(d), 11, i == 5 ? ui.TEXT : intensityColor(d), true);
            lbl.setGravity(Gravity.CENTER);
            col.addView(lbl, ui.margins(0, 8, 0, 0));
            bars.addView(col, ui.weightFill(1f, i == 0 ? 0 : 6));
        }
        box.addView(bars, new LinearLayout.LayoutParams(-1, ui.dp(190)));
        LinearLayout focus = ui.section("FOKUS TIM", null);
        String f = plan.optString("focus", "");
        String[][] fs = {{"attack", "Kombinasi serangan", "Tembakan · Umpan · Dribel"}, {"defense", "Organisasi pertahanan", "Bertahan · Duel udara · Kekuatan"},
                {"stamina", "Cadangan stamina", "Kecepatan · Kekuatan"}};
        for (String[] it : fs) {
            boolean on = it[0].equals(f) || (it[0].equals("defense") && "defence".equals(f));
            LinearLayout r = ui.hbox();
            r.setBackground(ui.rect(on ? KxUi.mix(ui.ACCENT, ui.PANEL, 0.2f) : ui.PANEL2, 12, on ? ui.ACCENT : ui.LINE));
            r.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12));
            r.addView(ui.text(it[1], 14, ui.TEXT, true));
            TextView s = ui.single("   " + it[2], 12, ui.MUTED, false);
            r.addView(s, new LinearLayout.LayoutParams(0, -2, 1f));
            focus.addView(r, ui.margins(0, 0, 0, 8));
        }
        p.addView(ui.columns(land, new float[]{1.5f, 1f}, box, focus));
        return wrap(p);
    }

    private int intensityColor(String d) {
        switch (d) {
            case "intense": case "hard": return KxUi.RED;
            case "normal": return KxUi.GREEN;
            case "recovery": return KxUi.BLUE;
            default: return ui.MUTED;
        }
    }

 

    private View financeOverview() throws JSONException {
        LinearLayout p = newPage();
        addPageIntro(p, "KEUANGAN / IKHTISAR", "Keuangan klub",
                "Pantau dana transfer, beban gaji, batas payroll, dan arus operasional musim aktif.",
                "Musim " + sd.season());
        JSONObject f = repo.metaObject("iml_finance_v1");
        double budget = repo.budget();
        LinearLayout funds = ui.section("DANA TRANSFER", null);
        funds.addView(ui.num(KxUi.money(budget), land ? 38 : 32, KxUi.GOLD));
        funds.addView(ui.text("Anggaran transfer tersedia", 12, ui.MUTED, false), ui.margins(0, 4, 0, 12));
        LinearLayout quickBudget = ui.hbox();
        String[] quickLabels = {"+100 jt", "+1 M", "+10 M", "−100 jt"};
        String[] quickActions = {"budget100", "budget1", "budget10", "budgetMinus100"};
        for (int i = 0; i < quickLabels.length; i++) {
            final String action = quickActions[i];
            android.widget.Button q = ui.button(quickLabels[i], false);
            q.setTextSize(10.5f);
            q.setOnClickListener(v -> {
                if (!host.offlineCareerActive()) { toast("Dana hanya dapat diubah pada karier Offline."); return; }
                host.career().quickAction(action);
            });
            quickBudget.addView(q, ui.weight(1, i == 0 ? 0 : 5));
        }
        funds.addView(quickBudget, ui.margins(0, 0, 0, 10));
        double alloc = f == null ? 0 : f.optDouble("wage_alloc", 0);
        funds.addView(kv("Dipindahkan ke gaji", KxUi.moneyK(alloc)));
        funds.addView(kv("Dana awal karier", KxUi.money(f == null ? 0 : f.optDouble("start", 0))));
        funds.addView(kv("Pendapatan per minggu", KxUi.moneyM(f == null ? 0 : f.optDouble("rev_week", 0))));
        android.widget.Button edit = ui.accentButton("Ubah dana");
        edit.setOnClickListener(v -> shell.open("finance", "Dana"));
        funds.addView(edit, ui.margins(0, 12, 0, 0));

        JSONObject wc = myWorldClub();
        int wage = totalWeeklyWageK();
        double cap = wc == null ? 0 : wc.optDouble("wage_cap", 0);
        LinearLayout wages = ui.section("GAJI", "Detail ›");
        wages.getChildAt(0).setOnClickListener(v -> shell.open("finance", "Gaji"));
        wages.addView(ui.num(KxUi.moneyK(wage), land ? 34 : 30, ui.TEXT));
        wages.addView(ui.text("Per minggu · sekitar " + KxUi.moneyK(wage * 52.0) + " per musim", 12, ui.MUTED, false), ui.margins(0, 4, 0, 10));
        if (cap > 0) {
            wages.addView(progress(wage / cap, wage > cap ? KxUi.RED : KxUi.GOLD));
            wages.addView(kv("Batas gaji mingguan", KxUi.moneyK(cap)));
            wages.addView(kv("Ruang gaji", KxUi.moneyK(Math.max(0, cap - wage))));
        }

        LinearLayout ops = ui.section("OPERASIONAL MUSIM INI", "€M");
        Map<String, Double> sums = new LinkedHashMap<>();
        JSONArray ledger = f == null ? null : f.optJSONArray("ledger");
        int season = sd.season();
        double net = 0;
        if (ledger != null) for (int i = 0; i < ledger.length(); i++) {
            JSONObject e = ledger.optJSONObject(i);
            if (e == null || e.optInt("season") != season) continue;
            String k = e.optString("kind");
            if ("board".equals(k) || "prize".equals(k)) continue;
            double amt = e.optDouble("amount", 0);
            sums.put(k, (sums.containsKey(k) ? sums.get(k) : 0) + amt);
            net += amt;
        }
        TextView netV = ui.num((net >= 0 ? "+" : "") + KxUi.moneyM(net), land ? 32 : 28, net >= 0 ? KxUi.GREEN : KxUi.RED);
        ops.addView(netV);
        ops.addView(ui.text("Tanpa alokasi dewan & hadiah · musim " + season, 11, ui.MUTED, false), ui.margins(0, 4, 0, 10));
        double max = 0;
        for (double v : sums.values()) max = Math.max(max, Math.abs(v));
        for (Map.Entry<String, Double> e : sums.entrySet()) {
            LinearLayout r = ui.vbox();
            LinearLayout top = ui.hbox();
            top.addView(ui.text(GameLabels.financeLabel(e.getKey()), 13, ui.TEXT, false), new LinearLayout.LayoutParams(0, -2, 1f));
            top.addView(ui.num((e.getValue() >= 0 ? "+" : "") + String.format(Locale.US, "%,.1f", e.getValue()), 15, e.getValue() >= 0 ? KxUi.GREEN : KxUi.RED));
            r.addView(top);
            r.addView(progress(max == 0 ? 0 : Math.abs(e.getValue()) / max, e.getValue() >= 0 ? KxUi.GREEN : KxUi.RED), ui.margins(0, 5, 0, 0));
            ops.addView(r, ui.margins(0, 6, 0, 4));
        }
        if (sums.isEmpty()) ops.addView(ui.text("Belum ada transaksi musim ini.", 12, ui.MUTED, false));
        if (land) {
            p.removeView(funds);
            p.removeView(wages);
            p.removeView(ops);
            LinearLayout financeLeft = ui.vbox();
            financeLeft.addView(funds);
            financeLeft.addView(wages, ui.margins(0, 12, 0, 0));
            p.addView(ui.columns(true, new float[]{1f, 1.08f}, financeLeft, ops));
        } // Portrait sections are already attached to the page by ui.section().
        return wrap(p);
    }

    /** Satu pintu pengaturan untuk kedua kontrol mengambang agar mudah ditemukan pengguna. */
    /** Audio hub mirrors the settings reference while keeping the existing player and dock screens intact. */
    private View audioSettings() {
        LinearLayout page = newPage();
        addPageIntro(page, "PENGATURAN / AUDIO", "Audio KeeyX",
                "Kelola pemutar musik, volume sistem, vinyl, dan kontrol audio mengambang.",
                "Audio & Musik");
        LinearLayout music = ui.section("KEEYX MUSIC PLAYER", "Playlist · Equalizer · Timer");
        music.addView(ui.text("Pilih lagu dari perangkat, atur antrean, mode putar, equalizer, timer tidur, dan pemutaran latar.", 12.5f, ui.MUTED, false));
        android.widget.Button openMusic = ui.accentButton("Buka pengaturan musik");
        openMusic.setOnClickListener(v -> shell.open("settings", "Musik"));
        music.addView(openMusic, ui.margins(0, 10, 0, 0));

        LinearLayout dock = ui.section("FLOATING VOLUME + MUSIK", "Volume · Vinyl · Musik");
        dock.addView(ui.text("Dock ringkas dapat menampilkan tiga ikon sekaligus. Volume membuka slider dan mute; vinyl memutar/jeda; Musik membuka panel lengkap.", 12.5f, ui.MUTED, false));
        android.widget.Button openDock = ui.accentButton("Atur Floating Dock");
        openDock.setOnClickListener(v -> shell.open("settings", "Tombol volume"));
        dock.addView(openDock, ui.margins(0, 10, 0, 0));
        page.addView(ui.columns(land, new float[]{1f, 1f}, music, dock));
        return wrap(page);
    }

    private View controlsSettings() {
        LinearLayout page = newPage();
        addPageIntro(page, "PENGATURAN / KONTROL", "Kontrol mengambang", "Atur tombol Musik dan Volume dari satu tempat. Perubahan desain diterapkan pada kontrol aktif.", "KeeyX");

        boolean vip = VipStatus.active(a);
        boolean overlayPermission = android.provider.Settings.canDrawOverlays(a);
        android.content.SharedPreferences volumePrefs = a.getSharedPreferences(VolumeService.PREFS, android.content.Context.MODE_PRIVATE);

        boolean musicEnabled = KxMusicOverlay.installed(a);
        boolean volumeEnabled = volumePrefs.getBoolean("enabled", false) && overlayPermission && vip;
        String combinedStatus = volumeEnabled
                ? "Kontrol gabungan aktif"
                : musicEnabled ? "Pemutar aktif · tombol global belum aktif" : "Kontrol belum diaktifkan";

        LinearLayout combined = ui.section("KONTROL TERPADU", combinedStatus);
        combined.addView(ui.text("Satu tombol mengambang untuk volume dan pemutar musik. Tidak ada dua tombol yang saling menumpuk.", 12.5f, ui.MUTED, false));
        combined.addView(ui.divider(), ui.margins(0, 10, 0, 8));
        combined.addView(kv("Ketuk singkat", "Kontrol volume sistem"));
        combined.addView(kv("Tekan dan tahan", "Buka pemutar musik KeeyX"));
        combined.addView(kv("Geser", "Pindahkan posisi tombol"));
        combined.addView(kv("Status player", musicEnabled ? "Terpasang" : "Belum diaktifkan"));
        combined.addView(kv("Status tombol global",
                !vip ? "Khusus VIP" : !overlayPermission ? "Izin overlay belum diberikan"
                        : volumeEnabled ? "Aktif" : "Tidak aktif"));

        LinearLayout actions = ui.hbox();
        android.widget.Button playerButton = ui.button("Atur pemutar", false);
        playerButton.setOnClickListener(v -> shell.open("settings", "Musik"));
        android.widget.Button volumeButton = ui.accentButton("Atur tombol gabungan");
        volumeButton.setOnClickListener(v -> shell.open("settings", "Tombol volume"));
        actions.addView(playerButton, ui.weight(1f, 0));
        actions.addView(volumeButton, ui.weight(1f, 8));
        combined.addView(actions, ui.margins(0, 12, 0, 0));
        page.addView(combined, ui.margins(0, 0, 0, 12));

        if (!overlayPermission) {
            android.widget.Button permission = ui.button("Berikan izin tampil di atas aplikasi lain", false);
            permission.setOnClickListener(v -> openOverlayPermission());
            page.addView(permission);
        }
        page.addView(ui.text("Pengaturan ini tersimpan di perangkat dan tidak mengubah file karier atau playlist.", 11.5f, ui.MUTED, false));
        return wrap(page);
    }

    private View musicScreen() {
        if (!VipStatus.active(a))
            return vipBenefitLocked("MUSIK VIP", "Playlist, tambah lagu, equalizer, kontrol volume, timer tidur, overlay musik, dan pemutaran background tersedia saat entitlement VIP aktif. Akses Free tetap dapat memainkan fitur inti KeeyX.");
        LinearLayout p = newPage();
        addPageIntro(p, "PENGATURAN / PEMUTAR MUSIK", "KeeyX Music Player",
                "Kelola pustaka lagu, antrean, mode putar, timer, dan tombol player terpadu.",
                "VIP · Audio");

        // A dedicated entry opens the full player layout; the settings below remain
        // available as a separate management surface and never compete for screen space.
        LinearLayout fullPlayer = ui.section("MUSIC PLAYER", "FULL SCREEN");
        fullPlayer.addView(ui.text(
                "Buka tampilan pemutar lengkap. Layout akan menyesuaikan ruang layar: dua kolom pada landscape lebar, bertumpuk dan dapat discroll pada layar sempit.",
                12, ui.MUTED, false), ui.margins(0, 0, 0, 10));
        android.widget.Button openPlayer = ui.accentButton("Buka Music Player");
        openPlayer.setOnClickListener(v -> {
            try {
                a.startActivity(new android.content.Intent(a, KxMusicPanelActivity.class));
            } catch (RuntimeException unavailable) {
                KxToast.make(a, "Pemutar musik tidak dapat dibuka saat ini.", Toast.LENGTH_SHORT).show();
            }
        });
        fullPlayer.addView(openPlayer, ui.match());
        p.addView(fullPlayer, ui.margins(0, 0, 0, 12));

        LinearLayout box = ui.section(a.getString(R.string.music_player_title).toUpperCase(Locale.ROOT), null);
        box.addView(ui.text(a.getString(R.string.music_player_description), 12, ui.MUTED, false), ui.margins(0, 0, 0, 12));
        android.widget.Button choose = ui.accentButton(a.getString(R.string.music_choose_files));
        choose.setOnClickListener(v -> host.pickMusicFiles());
        box.addView(choose, ui.margins(0, 0, 0, 8));
        android.widget.Button imp = ui.button("Impor cadangan playlist (.json)", false);
        imp.setOnClickListener(v -> host.pickPlaylistJson());
        box.addView(imp, ui.margins(0, 0, 0, 14));
        LinearLayout ctl = ui.hbox();
        String[] icons = {"⏮\uFE0E", "▶\uFE0E", "⏸\uFE0E", "⏭\uFE0E", "⏹\uFE0E"};
        String[] acts = {MusicPlaybackService.ACTION_PREV, MusicPlaybackService.ACTION_PLAY, MusicPlaybackService.ACTION_PAUSE,
                MusicPlaybackService.ACTION_NEXT, MusicPlaybackService.ACTION_STOP};
        for (int i = 0; i < icons.length; i++) {
            final String act = acts[i];
            android.widget.Button b = ui.button(icons[i], i == 1);
            b.setOnClickListener(v -> MusicPlaybackService.command(a, act));
            ctl.addView(b, ui.weight(1f, i == 0 ? 0 : 6));
        }
        box.addView(ctl, ui.margins(0, 0, 0, 14));
        box.addView(ui.text("Mode putar", 12, ui.MUTED, false), ui.margins(0, 0, 0, 6));
        final String[] modes = {"Normal", "Acak lagu", "Ulang playlist"};
        box.addView(chipRow(modes, modes[MusicPlaybackService.getPlayMode(a)], it -> {
            for (int i = 0; i < modes.length; i++) if (modes[i].equals(it)) MusicPlaybackService.setPlayMode(a, i);
        }));
        box.addView(ui.text(a.getString(R.string.music_volume), 12, ui.MUTED, false), ui.margins(0, 14, 0, 4));
        android.widget.SeekBar vol = new android.widget.SeekBar(a);
        vol.setMax(100);
        vol.setProgress(a.getSharedPreferences("keeyx_native_music", 0).getInt("volume", 80));
        vol.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar b, int value, boolean user) {
                if (user) MusicPlaybackService.setVolume(a, value);
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar b) { }
            @Override public void onStopTrackingTouch(android.widget.SeekBar b) { }
        });
        box.addView(vol, ui.match());

        LinearLayout sleep = ui.section("TIMER TIDUR", null);
        long at = MusicPlaybackService.sleepAt(a);
        sleep.addView(ui.text(at > 0 ? "Aktif · musik dijeda pukul "
                + new java.text.SimpleDateFormat("HH:mm", Locale.getDefault()).format(new java.util.Date(at)) : "Tidak aktif",
                13, ui.TEXT, true), ui.margins(0, 0, 0, 10));
        LinearLayout row = ui.hbox();
        int[] mins = {15, 30, 45, 60, 90};
        for (int i = 0; i < mins.length; i++) {
            final int m = mins[i];
            android.widget.Button b = ui.button(m + "m", false);
            b.setOnClickListener(v -> {
                MusicPlaybackService.setSleepTimer(a, m);
                KxToast.make(a, "Musik akan dijeda dalam " + m + " menit", Toast.LENGTH_SHORT).show();
                shell.refresh();
            });
            row.addView(b, ui.weight(1f, i == 0 ? 0 : 6));
        }
        sleep.addView(row);
        android.widget.Button off = ui.button("Matikan timer", false);
        off.setOnClickListener(v -> { MusicPlaybackService.setSleepTimer(a, 0); shell.refresh(); });
        sleep.addView(off, ui.margins(0, 8, 0, 0));
        sleep.addView(ui.text(a.getString(R.string.music_note), 11, ui.MUTED, false), ui.margins(0, 12, 0, 0));
        LinearLayout now = nowPlayingCard();
        // Pengaturan tombol musik mengikuti pola index.html: baris Atur membuka popup, Selesai menutupnya.
        final android.content.SharedPreferences mp = a.getSharedPreferences(KxMusicOverlay.POS, android.content.Context.MODE_PRIVATE);
        LinearLayout btnBox = ui.section("TOMBOL MUSIK", "piringan");
        // Samakan kontrol utama dengan legacy index.html: pemutar dan tombol piringan diatur terpisah.
        android.widget.Switch playerEnabled = new android.widget.Switch(a);
        playerEnabled.setText("Aktifkan pemutar musik");
        playerEnabled.setTextColor(ui.TEXT);
        playerEnabled.setChecked(KxMusicOverlay.installed(a));
        playerEnabled.setOnCheckedChangeListener((button, checked) -> {
            KxMusicOverlay.setInstalled(a, checked);
            shell.refresh();
        });
        btnBox.addView(playerEnabled, ui.margins(0, 0, 0, 8));
        btnBox.addView(ui.text("Pengaturan ini mengaktifkan atau menonaktifkan panel pemutar; pengaturan tombol piringan di bawah tetap terpisah.",
                11, ui.MUTED, false), ui.margins(0, 0, 0, 8));
        LinearLayout musicSetRow = ui.hbox();
        musicSetRow.addView(ui.text("Atur tampilan piringan musik", 13, ui.TEXT, true),
                new LinearLayout.LayoutParams(0, -2, 1f));
        android.widget.Button musicSet = ui.button("Atur", true);
        musicSet.setOnClickListener(v -> {
            final android.app.AlertDialog[] settingsDialog = new android.app.AlertDialog[1];
            LinearLayout body = ui.vbox();
            body.setPadding(ui.dp(4), ui.dp(8), ui.dp(4), 0);
            body.addView(ui.text("Model tombol musik", 12, ui.MUTED, false));
            String selectedModel = mp.getString(KxMusicModelView.PREF_KEY, "cassette");
            String selectedLabel = "Kaset";
            for (int mi=0; mi<KxMusicModelView.IDS.length; mi++)
                if (KxMusicModelView.IDS[mi].equals(selectedModel)) selectedLabel = KxMusicModelView.LABELS[mi];
            body.addView(chipRow(KxMusicModelView.LABELS, selectedLabel, it -> {
                for (int mi=0; mi<KxMusicModelView.LABELS.length; mi++) {
                    if (KxMusicModelView.LABELS[mi].equals(it)) {
                        mp.edit().putString(KxMusicModelView.PREF_KEY, KxMusicModelView.IDS[mi]).apply();
                        KxMusicBubble.update(a);
                        if (settingsDialog[0] != null) settingsDialog[0].dismiss();
                        musicSet.postDelayed(() -> musicSet.performClick(), 160);
                        break;
                    }
                }
            }));
            body.addView(ui.text("Model yang dipilih berlaku pada tombol mengambang dan pemutar musik.", 11, ui.MUTED, false),
                    ui.margins(0, 6, 0, 10));
            body.addView(volSlider(mp, "size", "Ukuran tombol musik", 60, 160, 100, "%"));
            body.addView(volSlider(mp, "show", "Bagian yang terlihat", 30, 100, 100, "%"));
            android.widget.Switch visible = new android.widget.Switch(a);
            visible.setText("Tampilkan tombol musik");
            visible.setTextColor(ui.TEXT);
            visible.setChecked(!mp.getBoolean("hidden", false));
            visible.setOnCheckedChangeListener((b, checked) -> KxMusicOverlay.setDiscShown(a, checked));
            body.addView(visible, ui.margins(0, 8, 0, 0));
            body.addView(ui.text("Piringan dapat digeser ke posisi yang nyaman. Menyembunyikannya tidak menghentikan musik.",
                    11, ui.MUTED, false), ui.margins(0, 8, 0, 0));
            settingsDialog[0] = new KxDialog(a).setTitle("Tombol musik").setView(body)
                    .setPositiveButton("Selesai", (d, w) -> KxDialog.close(d)).show();
        });
        musicSetRow.addView(musicSet);
        btnBox.addView(musicSetRow);
        btnBox.addView(ui.text("Geser piringan untuk memindahkannya ke mana saja.", 11, ui.MUTED, false),
                ui.margins(0, 6, 0, 0));
        // Piringan juga melayang di luar KeeyX (di atas aplikasi lain) selama musik aktif.
        boolean outOn = KxMusicBubble.enabled(a), outPerm = KxMusicBubble.permitted(a);
        btnBox.addView(ui.divider(), ui.margins(0, 12, 0, 10));
        btnBox.addView(ui.text("Tampil di luar KeeyX", 13, ui.TEXT, true));
        btnBox.addView(ui.text(!outPerm ? "Ketuk Nyalakan, lalu izinkan KeeyX tampil di atas aplikasi lain (sekali saja, juga untuk tombol volume)."
                : outOn ? "Aktif. Ketuk piringan untuk panel pemutar, tahan untuk membuka KeeyX."
                : "Mati", 11.5f, outOn && outPerm ? KxUi.GREEN : ui.MUTED, false), ui.margins(0, 2, 0, 8));
        android.widget.Button outBtn = ui.button(outOn && outPerm ? "Matikan" : "Nyalakan", !(outOn && outPerm));
        outBtn.setOnClickListener(v -> {
            if (outOn && outPerm) { KxMusicBubble.setEnabled(a, false); shell.refresh(); return; }
            KxMusicBubble.setEnabled(a, true);
            if (!KxMusicBubble.permitted(a)) openOverlayPermission();
            shell.refresh();
        });
        btnBox.addView(outBtn, ui.match());
        sleep.addView(btnBox, ui.margins(0, 12, 0, 0));
        if (land) {
            LinearLayout left = new LinearLayout(a);
            left.setOrientation(LinearLayout.VERTICAL);
            left.addView(now);
            left.addView(audiusCard(), ui.margins(0, 12, 0, 0));
            left.addView(box, ui.margins(0, 12, 0, 0));
            LinearLayout right = new LinearLayout(a);
            right.setOrientation(LinearLayout.VERTICAL);
            right.addView(sleep, ui.margins(0, 12, 0, 0));
            p.addView(ui.columns(true, new float[]{1f, 1f}, left, right));
        } else {
            p.addView(now);
            p.addView(audiusCard(), ui.margins(0, 12, 0, 0));
            p.addView(box, ui.margins(0, 12, 0, 0));
            p.addView(sleep, ui.margins(0, 12, 0, 0));
        }
        return wrap(p);
    }

    /** Kartu "Sedang diputar": kaset berlabel sampul album + lirik berjalan (offline maupun Audius). */
    private LinearLayout nowPlayingCard() {
        LinearLayout c = ui.section("SEDANG DIPUTAR", null);
        c.addView(new NowPlayingPanel(a, ui, land));
        return c;
    }

    // ---- Audius ----
    private String audiusQuery = "", audiusStatus = "";
    private java.util.List<AudiusApi.Track> audiusTracks = new java.util.ArrayList<>();
    private boolean audiusBusy;

    private void audiusLoad(final String url, final String label) {
        if (audiusBusy) return;
        audiusBusy = true;
        audiusStatus = "Memuat " + label + "…";
        shell.refresh();
        new Thread(() -> {
            java.util.List<AudiusApi.Track> r = null;
            String err = null;
            try { r = AudiusApi.fetch(url); } catch (Exception e) { err = "Gagal terhubung ke Audius. Periksa internet."; }
            final java.util.List<AudiusApi.Track> fr = r;
            final String fe = err;
            a.runOnUiThread(() -> {
                audiusBusy = false;
                if (fr != null) { audiusTracks = fr; audiusStatus = fr.isEmpty() ? "Tidak ada lagu ditemukan." : fr.size() + " lagu · " + label; }
                else audiusStatus = fe;
                if ("Musik".equals(shell.tab())) shell.refresh();
            });
        }, "kx-audius").start();
    }

    private void audiusPlay(int index) {
        java.util.ArrayList<String> uris = new java.util.ArrayList<>();
        for (AudiusApi.Track t : audiusTracks) uris.add(AudiusApi.queueUri(t));
        android.content.Intent i = new android.content.Intent(a, MusicPlaybackService.class)
                .setAction(MusicPlaybackService.ACTION_QUEUE)
                .putStringArrayListExtra(MusicPlaybackService.EXTRA_URIS, uris)
                .putExtra(MusicPlaybackService.EXTRA_INDEX, index);
        if (!MusicPlaybackService.startQueue(a, i)) return;
        KxToast.make(a, "Memutar dari KeeyX Online…", Toast.LENGTH_SHORT).show();
    }

    /** Panel Audius: cari lagu / tren, ketuk untuk memutar semua hasil mulai dari lagu itu. */
    private LinearLayout audiusCard() {
        LinearLayout c = ui.section("KEEYX ONLINE", null);
        c.addView(ui.text("KeeyX Online · butuh internet", 12, ui.MUTED, false), ui.margins(0, 0, 0, 8));
        final EditText q = new EditText(a);
        ui.styleInput(q);
        q.setHint("Cari lagu atau artis");
        q.setHintTextColor(ui.DIM);
        q.setTextColor(ui.TEXT);
        q.setSingleLine(true);
        q.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        q.setText(audiusQuery);
        c.addView(q, ui.match());
        LinearLayout row = ui.hbox();
        android.widget.Button go = ui.accentButton("Cari");
        go.setOnClickListener(v -> {
            audiusQuery = q.getText().toString().trim();
            if (audiusQuery.length() == 0) { KxToast.make(a, "Ketik kata kunci dulu", Toast.LENGTH_SHORT).show(); return; }
            audiusLoad(AudiusApi.searchUrl(audiusQuery), "\"" + audiusQuery + "\"");
        });
        q.setOnEditorActionListener((v, id, e) -> { go.performClick(); return true; });
        android.widget.Button tr = ui.button("Trending", false);
        tr.setOnClickListener(v -> { audiusQuery = q.getText().toString().trim(); audiusLoad(AudiusApi.trendingUrl(), "Trending"); });
        row.addView(go, ui.weight(1f, 0));
        row.addView(tr, ui.weight(1f, 6));
        c.addView(row, ui.margins(0, 8, 0, 0));
        if (audiusStatus.length() > 0) c.addView(ui.text(audiusStatus, 12, ui.MUTED, false), ui.margins(0, 10, 0, 4));
        for (int i = 0; i < audiusTracks.size(); i++) {
            final int idx = i;
            AudiusApi.Track t = audiusTracks.get(i);
            LinearLayout r = ui.hbox();
            r.setGravity(android.view.Gravity.CENTER_VERTICAL);
            r.setPadding(0, ui.dp(8), 0, ui.dp(8));
            TextView n = ui.text(t.title, 13, ui.TEXT, true);
            n.setSingleLine(true);
            n.setEllipsize(android.text.TextUtils.TruncateAt.END);
            TextView ar = ui.text(t.artist, 11, ui.MUTED, false);
            ar.setSingleLine(true);
            ar.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.addView(n);
            col.addView(ar);
            r.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
            r.addView(ui.text(String.format(Locale.US, "%d:%02d", t.seconds / 60, t.seconds % 60), 11, ui.MUTED, false));
            r.setOnClickListener(v -> audiusPlay(idx));
            c.addView(ui.divider());
            c.addView(r);
        }
        return c;
    }

    private static String fmtDb(int db) { return (db > 0 ? "+" : "") + db + " dB"; }

    private View transferMarket() throws Exception {
        LinearLayout p = newPage();
        addPageIntro(p, "TRANSFER / PASAR", "Pasar transfer",
                "Pantau bursa, kandidat, dan transaksi sesuai jendela transfer karier aktif.",
                "Musim " + sd.season());
        NativeTransferRepository tr = new NativeTransferRepository(host.save());
        JSONObject win = tr.getWindowStatus();
        addPageIntro(p, "TRANSFER / MARKET", "Pasar pemain", "Temukan target rekrut, kelola penjualan, dan pantau pemain bebas kontrak.", "Musim " + win.optInt("world_season", 0));
        LinearLayout st = ui.section("JENDELA TRANSFER", "Musim " + win.optInt("world_season", 0));
        st.addView(kv("Jendela", win.optString("window_id", "Tidak tersedia")));
        st.addView(kv("Batas jendela", win.optString("to", "Tidak tersedia")));
        st.addView(kv("Antrean beli / jual", win.optInt("buys_count", 0) + " / " + win.optInt("sells_count", 0)));

        LinearLayout find = ui.section("CARI PEMAIN", null);
        EditText q = new EditText(a);
        ui.styleInput(q);
        q.setSingleLine(true);
        q.setHint("Nama atau posisi");
        q.setTextColor(ui.TEXT);
        q.setHintTextColor(ui.MUTED);
        find.addView(q, ui.match());
        android.widget.Button go = ui.accentButton("Cari di pasar");
        find.addView(go, ui.margins(0, 8, 0, 8));
        LinearLayout results = ui.vbox();
        find.addView(results, ui.match());
        go.setOnClickListener(v -> {
            try {
                results.removeAllViews();
                JSONArray found = tr.searchPlayers(q.getText().toString(), 50);
                for (int i = 0; i < found.length(); i++) {
                    JSONObject pl = found.optJSONObject(i);
                    if (pl == null) continue;
                    final String id = pl.optString("world_player_id", "");
                    final String name = pl.optString("name", "Pemain");
                    final boolean free = pl.optLong("club_id", -1) == 0;
                    android.widget.Button b = ui.button(name + " · " + pl.optString("position", "") + " · OVR "
                            + pl.optInt("overall", 0) + (free ? " · Bebas" : ""), false);
                    b.setOnClickListener(x -> host.transferBuy(id, name, free));
                    results.addView(b, ui.margins(0, 0, 0, 5));
                }
                if (found.length() == 0) results.addView(ui.text("Tidak ada pemain yang cocok.", 12, ui.MUTED, false));
            } catch (Exception e) {
                KxToast.make(a, String.valueOf(e.getMessage()), Toast.LENGTH_LONG).show();
            }
        });

        LinearLayout sell = ui.section("JUAL PEMAIN KLUB", null);
        try {
            long club = new NativeClubLeagueRepository(host.save()).getCurrentClubId();
            if (club <= 0) {
                sell.addView(ui.text("Klub aktif belum tersedia pada save ini.", 12, ui.MUTED, false));
            } else {
                JSONArray own = tr.listClubPlayers(club);
                for (int i = 0; i < own.length(); i++) {
                    JSONObject pl = own.optJSONObject(i);
                    if (pl == null) continue;
                    final String id = pl.optString("world_player_id", "");
                    final String name = pl.optString("name", "Pemain");
                    final double val = pl.optDouble("value", 0);
                    android.widget.Button b = ui.button(name + " · " + pl.optString("position", "") + " · OVR "
                            + pl.optInt("overall", 0), false);
                    b.setOnClickListener(x -> host.transferSell(id, name, club, val));
                    sell.addView(b, ui.margins(0, 0, 0, 5));
                }
                if (own.length() == 0) sell.addView(ui.text("Tidak ada pemain klub aktif.", 12, ui.MUTED, false));
            }
        } catch (Exception e) {
            sell.addView(ui.text("Daftar jual tidak tersedia: " + e.getMessage(), 12, ui.MUTED, false));
        }

        JSONArray fa = tr.listFreeAgents(100);
        LinearLayout free = ui.section("PEMAIN BEBAS KONTRAK", fa.length() + " pemain");
        for (int i = 0; i < fa.length(); i++) {
            JSONObject pl = fa.optJSONObject(i);
            if (pl == null) continue;
            final String id = pl.optString("world_player_id", "");
            final String name = pl.optString("name", "Pemain");
            android.widget.Button b = ui.button(name + " · " + pl.optString("position", "") + " · OVR "
                    + pl.optInt("overall", 0) + " · Rekrut", false);
            b.setOnClickListener(x -> host.transferBuy(id, name, true));
            free.addView(b, ui.margins(0, 0, 0, 5));
        }

        JSONArray hist = tr.getTransferHistory(30);
        LinearLayout hl = ui.section("RIWAYAT TRANSFER", null);
        for (int i = 0; i < hist.length(); i++) {
            JSONObject it = hist.optJSONObject(i);
            if (it == null) continue;
            hl.addView(kv(it.optString("name", it.optString("player", "Transfer")),
                    it.optString("fee", "0") + " · " + it.optString("date", it.optString("season", ""))));
        }
        if (hist.length() == 0) hl.addView(ui.text("Belum ada transfer.", 12, ui.MUTED, false));
        if (land) {
            p.removeView(st);
            p.removeView(find);
            p.removeView(sell);
            LinearLayout marketLeft = ui.vbox();
            marketLeft.addView(st);
            marketLeft.addView(find, ui.margins(0, 12, 0, 0));
            p.addView(ui.columns(true, new float[]{1.04f, 1f}, marketLeft, sell));
        } // Portrait sections are already attached to the page by ui.section().
        p.addView(ui.columns(land, new float[]{1f, 1f}, free, hl), ui.margins(0, 12, 0, 0));
        return wrap(p);
    }

    private View generalSettings() {
        LinearLayout p = newPage();
        addPageIntro(p, "PENGATURAN / UMUM", "Preferensi KeeyX",
                "Atur bahasa, tema dasar, musik otomatis, getaran, dan informasi aplikasi.",
                KxVersion.label());
        LinearLayout lang = ui.section(a.getString(R.string.language_title).toUpperCase(Locale.ROOT), null);
        android.widget.Button pick = ui.accentButton(a.getString(R.string.choose_language) + " · "
                + KeeyXLocale.displayName(KeeyXLocale.getTag(a)));
        pick.setOnClickListener(v -> host.languagePicker());
        lang.addView(pick, ui.match());

        LinearLayout theme = ui.section(a.getString(R.string.theme_title).toUpperCase(Locale.ROOT), null);
        android.widget.Button open = ui.accentButton(a.getString(R.string.open_theme_picker));
        open.setOnClickListener(v -> shell.open("settings", "Tampilan"));
        theme.addView(open, ui.match());

        LinearLayout soundtrack = ui.section("MUSIK OTOMATIS", "Diputar saat KeeyX dibuka");
        if (VipStatus.active(a)) {
            CheckBox autoMusic = new CheckBox(a);
            autoMusic.setText("Putar musik latar otomatis");
            autoMusic.setTextColor(ui.TEXT);
            autoMusic.setTextSize(13);
            autoMusic.setButtonTintList(android.content.res.ColorStateList.valueOf(ui.ACCENT));
            autoMusic.setChecked(KxBackgroundSoundtrack.isEnabled(a));
            autoMusic.setOnCheckedChangeListener((button, checked) -> {
                KxBackgroundSoundtrack.setEnabled(a, checked);
                toast(checked ? "Musik otomatis aktif saat aplikasi dibuka." : "Musik otomatis dimatikan.");
            });
            soundtrack.addView(autoMusic, ui.match());
        } else {
            android.widget.Button lockedMusic = ui.button("Musik otomatis · VIP", false);
            lockedMusic.setOnClickListener(v -> VipStatus.require(a, NativeVipAccessPolicy.Feature.THEME_CUSTOMIZATION));
            soundtrack.addView(lockedMusic, ui.match());
        }

        LinearLayout haptics = ui.section("GETARAN", "Efek getar saat interaksi di KeeyX");
        CheckBox vibration = new CheckBox(a);
        vibration.setText("Aktifkan getaran");
        vibration.setTextColor(ui.TEXT);
        vibration.setTextSize(13);
        vibration.setButtonTintList(android.content.res.ColorStateList.valueOf(ui.ACCENT));
        vibration.setChecked(KxHaptics.isEnabled(a));
        vibration.setOnCheckedChangeListener((button, checked) -> {
            KxHaptics.setEnabled(a, checked);
            toast(checked ? "Getaran KeeyX diaktifkan." : "Semua getaran KeeyX dimatikan.");
        });
        haptics.addView(vibration, ui.match());

        LinearLayout about = ui.section(a.getString(R.string.about_title).toUpperCase(Locale.ROOT), null);
        String version = "?";
        try { version = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName; } catch (Exception ignored) { }
        about.addView(ui.text("KeeyX " + KxVersion.label(), 13, ui.TEXT, true));
        about.addView(ui.text("© 2026 KeeyX", 12, ui.MUTED, false), ui.margins(0, 4, 0, 0));
        about.addView(ui.text("Three Worlds, One Universe", 11, ui.MUTED, true), ui.margins(0, 8, 0, 0));
        about.addView(ui.text("Your Football, Your Control.", 11, ui.ACCENT, true), ui.margins(0, 3, 0, 0));
        p.addView(ui.columns(land, new float[]{1f, 1f, 1f, 1f, 1f}, lang, theme, soundtrack, haptics, about));
        return wrap(p);
    }

    /** Update screen links to the canonical release source; this build does not silently sideload APKs. */
    private View updateScreen() {
        LinearLayout page = newPage();
        String installedVersion = KxVersion.label();
        try {
            android.content.pm.PackageInfo info = a.getPackageManager().getPackageInfo(a.getPackageName(), 0);
            if (info.versionName != null && !info.versionName.trim().isEmpty()) installedVersion = info.versionName;
        } catch (Exception ignored) { }
        addPageIntro(page, "PENGATURAN / UPDATE", "Pembaruan KeeyX",
                "Periksa catatan versi dan unduh paket resmi dari halaman rilis KeeyX.",
                "Versi terpasang " + installedVersion);
        LinearLayout card = ui.section("SUMBER RESMI", "GitHub Releases");
        card.addView(ui.text("Pembaruan tidak dipasang diam-diam oleh aplikasi. Buka halaman rilis untuk melihat versi, changelog, dan file APK yang diterbitkan.", 12.5f, ui.MUTED, false));
        android.widget.Button releases = ui.accentButton("Buka halaman update resmi");
        releases.setOnClickListener(v -> {
            try { a.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse("https://github.com/keeyx666/Native-Project/releases"))); }
            catch (RuntimeException error) { toast("Browser tidak tersedia untuk membuka halaman rilis."); }
        });
        card.addView(releases, ui.margins(0, 12, 0, 0));
        android.widget.Button changelog = ui.button("Buka changelog", false);
        changelog.setOnClickListener(v -> {
            try { a.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse("https://github.com/keeyx666/Native-Project/blob/KeeyX-Duel/CHANGELOG.md"))); }
            catch (RuntimeException error) { toast("Browser tidak tersedia untuk membuka changelog."); }
        });
        card.addView(changelog, ui.margins(0, 8, 0, 0));
        page.addView(card);
        return wrap(page);
    }

    private View aboutScreen() {
        LinearLayout page = newPage();
        String version = KxVersion.label();
        String packageName = a.getPackageName();
        try {
            android.content.pm.PackageInfo info = a.getPackageManager().getPackageInfo(packageName, 0);
            if (info.versionName != null && !info.versionName.trim().isEmpty()) version = info.versionName;
        } catch (Exception ignored) { }
        addPageIntro(page, "PENGATURAN / TENTANG", "Tentang KeeyX",
                "Identitas aplikasi, versi terpasang, kanal komunitas, dan informasi proyek.",
                version);
        LinearLayout card = ui.section("KEEYX", "Three Worlds, One Universe");
        card.addView(ui.text("Your Football, Your Control.", 16, ui.ACCENT, true));
        card.addView(ui.text("Versi: " + version + "\nPaket: " + packageName + "\nMode: Legacy · League · Majesty",
                12, ui.MUTED, false), ui.margins(0, 8, 0, 0));
        TextView telegram = ui.text("Telegram resmi: t.me/KeeyX", 13, ui.ACCENT, true);
        telegram.setPadding(0, ui.dp(14), 0, ui.dp(8));
        telegram.setOnClickListener(v -> {
            try { a.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse("https://t.me/KeeyX"))); }
            catch (RuntimeException error) { toast("Browser tidak tersedia untuk membuka Telegram."); }
        });
        card.addView(telegram);
        android.widget.Button repository = ui.button("Lihat proyek KeeyX", false);
        repository.setOnClickListener(v -> {
            try { a.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse("https://github.com/keeyx666/Native-Project"))); }
            catch (RuntimeException error) { toast("Browser tidak tersedia untuk membuka proyek."); }
        });
        card.addView(repository, ui.margins(0, 4, 0, 0));
        page.addView(card);
        return wrap(page);
    }

    private View accountScreen() {
        LinearLayout p = newPage();
        boolean signedIn = KxAccount.hasLogin(a);
        addPageIntro(p, "PENGATURAN / AKUN", "Akun KeeyX",
                "Kelola sesi akun, autentikasi, dan status layanan yang terhubung ke server KeeyX.",
                signedIn ? "Sudah login" : "Belum login");
        boolean server = NativeBackendConfig.fromBuildConfig().isAuthConfigured();
        LinearLayout acc = ui.section("STATUS AKUN", null);
        acc.addView(ui.text(signedIn ? "Sudah login" : "Belum login", 18, ui.TEXT, true), ui.margins(0, 0, 0, 4));
        acc.addView(ui.text(signedIn ? "ID akun: " + KxAccount.accountId(a)
                : server ? "Login untuk match online, rank, dan VIP otomatis."
                : "Server KeeyX belum diatur di build ini, jadi login belum bisa dipakai.", 12, ui.MUTED, false));
        Runnable after = () -> shell.refresh();
        if (!signedIn) {
            android.widget.Button em = ui.accentButton("Login dengan Email / OTP");
            em.setOnClickListener(v -> KxAccount.emailLogin(a, after));
            acc.addView(em, ui.margins(0, 12, 0, 0));
        } else {
            android.widget.Button out = ui.button("Keluar dari akun ini", false);
            out.setOnClickListener(v -> new KxDialog(a)
                    .setTitle("Keluar dari akun")
                    .setMessage("Sesi di perangkat ini akan dihapus. Sesi di perangkat lain tetap aktif.")
                    .setNegativeButton("Batal", null)
                    .setPositiveButton("Keluar", (dialog, which) ->
                            KxAccount.logout(a, () -> { toast("Kamu sudah keluar dari akun ini."); shell.refresh(); }))
                    .show());
            acc.addView(out, ui.margins(0, 12, 0, 8));
            android.widget.Button outAll = ui.button("Keluar dari semua perangkat", false);
            outAll.setOnClickListener(v -> new KxDialog(a)
                    .setTitle("Keluar dari semua perangkat?")
                    .setMessage("Semua sesi aktif akun KeeyX pada perangkat lain juga akan dicabut. Kamu harus login kembali.")
                    .setNegativeButton("Batal", null)
                    .setPositiveButton("Keluar dari semua", (dialog, which) -> {
                        outAll.setEnabled(false);
                        KxAccount.logoutAll(a, revoked -> {
                            toast(revoked
                                    ? "Semua sesi akun berhasil dicabut."
                                    : "Sesi perangkat ini dihapus, tetapi server belum mengonfirmasi pencabutan sesi lain.");
                            shell.refresh();
                        });
                    })
                    .show());
            acc.addView(outAll, ui.margins(0, 0, 0, 0));
        }
        LinearLayout vip = ui.section("KEEY X VIP", null);
        boolean vipActive = VipStatus.active(a);
        boolean deviceCode = NativeProCode.isActive(a);
        long vipUntil = deviceCode ? NativeProCode.activeUntil(a) : 0L;
        vip.addView(ui.text("Status: " + (vipActive ? "VIP aktif" : "KeeyX Free"), 15,
                vipActive ? KxUi.GOLD : ui.TEXT, true), ui.margins(0, 0, 0, 4));
        String vipDescription;
        if (!vipActive) {
            vipDescription = "Belum ada entitlement VIP yang valid. Aktifkan melalui kode VIP resmi atau pembelian akun yang telah diverifikasi server.";
        } else if (!deviceCode) {
            vipDescription = "VIP akun telah diverifikasi oleh server KeeyX.";
        } else if (vipUntil == -1L) {
            vipDescription = "Kode VIP permanen aktif pada perangkat ini.";
        } else if (vipUntil > 0L) {
            vipDescription = "Kode VIP berlaku sampai " + new java.text.SimpleDateFormat(
                    "d MMM yyyy, HH:mm", Locale.forLanguageTag("id-ID")).format(new java.util.Date(vipUntil)) + ".";
        } else {
            vipDescription = "Entitlement VIP aktif dan telah diverifikasi.";
        }
        vip.addView(ui.text(vipDescription, 12, ui.MUTED, false));
        android.widget.Button pay = ui.accentButton("Paket VIP & pembayaran Indonesia");
        pay.setOnClickListener(v -> host.vipPayments());
        vip.addView(pay, ui.margins(0, 12, 0, 0));
        p.addView(ui.columns(land, new float[]{1f, 1f}, acc, vip));
        return wrap(p);
    }

    private static final class FormationView extends View {
        private final float[][] slots;
        private final int dotColor, lineColor;
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

        FormationView(Context c, String formation, int dotColor) {
            super(c);
            this.slots = Tactics.slots(formation);
            this.dotColor = dotColor;
            this.lineColor = 0x66FFFFFF;
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            p.setStyle(android.graphics.Paint.Style.FILL);
            p.setColor(0xFF1E6B3A);
            c.drawRoundRect(0, 0, w, h, h * 0.04f, h * 0.04f, p);
            p.setStyle(android.graphics.Paint.Style.STROKE);
            p.setColor(lineColor);
            p.setStrokeWidth(Math.max(2f, h * 0.012f));
            c.drawRect(w * 0.02f, h * 0.04f, w * 0.98f, h * 0.96f, p);
            c.drawLine(w / 2, h * 0.04f, w / 2, h * 0.96f, p);
            c.drawCircle(w / 2, h / 2, h * 0.14f, p);
            c.drawRect(w * 0.02f, h * 0.28f, w * 0.17f, h * 0.72f, p);
            c.drawRect(w * 0.83f, h * 0.28f, w * 0.98f, h * 0.72f, p);
            p.setStyle(android.graphics.Paint.Style.FILL);
            p.setColor(dotColor);
            for (int i = 0; i < slots.length; i++) {
                c.drawCircle(w * (0.04f + 0.92f * Math.min(1f, slots[i][0] / 0.72f)),
                        h * (0.06f + 0.88f * slots[i][1]), Math.max(5f, h * 0.045f), p);
            }
        }
    }

    /** Taktik yang sedang diatur: false = Karier, true = Match Online. */
    private boolean tacOnline;

    private View tacticsScreen() throws Exception {
        LinearLayout p = newPage();
        final boolean on = tacOnline;
        addPageIntro(p, "TAKTIK / MATCH PLAN", "Rencana Pertandingan",
                "Atur formasi, gaya bermain, efek pelatih, dan rencana pergantian pemain.",
                on ? "Match Online" : "Karier Offline");
        LinearLayout mode = ui.section("SET TAKTIK", on ? "Match Online" : "Karier");
        mode.addView(chipRow(new String[]{"Karier", "Match Online"}, on ? "Match Online" : "Karier",
                it -> { tacOnline = "Match Online".equals(it); shell.refresh(); }));
        mode.addView(ui.text(on
                ? "Dipakai di laga online & tanding lokal. Kekuatan pemain memakai nilai ASLI; hasil Editor pemain tidak berlaku."
                : "Dipakai di laga liga karier (Lewati, Tonton, Main sendiri). Editan pemain berlaku.",
                12, ui.MUTED, false), ui.margins(0, 8, 0, 0));
        p.addView(mode, ui.margins(0, 0, 0, 12));
        final String curF = TacticsStore.formation(a, on), curS = TacticsStore.style(a, on);
        double rating = on ? 0 : TacticsStore.coachRating(repo);
        final Tactics t = on ? new Tactics(curF, curS, 0) : TacticsStore.current(a, repo, false);

        // Data pemain/manager Online tidak boleh berasal dari repository karier Offline.
        int[] cnt = new int[4];
        double own = 120;
        if (on) {
            mode.addView(ui.text("Roster, susunan 11+13, dan kekuatan pertandingan diambil dari server saat matchmaking. Halaman ini hanya menyimpan preferensi formasi dan gaya main Online.", 12, ui.MUTED, false), ui.margins(0, 8, 0, 0));
        } else {
            try {
                List<MatchEngine.Player> xi = new ArrayList<>();
                for (int i : MatchDay.xiIndexes(repo)) xi.add(MatchDay.enginePlayer(repo, i, false));
                own = MatchEngine.strength(xi);
                for (MatchEngine.Player pl : xi) {
                    switch (pl.group) { case "GK": cnt[0]++; break; case "DF": cnt[1]++; break; case "MF": cnt[2]++; break; default: cnt[3]++; }
                }
            } catch (IllegalStateException e) {
                mode.addView(ui.text(e.getMessage(), 12, KxUi.RED, true), ui.margins(0, 8, 0, 0));
            } catch (Exception ignored) { }
        }

        LinearLayout fm = ui.section("FORMASI", t.formation);
        fm.addView(chipRow(Tactics.FORMATIONS, curF, it -> { TacticsStore.set(a, it, curS, on); shell.refresh(); }));
        FormationView fv = new FormationView(a, curF, ui.ACCENT);
        fm.addView(fv, new LinearLayout.LayoutParams(-1, ui.dp(land ? 190 : 210)));
        String[] fp = curF.split("-");
        int needMf = 0;
        for (int i = 1; i < fp.length - 1; i++) needMf += Integer.parseInt(fp[i]);
        boolean fit = cnt[1] == Integer.parseInt(fp[0]) && cnt[2] == needMf && cnt[3] == Integer.parseInt(fp[fp.length - 1]);
        if (!on) fm.addView(ui.text("Susunanmu: " + cnt[1] + " DF · " + cnt[2] + " MF · " + cnt[3] + " FW"
                + (fit ? " — cocok dengan formasi." : " — beda dengan formasi; di lapangan pemain tetap ditempatkan sesuai posisi aslinya."),
                12, fit ? KxUi.GREEN : ui.MUTED, false), ui.margins(0, 10, 0, 0));

        LinearLayout st = ui.section("GAYA MAIN", t.style);
        st.addView(chipRow(Tactics.STYLES, curS, it -> { TacticsStore.set(a, curF, it, on); shell.refresh(); }));
        st.addView(ui.text(GameLabels.styleNote(curS), 12, ui.MUTED, false), ui.margins(0, 10, 0, 0));

        if (on) {
            p.addView(ui.columns(land, new float[]{1f, 1f}, fm, st));
        } else {
            LinearLayout mg = ui.section("MANAJER & EFEK", null);
            mg.addView(kv("Kemampuan manajer", rating <= 0 ? "-" : String.valueOf(Math.round(rating))));
            mg.addView(kv("Bonus coaching", String.format(Locale.US, "+%.1f%%", (t.coachBonus() - 1) * 100)));
            mg.addView(kv("Kebugaran (stamina)", String.format(Locale.US, "%+.1f%%", (t.fitness - 1) * 100)));
            mg.addView(kv("Sebagai unggulan", t.effect(own + 10, own)));
            mg.addView(kv("Sebagai underdog", t.effect(own - 10, own)));
            p.addView(ui.columns(land, new float[]{1.2f, 1f, 1f}, fm, st, mg));
            p.addView(subsSection(t), ui.margins(0, 12, 0, 0));
        }
        return wrap(p);
    }

    private LinearLayout subsSection(Tactics t) throws Exception {
        final List<Integer> xiIdx = MatchDay.xiIndexes(repo), benchIdx = MatchDay.benchIndexes(repo);
        final Map<String, String> nm = new HashMap<>();
        for (int i : xiIdx) nm.put(repo.cardAt(i), repo.displayName(i));
        for (int i : benchIdx) nm.put(repo.cardAt(i), repo.displayName(i));
        final boolean on = tacOnline;
        final List<String[]> raw = new ArrayList<>(TacticsStore.rawSubs(a, on));
        Collections.sort(raw, (x, y) -> Integer.parseInt(x[0]) - Integer.parseInt(y[0]));
        LinearLayout sec = ui.section("PERGANTIAN & STAMINA", raw.size() + " / " + Stamina.MAX_SUBS);
        sec.addView(ui.text("Tanpa rencana: ganti otomatis menit 65, 75, 85.", 12, ui.MUTED, false), ui.margins(0, 0, 0, 8));
        sec.addView(kv("Efek kebugaran vs otomatis", String.format(Locale.US, "%+.1f%%", (t.fitness - 1) * 100)));
        if (raw.isEmpty()) sec.addView(ui.text("Pergantian otomatis.", 12, ui.MUTED, false), ui.margins(0, 6, 0, 6));
        for (String[] s : raw) {
            LinearLayout row = ui.hbox();
            String o = nm.get(s[1]), n = nm.get(s[2]);
            boolean ok = o != null && n != null && xiIdx.contains(indexOfCard(s[1])) && benchIdx.contains(indexOfCard(s[2]));
            TextView tv = ui.text(s[0] + "'  " + (o == null ? "?" : o) + " → " + (n == null ? "?" : n) + (ok ? "" : "  (tak valid)"),
                    13, ok ? ui.TEXT : KxUi.RED, false);
            row.addView(tv, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView del = ui.text("✕", 16, ui.MUTED, true);
            del.setPadding(ui.dp(12), ui.dp(6), ui.dp(4), ui.dp(6));
            del.setOnClickListener(v -> { raw.remove(s); TacticsStore.setRawSubs(a, raw, on); shell.refresh(); });
            row.addView(del);
            sec.addView(row, ui.margins(0, 4, 0, 4));
        }
        android.widget.Button add = ui.accentButton("Tambah pergantian");
        add.setEnabled(raw.size() < Stamina.MAX_SUBS && !benchIdx.isEmpty());
        add.setOnClickListener(v -> pickSub(raw, xiIdx, benchIdx, nm));
        sec.addView(add, ui.margins(0, 10, 0, 0));
        if (benchIdx.isEmpty()) sec.addView(ui.text("Isi bangku cadangan dulu di tab Skuad.", 11, ui.MUTED, false), ui.margins(0, 6, 0, 0));
        return sec;
    }

    private int indexOfCard(String card) {
        try { for (int i = 0; i < repo.playerCount(); i++) if (card.equals(repo.cardAt(i))) return i; } catch (Exception ignored) { }
        return -1;
    }

    private void pickSub(List<String[]> raw, List<Integer> xiIdx, List<Integer> benchIdx, Map<String, String> nm) {
        final String[] minutes = {"46", "55", "60", "65", "70", "75", "80", "85"};
        new KxDialog(a).setTitle("Menit pergantian").setItems(minutes, (d1, w1) -> {
            final String minute = minutes[w1];
            List<String> outCards = new ArrayList<>(), outNames = new ArrayList<>();
            for (int i : xiIdx) {
                try {
                    String c = repo.cardAt(i);
                    boolean used = false;
                    for (String[] s : raw) if (s[1].equals(c)) used = true;
                    if (!used) { outCards.add(c); outNames.add(repo.displayName(i)); }
                } catch (Exception ignored) { }
            }
            new KxDialog(a).setTitle("Pemain keluar").setItems(outNames.toArray(new String[0]), (d2, w2) -> {
                final String outCard = outCards.get(w2);
                List<String> inCards = new ArrayList<>(), inNames = new ArrayList<>();
                for (int i : benchIdx) {
                    try {
                        String c = repo.cardAt(i);
                        boolean used = false;
                        for (String[] s : raw) if (s[2].equals(c)) used = true;
                        if (!used) { inCards.add(c); inNames.add(repo.displayName(i)); }
                    } catch (Exception ignored) { }
                }
                new KxDialog(a).setTitle("Pemain masuk").setItems(inNames.toArray(new String[0]), (d3, w3) -> {
                    raw.add(new String[]{minute, outCard, inCards.get(w3)});
                    TacticsStore.setRawSubs(a, raw, tacOnline);
                    shell.refresh();
                }).setNegativeButton("Batal", null).show();
            }).setNegativeButton("Batal", null).show();
        }).setNegativeButton("Batal", null).show();
    }

    /** Riwayat transaksi: 100 catatan terbaru dari buku kas save, dikelompokkan per musim. */
    private View financeHistory() throws JSONException {
        LinearLayout p = newPage();
        JSONObject f = repo.metaObject("iml_finance_v1");
        JSONArray ledger = f == null ? null : f.optJSONArray("ledger");
        int n = ledger == null ? 0 : ledger.length();
        addPageIntro(p, "KEUANGAN / RIWAYAT", "Riwayat transaksi",
                "Telusuri pemasukan dan pengeluaran yang benar-benar tercatat di save.",
                n + " transaksi");
        LinearLayout sum = ui.section("RINGKASAN", n + " transaksi");
        double in = 0, out = 0;
        for (int i = 0; i < n; i++) {
            JSONObject e = ledger.optJSONObject(i);
            if (e == null) continue;
            double v = e.optDouble("amount", 0);
            if (v >= 0) in += v; else out += v;
        }
        sum.addView(kv("Total pemasukan", "+" + KxUi.moneyM(in)));
        sum.addView(kv("Total pengeluaran", KxUi.moneyM(out)));
        sum.addView(kv("Selisih", (in + out >= 0 ? "+" : "") + KxUi.moneyM(in + out)));
        LinearLayout list = ui.section("TRANSAKSI TERBARU", "maks. 100");
        if (n == 0) list.addView(ui.text("Belum ada transaksi di save ini.", 12, ui.MUTED, false));
        int shown = 0, lastSeason = Integer.MIN_VALUE;
        for (int i = n - 1; i >= 0 && shown < 100; i--) {
            JSONObject e = ledger.optJSONObject(i);
            if (e == null) continue;
            int season = e.optInt("season", 0);
            if (season != lastSeason) {
                list.addView(ui.text("MUSIM " + season, 11, KxUi.GOLD, true), ui.margins(0, shown == 0 ? 0 : 14, 0, 4));
                lastSeason = season;
            }
            double amt = e.optDouble("amount", 0);
            LinearLayout r = ui.hbox();
            r.addView(ui.text(GameLabels.financeLabel(e.optString("kind", "")), 13, ui.TEXT, false), new LinearLayout.LayoutParams(0, -2, 1f));
            r.addView(ui.num((amt >= 0 ? "+" : "") + String.format(Locale.US, "%,.1f", amt), 14, amt >= 0 ? KxUi.GREEN : KxUi.RED));
            list.addView(r, ui.margins(0, 5, 0, 5));
            shown++;
        }
        p.addView(ui.columns(land, new float[]{1f, 1.6f}, sum, list));
        return wrap(p);
    }

    private View progress(double frac, int color) {
        LinearLayout bg = ui.hbox();
        bg.setBackground(ui.rect(ui.PANEL2, 2, 0));
        float f = (float) Math.max(0, Math.min(1, frac));
        View bar = new View(a);
        bar.setBackground(ui.rect(color, 2, 0));
        bg.addView(bar, new LinearLayout.LayoutParams(0, ui.dp(6), Math.max(0.001f, f)));
        bg.addView(new View(a), new LinearLayout.LayoutParams(0, ui.dp(6), Math.max(0.001f, 1f - f)));
        return bg;
    }

    private View wages() throws JSONException {
        LinearLayout p = newPage();
        List<Object[]> rows = new ArrayList<>();
        int total = 0, max = 0;
        for (int i = 0; i < repo.playerCount(); i++) {
            JSONObject pl = repo.playerView(i);
            JSONObject ct = pl.optJSONObject("_iml_contract");
            int w = ct == null ? 0 : ct.optInt("wage");
            total += w;
            max = Math.max(max, w);
            rows.add(new Object[]{i, pl, w, ct == null ? 0 : ct.optInt("until")});
        }
        Collections.sort(rows, (x, y) -> (Integer) y[2] - (Integer) x[2]);
        addPageIntro(p, "KEUANGAN / GAJI", "Beban gaji skuad",
                "Bandingkan gaji mingguan, batas klub, dan tanggal berakhirnya kontrak.",
                rows.size() + " pemain");
        JSONObject wc = myWorldClub();
        LinearLayout sum = ui.section("TOTAL GAJI MINGGUAN", null);
        sum.addView(ui.num(KxUi.moneyK(total), land ? 40 : 32, KxUi.GOLD));
        if (wc != null) {
            double cap = wc.optDouble("wage_cap", 0);
            sum.addView(ui.text("Batas " + KxUi.moneyK(cap), 12, ui.MUTED, false), ui.margins(0, 4, 0, 8));
            sum.addView(progress(cap <= 0 ? 0 : total / cap, total > cap ? KxUi.RED : KxUi.GOLD));
        }
        if (wc != null && total > wc.optDouble("wage_cap", 0) && wc.optDouble("wage_cap", 0) > 0)
            sum.addView(ui.text("Melewati batas: tidak bisa merekrut.", 12, KxUi.RED, true), ui.margins(0, 10, 0, 0));
        LinearLayout list = ui.section("GAJI PEMAIN", rows.size() + " pemain");
        for (Object[] r : rows) {
            int i = (Integer) r[0];
            JSONObject pl = (JSONObject) r[1];
            int w = (Integer) r[2];
            LinearLayout row = ui.hbox();
            row.setPadding(0, ui.dp(8), 0, ui.dp(8));
            String pos = GameData.positionName(NativeCareerRepository.param(pl, 0));
            row.addView(ui.posChip(pos));
            TextView nm = ui.single(repo.displayName(i), 14, ui.TEXT, true);
            nm.setPadding(ui.dp(10), 0, ui.dp(8), 0);
            row.addView(nm, new LinearLayout.LayoutParams(0, -2, 1.2f));
            if (land) {
                LinearLayout barBox = ui.vbox();
                barBox.addView(progress(max == 0 ? 0 : w / (double) max, KxUi.GOLD));
                row.addView(barBox, new LinearLayout.LayoutParams(0, -2, 1.3f));
            }
            TextView wv = ui.num(KxUi.moneyK(w), 15, KxUi.GOLD);
            wv.setGravity(Gravity.END);
            row.addView(wv, new LinearLayout.LayoutParams(ui.dp(84), -2));
            int until = (Integer) r[3];
            TextView ut = ui.num(until > 0 ? sd.seasonEndYear(until) + ".06" : "-", 14, ui.MUTED);
            ut.setGravity(Gravity.END);
            row.addView(ut, new LinearLayout.LayoutParams(ui.dp(70), -2));
            row.setOnClickListener(v -> editContract(i));
            list.addView(row);
            list.addView(ui.divider());
        }
        p.addView(ui.columns(land, new float[]{1f, 2f}, sum, list));
        return wrap(p);
    }

 

    private View coachProfile() throws JSONException {
        LinearLayout p = newPage();
        addPageIntro(p, "PELATIH / PROFIL", "Profil pelatih",
                "Ringkasan manajer, kemampuan, dan dompet pribadi dalam karier aktif.",
                "Musim " + sd.season());
        JSONObject c = repo.coach();
        JSONObject attrs = c.optJSONObject("attributes");
        int sum = 0, n = 0;
        if (attrs != null) { Iterator<String> it = attrs.keys(); while (it.hasNext()) { sum += attrs.optInt(it.next()); n++; } }
        LinearLayout card = ui.panel();
        LinearLayout row = ui.hbox();
        FrameLayout av = new FrameLayout(a);
        av.setBackground(ui.rect(KxUi.GOLD, 40, 0));
        KxIconView ic = new KxIconView(a, "coach", KxUi.INK);
        FrameLayout.LayoutParams il = new FrameLayout.LayoutParams(ui.dp(36), ui.dp(36));
        il.gravity = Gravity.CENTER;
        av.addView(ic, il);
        row.addView(av, new LinearLayout.LayoutParams(ui.dp(76), ui.dp(76)));
        LinearLayout names = ui.vbox();
        names.setPadding(ui.dp(14), 0, 0, 0);
        names.addView(ui.text(c.optString("name", "-"), 22, ui.TEXT, true));
        JSONObject emp = c.optJSONObject("employment");
        names.addView(ui.text("Manajer " + sd.clubName(sd.myTeam()) + " · sejak " + (emp == null ? c.optString("created_on") : emp.optString("hired_on", c.optString("created_on"))), 12, ui.MUTED, false), ui.margins(0, 4, 0, 0));
        row.addView(names, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout ov = ui.vbox();
        ov.setGravity(Gravity.END);
        ov.addView(ui.caps("Keseluruhan", 10, ui.MUTED));
        final TextView overall = ui.num(n == 0 ? "-" : String.valueOf(Math.round(sum / (float) n)), 40, KxUi.GOLD);
        ov.addView(overall);
        row.addView(ov);
        card.addView(row);
        LinearLayout wallet = ui.vbox();
        wallet.setBackground(ui.rect(ui.PANEL2, 12, ui.LINE));
        wallet.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12));
        wallet.addView(ui.caps("Dompet pribadi", 10, ui.MUTED));
        wallet.addView(ui.num(KxUi.money(repo.walletBalance()), 30, ui.TEXT), ui.margins(0, 6, 0, 0));
        if (emp != null) {
            wallet.addView(kv("Gaji kontrak / minggu", KxUi.money(emp.optDouble("weekly_wage_eur"))));
            wallet.addView(kv("Dibayar sampai", emp.optString("paid_through", "-")));
        }
        wallet.setOnClickListener(v -> shell.open("coach", "Dompet"));
        card.addView(wallet, ui.margins(0, 14, 0, 0));

        LinearLayout ab = ui.section("KEMAMPUAN", "0–90");
        final List<String> coachKeys = new ArrayList<>();
        final List<SeekBar> coachBars = new ArrayList<>();
        // Inline coach editing is a premium Offline feature. Keep the profile readable
        // for Free users, but never allow an unsaved slider state to be committed.
        final boolean coachEditAllowed = host.offlineCareerActive() && VipStatus.active(a);
        if (!coachEditAllowed) {
            ab.addView(ui.text("Pengeditan kemampuan pelatih tersedia untuk VIP pada karier Offline.", 12, ui.MUTED, false),
                    ui.margins(0, 2, 0, 10));
        }
        if (attrs != null) {
            Iterator<String> it = attrs.keys();
            while (it.hasNext()) {
                final String key = it.next();
                final int initial = Math.max(0, Math.min(90, attrs.optInt(key)));
                coachKeys.add(key);
                LinearLayout r = ui.vbox();
                LinearLayout top = ui.hbox();
                top.setGravity(Gravity.CENTER_VERTICAL);
                top.addView(ui.text(GameLabels.coachAttrLabel(key), 14, ui.TEXT, true),
                        new LinearLayout.LayoutParams(0, -2, 1f));
                final TextView value = ui.num(String.valueOf(initial), 23,
                        initial >= 70 ? KxUi.GOLD : ui.TEXT);
                top.addView(value);
                r.addView(top);
                SeekBar bar = new SeekBar(a);
                bar.setMax(90);
                bar.setProgress(initial);
                bar.setEnabled(coachEditAllowed);
                if (!coachEditAllowed) bar.setAlpha(0.48f);
                bar.setContentDescription(GameLabels.coachAttrLabel(key));
                bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                    @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                        value.setText(String.valueOf(progress));
                        value.setTextColor(progress >= 70 ? KxUi.GOLD : ui.TEXT);
                        int total = 0;
                        for (SeekBar current : coachBars) total += current.getProgress();
                        if (!coachBars.isEmpty()) overall.setText(String.valueOf(Math.round(total / (float) coachBars.size())));
                    }
                    @Override public void onStartTrackingTouch(SeekBar seekBar) { }
                    @Override public void onStopTrackingTouch(SeekBar seekBar) { }
                });
                coachBars.add(bar);
                r.addView(bar, ui.margins(0, 2, 0, 0));
                ab.addView(r, ui.margins(0, 2, 0, 10));
            }
        }
        android.widget.Button save = ui.accentButton("Simpan kemampuan");
        save.setOnClickListener(v -> {
            if (!host.offlineCareerActive()) {
                toast("Pengeditan pelatih hanya tersedia pada karier Offline");
                return;
            }
            if (!VipStatus.require(a, NativeVipAccessPolicy.Feature.ADVANCED_CLUB_EDITOR)) return;
            try {
                NativeCareerRepository current = repo;
                for (int i = 0; i < coachKeys.size(); i++)
                    current.setCoachAttribute(coachKeys.get(i), coachBars.get(i).getProgress());
                toast("Kemampuan pelatih disimpan");
                shell.refresh();
            } catch (Exception failure) {
                toast("Gagal menyimpan pelatih: " + failure.getMessage());
            }
        });
        ab.addView(save, ui.margins(0, 8, 0, 0));
        android.widget.Button maximize = ui.button("Maksimalkan semua (90)", false);
        maximize.setOnClickListener(v -> {
            if (!host.offlineCareerActive()) {
                toast("Pengeditan pelatih hanya tersedia pada karier Offline");
                return;
            }
            if (!VipStatus.require(a, NativeVipAccessPolicy.Feature.ADVANCED_CLUB_EDITOR)) return;
            try {
                repo.maxCoach();
                toast("Semua kemampuan pelatih menjadi 90");
                shell.refresh();
            } catch (Exception failure) {
                toast("Gagal memaksimalkan pelatih: " + failure.getMessage());
            }
        });
        ab.addView(maximize, ui.margins(0, 8, 0, 0));
        android.widget.Button edit = ui.button("Edit nama & data lengkap", false);
        edit.setOnClickListener(v -> host.career().showCoach());
        ab.addView(edit, ui.margins(0, 8, 0, 0));
        p.addView(ui.columns(land, new float[]{1f, 1.1f}, card, ab));
        return wrap(p);
    }

    private View walletView() throws JSONException {
        LinearLayout p = newPage();
        addPageIntro(p, "PELATIH / DOMPET", "Dompet pelatih",
                "Saldo pribadi, gaji manajer, dan riwayat pembayaran yang tersimpan.",
                "Karier aktif");
        JSONObject c = repo.coach();
        JSONObject w = c.optJSONObject("wallet");
        JSONObject emp = c.optJSONObject("employment");
        LinearLayout left = ui.section("SALDO TERSEDIA", "Uang virtual dalam game");
        left.addView(ui.num(KxUi.money(repo.walletBalance()), land ? 40 : 34, ui.TEXT));
        if (emp != null) {
            left.addView(kv("Gaji kontrak / minggu", KxUi.money(emp.optDouble("weekly_wage_eur"))));
            left.addView(kv("Dibayar sampai", emp.optString("paid_through", "-")));
        }
        if (w != null) left.addView(kv("Total gaji diterima", KxUi.money(w.optDouble("salary_total_eur"))));
        android.widget.Button edit = ui.accentButton("Ubah saldo");
        edit.setOnClickListener(v -> shell.open("finance", "Dana"));
        left.addView(edit, ui.margins(0, 12, 0, 0));
        LinearLayout hist = ui.section("RIWAYAT TRANSAKSI", null);
        JSONArray ledger = w == null ? null : w.optJSONArray("ledger");
        if (ledger == null || ledger.length() == 0) hist.addView(ui.text("Belum ada transaksi.", 12, ui.MUTED, false));
        else for (int i = ledger.length() - 1; i >= Math.max(0, ledger.length() - 30); i--) {
            JSONObject e = ledger.optJSONObject(i);
            if (e == null) continue;
            LinearLayout r = ui.hbox();
            r.setPadding(0, ui.dp(8), 0, ui.dp(8));
            LinearLayout l = ui.vbox();
            l.addView(ui.text("salary".equals(e.optString("kind")) ? "Gaji manajer" : e.optString("kind"), 14, ui.TEXT, true));
            l.addView(ui.text(e.optString("date"), 11, ui.MUTED, false));
            r.addView(l, new LinearLayout.LayoutParams(0, -2, 1f));
            LinearLayout rr = ui.vbox();
            rr.setGravity(Gravity.END);
            double amt = e.optDouble("amount_eur", 0);
            rr.addView(ui.num((amt >= 0 ? "+" : "") + KxUi.money(amt), 15, amt >= 0 ? KxUi.GREEN : KxUi.RED));
            rr.addView(ui.text("Saldo " + KxUi.money(e.optDouble("balance_eur")), 11, ui.MUTED, false));
            r.addView(rr);
            hist.addView(r);
            hist.addView(ui.divider());
        }
        p.addView(ui.columns(land, new float[]{1f, 1.3f}, left, hist));
        return wrap(p);
    }

    // =================================================================== EDITOR

    private View quickActions() {
        LinearLayout p = newPage();
        addPageIntro(p, "EDITOR / AKSI CEPAT", "Tindakan karier",
                "Operasi massal dibatasi sesuai izin, mode Offline, dan status save.",
                "Karier aktif");
        boolean vip = VipStatus.active(a);
        LinearLayout box = ui.section("AKSI CEPAT SEMUA PEMAIN", vip ? "VIP aktif" : "Khusus VIP");
        String[][] items = {
                {"heal", "Pulihkan semua pemain", "Hapus cedera dan kelelahan"},
                {"boost", "Naikkan kemampuan semua", "Atribut #14–40 ke nilai minimal"},
                {"capa", "Set CA/PA semua pemain", "Rentang 180–1000"},
                {"contract", "Perpanjang semua kontrak", "Set musim akhir kontrak"},
                {"age", "Ubah umur semua pemain", "16–40 tahun"}};
        for (String[] it : items) {
            LinearLayout r = ui.hbox();
            r.setBackground(ui.rect(ui.PANEL2, 12, ui.LINE));
            r.setPadding(ui.dp(14), ui.dp(12), ui.dp(10), ui.dp(12));
            LinearLayout t = ui.vbox();
            t.addView(ui.text(it[1], 14.5f, ui.TEXT, true));
            t.addView(ui.text(it[2], 11.5f, ui.MUTED, false), ui.margins(0, 3, 0, 0));
            r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            android.widget.Button go = ui.button("Jalankan", true);
            go.setOnClickListener(v -> {
                if (!VipStatus.require(a, NativeVipAccessPolicy.Feature.ADVANCED_PLAYER_EDITOR)) return;
                host.career().quickAction(it[0]);
            });
            r.addView(go);
            box.addView(r, ui.margins(0, 0, 0, 8));
        }
        LinearLayout money = ui.section("DANA CEPAT", vip ? "VIP aktif" : "Khusus VIP");
        money.addView(ui.num(KxUi.money(safeBudget()), 30, KxUi.GOLD));
        money.addView(ui.text("Dana klub", 12, ui.MUTED, false), ui.margins(0, 2, 0, 10));
        LinearLayout mr = ui.hbox();
        android.widget.Button b1 = ui.button("+€1.000M", false);
        b1.setOnClickListener(v -> {
            if (!VipStatus.require(a, NativeVipAccessPolicy.Feature.ADVANCED_CLUB_EDITOR)) return;
            host.career().quickAction("budget1");
        });
        android.widget.Button b2 = ui.button("+€10.000M", false);
        b2.setOnClickListener(v -> {
            if (!VipStatus.require(a, NativeVipAccessPolicy.Feature.ADVANCED_CLUB_EDITOR)) return;
            host.career().quickAction("budget10");
        });
        mr.addView(b1, ui.weight(1, 0));
        mr.addView(b2, ui.weight(1, 8));
        money.addView(mr);
        android.widget.Button w1 = ui.button("Saldo pelatih +€1.000M", false);
        w1.setOnClickListener(v -> {
            if (!VipStatus.require(a, NativeVipAccessPolicy.Feature.ADVANCED_CLUB_EDITOR)) return;
            host.career().quickAction("wallet1");
        });
        money.addView(w1, ui.margins(0, 8, 0, 0));
        android.widget.Button exact = ui.accentButton("Atur nilai pasti…");
        exact.setOnClickListener(v -> shell.open("finance", "Dana"));
        money.addView(exact, ui.margins(0, 8, 0, 0));
        p.addView(ui.columns(land, new float[]{1.4f, 1f}, box, money));
        return wrap(p);
    }

    private double safeBudget() {
        try { return repo.budget(); } catch (JSONException e) { return 0; }
    }

    // =================================================================== PENGATURAN

    private static final class SaveFolderItem {
        final android.net.Uri uri; final String name, sizeLabel;
        SaveFolderItem(android.net.Uri u, String n, String z) { uri=u; name=n; sizeLabel=z; }
    }
    private String saveFolderLabel(android.net.Uri tree) {
        android.database.Cursor c = null;
        try {
            String id = android.provider.DocumentsContract.getTreeDocumentId(tree);
            android.net.Uri doc = android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, id);
            c = a.getContentResolver().query(doc, new String[]{android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null);
            return c != null && c.moveToFirst() ? c.getString(0) : "Folder pilihan";
        } catch (Exception ignored) { return "Folder pilihan"; } finally { if (c != null) c.close(); }
    }
    private java.util.List<SaveFolderItem> listSaveFolder(android.net.Uri tree) {
        java.util.ArrayList<SaveFolderItem> out = new java.util.ArrayList<>();
        android.database.Cursor c = null;
        try {
            String id = android.provider.DocumentsContract.getTreeDocumentId(tree);
            android.net.Uri children = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(tree, id);
            String[] cols = {android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID, android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME, android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE, android.provider.DocumentsContract.Document.COLUMN_SIZE};
            c = a.getContentResolver().query(children, cols, null, null, android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME + " ASC");
            while (c != null && c.moveToNext()) {
                String name = c.getString(1), mime = c.getString(2);
                if (name == null || !name.toLowerCase(java.util.Locale.ROOT).endsWith(".xsave") || android.provider.DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) continue;
                String childId = c.getString(0); long size = c.isNull(3) ? -1L : c.getLong(3);
                String label = size < 0 ? "File .Xsave" : size < 1024 ? size + " B" : String.format(java.util.Locale.ROOT, "%.1f MB", size / 1048576.0);
                out.add(new SaveFolderItem(android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, childId), name, label));
            }
        } catch (Exception ignored) { } finally { if (c != null) c.close(); }
        return out;
    }
    private View saveManager() {
        LinearLayout p = newPage();
        SaveFileCodec.SaveDocument d = host.save();
        addPageIntro(p, "PENGATURAN / SAVE", "Save & Cadangan",
                "Buka, impor, ekspor, dan pulihkan karier .Xsave. File asli tetap aman saat ekspor.",
                d == null ? "Belum ada save" : d.hasUnexportedChanges() ? "Ada perubahan" : "Save siap");
        LinearLayout box = ui.section("SAVE MANAGER", null);
        if (d == null) {
            box.addView(ui.num("Belum ada save", 24, ui.TEXT));
            box.addView(ui.text("Impor file .Xsave untuk mulai.", 12, ui.MUTED, false), ui.margins(0, 4, 0, 12));
        } else {
            try {
                LinearLayout r = ui.hbox();
                r.addView(crest(sd.myTeam(), 54));
                LinearLayout t = ui.vbox();
                t.setPadding(ui.dp(12), 0, 0, 0);
                t.addView(ui.text(sd.clubName(sd.myTeam()), 18, ui.TEXT, true));
                t.addView(ui.text(sd.myLeagueName() + " · Musim " + sd.season() + " · Pekan " + repo.summary().optInt("round") + " / " + sd.rounds() + " · " + sd.date(), 12, ui.MUTED, false), ui.margins(0, 3, 0, 0));
                r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
                box.addView(r);
                box.addView(ui.chip(d.hasUnexportedChanges() ? "Ada perubahan yang belum diekspor" : "Tidak ada perubahan baru", d.hasUnexportedChanges() ? KxUi.INK : ui.TEXT, d.hasUnexportedChanges() ? KxUi.YELLOW : ui.PANEL2), ui.margins(0, 12, 0, 12));
                if (SaveIntegrity.isMarked(d.getData())) {
                    box.addView(ui.text("Tidak layak mode kompetitif/online.", 11.5f, ui.MUTED, false), ui.margins(0, 0, 0, 12));
                }
            } catch (Exception ignored) { }
        }
        LinearLayout folderBox = ui.section("SAVE DI FOLDER", "Akses cepat file .Xsave di folder pilihan");
        String folderText = a.getSharedPreferences("kx_save_folder", Context.MODE_PRIVATE).getString("tree_uri", "");
        android.net.Uri treeUri = null;
        try { if (!folderText.isEmpty()) treeUri = android.net.Uri.parse(folderText); } catch (RuntimeException ignored) { }
        android.widget.Button chooseFolder = ui.button(treeUri == null ? "Pilih folder simpan" : "Ganti folder simpan", false);
        chooseFolder.setOnClickListener(v -> host.pickSaveFolder());
        folderBox.addView(chooseFolder, ui.match());
        if (treeUri != null) {
            folderBox.addView(ui.text("Folder: " + saveFolderLabel(treeUri), 11.5f, ui.MUTED, false), ui.margins(0, 6, 0, 4));
            java.util.List<SaveFolderItem> entries = listSaveFolder(treeUri);
            if (entries.isEmpty()) folderBox.addView(ui.text("Belum ada file .Xsave di folder ini.", 12, ui.MUTED, false));
            for (SaveFolderItem entry : entries) {
                LinearLayout row = ui.hbox(); row.setGravity(Gravity.CENTER_VERTICAL);
                LinearLayout meta = ui.vbox();
                meta.addView(ui.text(entry.name, 12.5f, ui.TEXT, true));
                meta.addView(ui.text(entry.sizeLabel, 10.5f, ui.MUTED, false));
                row.addView(meta, new LinearLayout.LayoutParams(0, -2, 1f));
                android.widget.Button load = ui.button("Buka", false);
                load.setOnClickListener(v -> host.openSaveUri(entry.uri));
                row.addView(load); folderBox.addView(row, ui.margins(0, 5, 0, 0));
            }
        } else folderBox.addView(ui.text("Pilih folder agar file save mudah ditemukan seperti di index.", 11.5f, ui.MUTED, false), ui.margins(0, 6, 0, 0));
        box.addView(folderBox, ui.margins(0, 0, 0, 12));
        android.widget.Button open = ui.button("Buka / impor save", true);
        open.setOnClickListener(v -> host.openSave());
        box.addView(open, ui.match());
        android.widget.Button export = ui.accentButton("Ekspor save (.Xsave tanpa password)");
        export.setOnClickListener(v -> host.exportSave());
        box.addView(export, ui.margins(0, 8, 0, 0));
        android.widget.Button cloudUpload = ui.button("Cadangkan ke Cloud", false);
        cloudUpload.setOnClickListener(v -> uploadCloudSave());
        box.addView(cloudUpload, ui.margins(0, 8, 0, 0));
        android.widget.Button cloudRestore = ui.button("Pulihkan dari Cloud", false);
        cloudRestore.setOnClickListener(v -> restoreCloudSave());
        box.addView(cloudRestore, ui.margins(0, 8, 0, 0));
        android.widget.Button cloudHistory = ui.button("Riwayat versi Cloud", false);
        cloudHistory.setOnClickListener(v -> showCloudRevisionHistory());
        box.addView(cloudHistory, ui.margins(0, 8, 0, 0));
        android.widget.Button cloudUsage = ui.button("Penggunaan penyimpanan Cloud", false);
        cloudUsage.setOnClickListener(v -> showCloudStorageUsage());
        box.addView(cloudUsage, ui.margins(0, 8, 0, 0));
        android.widget.Button restore = ui.button("Pulihkan cadangan otomatis terakhir", false);
        restore.setOnClickListener(v -> host.career().restoreBackup());
        box.addView(restore, ui.margins(0, 8, 0, 0));
        LinearLayout info = ui.section("CATATAN", null);
        info.addView(ui.text("Ekspor membuat file baru. File asli tidak diubah.", 12.5f, ui.MUTED, false));
        p.addView(ui.columns(land, new float[]{1.3f, 1f}, box, info));
        return wrap(p);
    }

    private String cloudRevisionKey(String accountId) {
        return "revision.career_main." + accountId;
    }

    private static byte[] snapshotBytes(String snapshotJson, NativeCloudSaveApiClient signingClient) throws Exception {
        if (signingClient == null) throw new IllegalArgumentException("Cloud signing client tidak tersedia");
        SaveFileCodec.SaveDocument frozen = SaveFileCodec.read(
                new java.io.ByteArrayInputStream(snapshotJson.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        // Cloud hanya menerima schema-2 .Xsave dengan tanda tangan Ed25519 resmi.
        // Jangan unggah gzip schema-1 hasil autosave secara langsung.
        byte[] unsigned = SaveFileCodec.toUnsignedGzipBytes(frozen);
        return signingClient.signXsave(unsigned);
    }

    private static String sha256Hex(byte[] bytes) throws Exception {
        byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(bytes);
        StringBuilder out = new StringBuilder(digest.length * 2);
        for (byte value : digest) out.append(String.format(java.util.Locale.ROOT, "%02x", value & 255));
        return out.toString();
    }

    private void uploadCloudSave() {
        SaveFileCodec.SaveDocument document = host.save();
        if (document == null) { Toast.makeText(a, "Belum ada save untuk dicadangkan.", Toast.LENGTH_SHORT).show(); return; }
        final int snapshotChange = document.changeCount();
        final String snapshotJson;
        try {
            snapshotJson = document.autosaveJsonSnapshot();
        } catch (Exception failure) {
            Toast.makeText(a, "Snapshot save tidak dapat dibuat.", Toast.LENGTH_LONG).show();
            return;
        }
        final String accountAtStart = host.cloudAccountId();
        if (accountAtStart == null || accountAtStart.trim().isEmpty()) {
            Toast.makeText(a, "Login akun diperlukan untuk Cloud.", Toast.LENGTH_LONG).show();
            return;
        }
        Toast.makeText(a, "Memeriksa revisi Cloud…", Toast.LENGTH_SHORT).show();
        leagueExecutor.execute(() -> {
            try {
                String token = host.prepareCloudAccessToken();
                NativeCloudSaveCoordinator.SessionSnapshot session = host.captureCloudSession();
                if (token == null || session == null || !accountAtStart.equals(session.accountId)
                        || !token.equals(session.credential) || !host.isCloudSessionCurrent(session))
                    throw new IllegalStateException("Sesi akun berubah. Ulangi sinkronisasi.");
                NativeCloudSaveApiClient api = host.cloudSaveApi(session.credential);
                if (api == null) throw new IllegalStateException("Cloud belum dikonfigurasi.");
                JSONArray saves = api.list();
                long cloudRevision = 0;
                for (int i = 0; i < saves.length(); i++) {
                    JSONObject item = saves.optJSONObject(i);
                    if (item != null && "career_main".equals(item.optString("slot_id"))) {
                        cloudRevision = item.optLong("revision", 0); break;
                    }
                }
                android.content.SharedPreferences prefs = a.getSharedPreferences("kx_cloud_sync", 0);
                final String revisionKey = cloudRevisionKey(accountAtStart);
                final String pendingHashKey = "pending.sha256.career_main." + accountAtStart;
                final String pendingBaseKey = "pending.base.career_main." + accountAtStart;
                long knownRevision = prefs.getLong(revisionKey, -1L);
                String pendingHash = prefs.getString(pendingHashKey, null);
                if (pendingHash != null) {
                    long pendingBase = prefs.getLong(pendingBaseKey, -1L);
                    String cloudHash = "";
                    for (int i = 0; i < saves.length(); i++) {
                        JSONObject item = saves.optJSONObject(i);
                        if (item != null && "career_main".equals(item.optString("slot_id"))) {
                            cloudHash = item.optString("sha256", ""); break;
                        }
                    }
                    CloudUploadRecoveryPolicy.Decision recovery =
                            CloudUploadRecoveryPolicy.evaluate(pendingBase, pendingHash, cloudRevision, cloudHash);
                    if (recovery == CloudUploadRecoveryPolicy.Decision.CONFLICT) {
                        throw new CloudRevisionConflict("Upload sebelumnya belum dapat dipastikan. Cloud berubah di perangkat lain; save lokal dan jurnal pemulihan tetap dipertahankan.");
                    }
                    if (recovery == CloudUploadRecoveryPolicy.Decision.COMMITTED) {
                        if (!prefs.edit().putLong(revisionKey, cloudRevision)
                                .remove(pendingHashKey).remove(pendingBaseKey).commit())
                            throw new IllegalStateException("Status pemulihan Cloud gagal disimpan di perangkat.");
                        knownRevision = cloudRevision;
                        final long recoveredRevision = cloudRevision;
                        leagueMain.post(() -> Toast.makeText(a,
                                "Upload sebelumnya ternyata sudah tersimpan · revisi " + recoveredRevision
                                        + ". Tekan Cadangkan ke Cloud lagi untuk mengirim perubahan lokal terbaru.",
                                Toast.LENGTH_LONG).show());
                        return;
                    } else {
                        if (!prefs.edit().remove(pendingHashKey).remove(pendingBaseKey).commit())
                            throw new IllegalStateException("Jurnal upload lama gagal dibersihkan.");
                    }
                }
                if (CloudRevisionPolicy.evaluate(knownRevision, cloudRevision)
                        != CloudRevisionPolicy.Decision.ALLOW_UPLOAD) {
                    throw new CloudRevisionConflict("Cloud memiliki revisi " + cloudRevision
                            + ", sedangkan perangkat ini terakhir mengenali " + knownRevision
                            + ". Pulihkan atau tinjau versi Cloud sebelum mengunggah.");
                }
                if (!host.isCloudSessionCurrent(session))
                    throw new IllegalStateException("Sesi akun berubah sebelum upload.");
                if (!host.isCurrentSave(document, snapshotChange))
                    throw new LocalCloudSaveChanged("Save lokal berubah sebelum upload; snapshot lama tidak dikirim.");
                byte[] bytes = snapshotBytes(snapshotJson, api);
                String payloadHash = sha256Hex(bytes);
                // Durable write-ahead journal: survives force-stop, process death and lost HTTP responses.
                if (!prefs.edit().putLong(pendingBaseKey, cloudRevision)
                        .putString(pendingHashKey, payloadHash).commit())
                    throw new IllegalStateException("Jurnal upload Cloud gagal disimpan; upload dibatalkan.");
                JSONObject result = api.upload("career_main", cloudRevision, bytes);
                long newRevision = result.optLong("revision", -1L);
                String serverHash = result.optString("sha256", "");
                if (newRevision != cloudRevision + 1 || !payloadHash.equals(serverHash))
                    throw new IllegalStateException("Respons upload Cloud tidak cocok dengan snapshot yang dikirim.");
                if (!host.isCloudSessionCurrent(session))
                    throw new IllegalStateException("Upload selesai untuk sesi sebelumnya; sesi sekarang sudah berubah.");
                if (!prefs.edit().putLong(revisionKey, newRevision)
                        .remove(pendingHashKey).remove(pendingBaseKey).commit())
                    throw new IllegalStateException("Upload berhasil, tetapi jurnal belum dapat diselesaikan. Pemulihan otomatis akan memeriksa Cloud.");
                leagueMain.post(() -> {
                    boolean localChanged = !host.isCurrentSave(document, snapshotChange);
                    Toast.makeText(a, localChanged
                            ? "Snapshot lama tersimpan di Cloud · revisi " + newRevision
                                + ". Ada perubahan lokal baru yang belum dicadangkan."
                            : "Cloud save tersimpan · revisi " + newRevision, Toast.LENGTH_LONG).show();
                });
            } catch (CloudRevisionConflict conflict) {
                leagueMain.post(() -> showCloudConflictReview(accountAtStart, conflict.getMessage()));
            } catch (LocalCloudSaveChanged changed) {
                leagueMain.post(() -> Toast.makeText(a, changed.getMessage(), Toast.LENGTH_LONG).show());
            } catch (NativeCloudSaveApiClient.CloudSaveApiException conflict) {
                if (conflict.httpStatus == 409) {
                    android.content.SharedPreferences prefs = a.getSharedPreferences("kx_cloud_sync", 0);
                    String account = accountAtStart;
                    prefs.edit().remove("pending.sha256.career_main." + account)
                            .remove("pending.base.career_main." + account).commit();
                }
                if (conflict.httpStatus == 409) {
                    leagueMain.post(() -> showCloudConflictReview(accountAtStart,
                            "Cloud berubah di perangkat lain. Save lokal tidak diubah."));
                } else {
                    leagueMain.post(() -> Toast.makeText(a, "Gagal mengunggah: " + conflict.errorCode
                            + ". Status upload akan diperiksa otomatis pada percobaan berikutnya.",
                            Toast.LENGTH_LONG).show());
                }
            } catch (Exception failure) {
                leagueMain.post(() -> Toast.makeText(a, "Gagal mengunggah: " + failure.getMessage(), Toast.LENGTH_LONG).show());
            }
        });
    }

    private static final class CloudRevisionConflict extends Exception {
        CloudRevisionConflict(String message) { super(message); }
    }
    private static final class LocalCloudSaveChanged extends Exception {
        LocalCloudSaveChanged(String message) { super(message); }
    }

    /**
     * Read-only conflict review. It never writes or replaces the local save; the user must
     * explicitly choose the existing, separately confirmed Cloud restore action.
     */
    private void showCloudConflictReview(String accountId, String reason) {
        final NativeCloudSaveCoordinator.SessionSnapshot session = host.captureCloudSession();
        if (session == null || accountId == null || !accountId.equals(session.accountId)
                || !host.isCloudSessionCurrent(session)) {
            Toast.makeText(a, "Konflik Cloud terdeteksi. Sesi berubah; save lokal tetap aman. Login ulang untuk meninjau versi Cloud.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        leagueExecutor.execute(() -> {
            try {
                NativeCloudSaveApiClient api = host.cloudSaveApi(session.credential);
                if (api == null) throw new IllegalStateException("Cloud belum dikonfigurasi.");
                JSONArray saves = api.list();
                JSONObject cloud = null;
                for (int i = 0; i < saves.length(); i++) {
                    JSONObject item = saves.optJSONObject(i);
                    if (item != null && "career_main".equals(item.optString("slot_id"))) {
                        cloud = item;
                        break;
                    }
                }
                final JSONObject latest = cloud;
                leagueMain.post(() -> {
                    if (!host.isCloudSessionCurrent(session)) {
                        Toast.makeText(a, "Sesi akun berubah. Save lokal tetap aman; ulangi peninjauan setelah login.",
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    if (latest == null) {
                        Toast.makeText(a, reason + " Slot Cloud tidak ditemukan. Save lokal tetap dipertahankan.",
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    long cloudRevision = latest.optLong("revision", -1L);
                    long bytes = latest.optLong("bytes", -1L);
                    String updated = latest.optString("updated_at", "waktu tidak tersedia");
                    long localBaseline = a.getSharedPreferences("kx_cloud_sync", 0)
                            .getLong(cloudRevisionKey(accountId), -1L);
                    String detail = reason + "\n\n"
                            + "VERSI LOKAL\n"
                            + "Baseline terakhir dikenal: " + (localBaseline < 0 ? "belum ada" : "revisi " + localBaseline)
                            + "\nSave lokal tidak diubah.\n\n"
                            + "VERSI CLOUD TERBARU\n"
                            + "Revisi: " + cloudRevision
                            + "\nDiperbarui: " + updated
                            + "\nUkuran: " + (bytes < 0 ? "tidak tersedia" : bytes + " byte")
                            + "\n\nPulihkan Cloud hanya jika Anda memang ingin mengganti save aktif dengan versi tersebut.";
                    new AlertDialog.Builder(a).setTitle("Tinjau konflik Cloud")
                            .setMessage(detail)
                            .setNegativeButton("Pertahankan lokal", (d, w) ->
                                    Toast.makeText(a, "Save lokal dipertahankan. Tidak ada upload otomatis.",
                                            Toast.LENGTH_LONG).show())
                            .setPositiveButton("Pulihkan Cloud", (d, w) -> restoreCloudSave())
                            .setOnCancelListener(d -> { })
                            .show();
                });
            } catch (Exception failure) {
                leagueMain.post(() -> Toast.makeText(a,
                        "Konflik terdeteksi, tetapi metadata Cloud belum dapat dibaca: "
                                + failure.getMessage() + ". Save lokal tetap aman.",
                        Toast.LENGTH_LONG).show());
            }
        });
    }


    private void showCloudStorageUsage() {
        final String accountId = host.cloudAccountId();
        final NativeCloudSaveCoordinator.SessionSnapshot session = host.captureCloudSession();
        if (accountId == null || accountId.trim().isEmpty() || session == null
                || !accountId.equals(session.accountId) || !host.isCloudSessionCurrent(session)) {
            Toast.makeText(a, "Login akun diperlukan untuk melihat penggunaan Cloud.", Toast.LENGTH_LONG).show();
            return;
        }
        Toast.makeText(a, "Memeriksa penggunaan penyimpanan Cloud…", Toast.LENGTH_SHORT).show();
        leagueExecutor.execute(() -> {
            try {
                NativeCloudSaveApiClient api = host.cloudSaveApi(session.credential);
                if (api == null) throw new IllegalStateException("Cloud belum dikonfigurasi.");
                JSONObject usage = api.storageUsage();
                long total = Math.max(0L, usage.optLong("total_bytes", 0L));
                long count = Math.max(0L, usage.optLong("revision_count", 0L));
                long slots = Math.max(0L, usage.optLong("slot_count", 0L));
                long largest = Math.max(0L, usage.optLong("largest_save_bytes", 0L));
                long maxSave = Math.max(1L, usage.optLong("max_save_bytes", NativeCloudSaveApiClient.MAX_SAVE_BYTES));
                String detail = "TOTAL PENYIMPANAN CLOUD\n" + String.format(Locale.US, "%.2f MB", total / 1048576d)
                        + "\nJumlah revisi: " + count + "\nSlot karier: " + slots
                        + "\nSave terbesar: " + String.format(Locale.US, "%.2f MB", largest / 1048576d)
                        + "\nBatas per file: " + String.format(Locale.US, "%.2f MB", maxSave / 1048576d)
                        + "\n\nSemua revisi tetap disimpan. Tidak ada penghapusan otomatis.";
                leagueMain.post(() -> {
                    if (!host.isCloudSessionCurrent(session)) {
                        Toast.makeText(a, "Sesi akun berubah. Data penggunaan tidak ditampilkan.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    new AlertDialog.Builder(a).setTitle("Penggunaan penyimpanan Cloud")
                            .setMessage(detail).setPositiveButton("Tutup", null).show();
                });
            } catch (Exception failure) {
                leagueMain.post(() -> Toast.makeText(a, "Penggunaan Cloud gagal dibaca: "
                        + failure.getMessage(), Toast.LENGTH_LONG).show());
            }
        });
    }

    private void showCloudRevisionHistory() {
        showCloudRevisionHistory(0L);
    }

    private void showCloudRevisionHistory(long beforeRevision) {
        final String accountId = host.cloudAccountId();
        final NativeCloudSaveCoordinator.SessionSnapshot session = host.captureCloudSession();
        if (accountId == null || accountId.trim().isEmpty() || session == null
                || !accountId.equals(session.accountId) || !host.isCloudSessionCurrent(session)) {
            Toast.makeText(a, "Login akun diperlukan untuk melihat riwayat Cloud.", Toast.LENGTH_LONG).show();
            return;
        }
        Toast.makeText(a, "Memuat riwayat versi Cloud…", Toast.LENGTH_SHORT).show();
        leagueExecutor.execute(() -> {
            try {
                NativeCloudSaveApiClient api = host.cloudSaveApi(session.credential);
                if (api == null) throw new IllegalStateException("Cloud belum dikonfigurasi.");
                NativeCloudSaveApiClient.RevisionPage revisionPage =
                        api.listRevisionPage("career_main", beforeRevision);
                JSONArray revisions = revisionPage.revisions;
                final long nextBeforeRevision = revisionPage.nextBeforeRevision;
                java.util.ArrayList<String> labels = new java.util.ArrayList<>();
                java.util.ArrayList<Long> ids = new java.util.ArrayList<>();
                for (int i = 0; i < revisions.length(); i++) {
                    JSONObject item = revisions.optJSONObject(i);
                    if (item == null) continue;
                    long revision = item.optLong("revision", -1L);
                    if (revision < 1) continue;
                    String date = item.optString("updated_at", "waktu tidak tersedia");
                    long bytes = item.optLong("bytes", -1L);
                    boolean newestValidRevision = beforeRevision == 0L && ids.isEmpty();
                    labels.add("Revisi " + revision + " · " + date + "\n"
                            + (bytes < 0 ? "Ukuran tidak tersedia" : bytes + " byte")
                            + (newestValidRevision ? " · TERBARU" : ""));
                    ids.add(revision);
                }
                if (revisionPage.hasMore && nextBeforeRevision > 0 && !ids.isEmpty()) {
                    labels.add("Muat 50 versi lebih lama…");
                    ids.add(-1L);
                }
                leagueMain.post(() -> {
                    if (!host.isCloudSessionCurrent(session)) {
                        Toast.makeText(a, "Sesi akun berubah. Riwayat tidak dibuka.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    if (ids.isEmpty()) {
                        new AlertDialog.Builder(a).setTitle("Riwayat Cloud")
                                .setMessage((beforeRevision > 0 ? "Tidak ada versi yang lebih lama." : "Belum ada riwayat versi untuk slot karier ini."))
                                .setPositiveButton("Tutup", null).show();
                        return;
                    }
                    new AlertDialog.Builder(a).setTitle("Riwayat versi Cloud")
                            .setItems(labels.toArray(new String[0]), (dialog, which) -> {
                                long selected = ids.get(which);
                                if (selected == -1L) {
                                    showCloudRevisionHistory(nextBeforeRevision);
                                    return;
                                }
                                new AlertDialog.Builder(a).setTitle("Pulihkan revisi " + selected + "?")
                                        .setMessage("Versi ini akan dipasang sebagai save lokal setelah pemeriksaan keamanan. Riwayat dan versi Cloud terbaru tidak diubah. Jika memilih versi lama, upload berikutnya akan mendeteksi konflik dengan versi Cloud terbaru; tidak ada penimpaan otomatis.")
                                        .setNegativeButton("Batal", null)
                                        .setPositiveButton("Lanjutkan", (d, w) -> restoreCloudSave(selected))
                                        .show();
                            }).setNegativeButton("Tutup", null).show();
                });
            } catch (Exception failure) {
                leagueMain.post(() -> Toast.makeText(a, "Riwayat Cloud gagal dimuat: "
                        + failure.getMessage(), Toast.LENGTH_LONG).show());
            }
        });
    }

    private void restoreCloudSave() {
        restoreCloudSave(-1L);
    }

    private void restoreCloudSave(long selectedRevision) {
        final SaveFileCodec.SaveDocument documentAtStart = host.save();
        final int changeAtStart = documentAtStart == null ? -1 : documentAtStart.changeCount();
        final String accountAtStart = host.cloudAccountId();
        if (accountAtStart == null || accountAtStart.trim().isEmpty()) {
            Toast.makeText(a, "Login akun diperlukan untuk Cloud.", Toast.LENGTH_LONG).show();
            return;
        }
        new AlertDialog.Builder(a).setTitle(selectedRevision > 0
                        ? "Pulihkan revisi Cloud " + selectedRevision : "Pulihkan save Cloud")
                .setMessage("Save aktif hanya akan diganti jika tidak berubah selama proses unduhan dan akun masih sama. Versi lokal tidak akan ditimpa bila ada perubahan baru.")
                .setNegativeButton("Batal", null)
                .setPositiveButton("Pulihkan", (dialog, which) -> {
                    leagueExecutor.execute(() -> {
                        try {
                            String token = host.prepareCloudAccessToken();
                            NativeCloudSaveCoordinator.SessionSnapshot session = host.captureCloudSession();
                            if (token == null || session == null || !accountAtStart.equals(session.accountId)
                                    || !token.equals(session.credential) || !host.isCloudSessionCurrent(session))
                                throw new IllegalStateException("Sesi akun berubah. Pemulihan dibatalkan.");
                            NativeCloudSaveApiClient api = host.cloudSaveApi(session.credential);
                            if (api == null) throw new IllegalStateException("Cloud belum dikonfigurasi.");
                            NativeCloudSaveApiClient.Download download = selectedRevision > 0
                                    ? api.downloadRevision("career_main", selectedRevision)
                                    : api.download("career_main");
                            SaveFileCodec.SaveDocument restored = SaveFileCodec.readXsave(
                                    new java.io.ByteArrayInputStream(download.bytes));
                            restored.markDirty();
                            if (!host.isCloudSessionCurrent(session))
                                throw new IllegalStateException("Sesi akun berubah setelah download.");
                            if (!host.isCurrentSave(documentAtStart, changeAtStart))
                                throw new IllegalStateException("Save lokal berubah selama download; versi Cloud tidak dipasang.");
                            if (!host.stageCloudRestore(restored, accountAtStart, download.revision))
                                throw new IllegalStateException("Jurnal pemulihan terenkripsi gagal dibuat; save aktif tidak diubah.");
                            leagueMain.post(() -> {
                                if (!host.isCloudSessionCurrent(session)) {
                                    host.clearCloudRestoreStage();
                                    Toast.makeText(a, "Sesi akun berubah saat download. Save lokal tidak diubah.", Toast.LENGTH_LONG).show();
                                    return;
                                }
                                if (host.save() != documentAtStart
                                        || (documentAtStart != null && documentAtStart.changeCount() != changeAtStart)) {
                                    host.clearCloudRestoreStage();
                                    Toast.makeText(a, "Save lokal berubah selama download. Versi Cloud tidak dipasang agar perubahan terbaru aman.", Toast.LENGTH_LONG).show();
                                    return;
                                }
                                host.loadDocument(restored);
                                if (host.save() != restored) {
                                    Toast.makeText(a, "Save Cloud gagal dipasang. Salinan pemulihan terenkripsi tetap tersedia untuk dicoba lagi.", Toast.LENGTH_LONG).show();
                                    return;
                                }
                                Toast.makeText(a, "Save Cloud siap dipulihkan · revisi " + download.revision
                                        + ". Penyimpanan lokal akan dikonfirmasi setelah autosave selesai.", Toast.LENGTH_LONG).show();
                            });
                        } catch (Exception failure) {
                            leagueMain.post(() -> Toast.makeText(a, "Pemulihan dibatalkan: " + failure.getMessage(), Toast.LENGTH_LONG).show());
                        }
                    });
                }).show();
    }

    /** Tab Tampilan: kontrol Biasa/Transparan, transparansi, dan tingkat gelap seperti index. */
    private View displaySettings() {
        LinearLayout p = newPage();
        addPageIntro(p, "PENGATURAN / TAMPILAN", "Mode Tampilan",
                "Sesuaikan permukaan visual aplikasi, transparansi, dan tingkat gelap latar.",
                VipStatus.active(a) ? "Opsi VIP tersedia" : "Mode standar");
        p.addView(glassCard(), ui.margins(0, 0, 0, 12));
        return wrap(p);
    }

    /** Tab Tema: palet klub, aksen bebas, dan preset VIP dipisah dari pengaturan permukaan. */
    private View themeSettings() {
        LinearLayout p = newPage();
        addPageIntro(p, "PENGATURAN / TEMA", "Identitas Visual",
                "Atur aksen, palet, dan preset agar seluruh halaman tetap konsisten dengan identitas KeeyX.",
                VipStatus.active(a) ? "Kustomisasi VIP" : "Tema KeeyX");
        p.addView(themeCard(), ui.margins(0, 0, 0, 12));
        return wrap(p);
    }

    private View glassCard() {
        final android.content.SharedPreferences gp = a.getSharedPreferences(GameShell.PREFS, android.content.Context.MODE_PRIVATE);
        boolean on = gp.getBoolean("glass", false);
        LinearLayout c = ui.section("MODE TAMPILAN", null);
        if (!VipStatus.active(a)) {
            c.addView(ui.text("Mode transparan dan pengaturan wallpaper termasuk fitur VIP. Tema standar hitam-navy tetap aktif untuk KeeyX Free.", 12, ui.MUTED, false));
            android.widget.Button locked = ui.button("Buka fitur VIP", false);
            locked.setOnClickListener(v -> VipStatus.require(a, NativeVipAccessPolicy.Feature.THEME_CUSTOMIZATION));
            c.addView(locked, ui.margins(0, 8, 0, 0));
            return c;
        }
        c.addView(chipRow(new String[]{"Biasa", "Transparan"}, on ? "Transparan" : "Biasa", it -> {
            gp.edit().putBoolean("glass", "Transparan".equals(it)).apply();
            shell.refresh();
        }));
        c.addView(ui.text(on ? "Latar aplikasi tembus: wallpaper HP terlihat di belakang. Atur seberapa tembus dan gelapnya."
                : "Latar gelap solid seperti biasa.", 12, ui.MUTED, false), ui.margins(0, 8, 0, 0));
        if (on) {
            c.addView(glassSlider(gp, "glass_t", "Transparansi", 0, 85, 45), ui.margins(0, 10, 0, 0));
            c.addView(glassSlider(gp, "glass_d", "Gelap", 0, 90, 0));
        }
        return c;
    }

    private View glassSlider(final android.content.SharedPreferences gp, final String key, String label, final int min, final int max, int def) {
        LinearLayout c = ui.vbox();
        LinearLayout r = ui.hbox();
        r.addView(ui.text(label, 12.5f, ui.TEXT, false), new LinearLayout.LayoutParams(0, -2, 1f));
        final TextView val = ui.text(gp.getInt(key, def) + "%", 12.5f, ui.ACCENT, true);
        r.addView(val);
        c.addView(r);
        android.widget.SeekBar sb = new android.widget.SeekBar(a);
        // Semua slider mengikuti aksen tema klub/KeeyX, bukan biru bawaan Android.
        android.content.res.ColorStateList sliderAccent = android.content.res.ColorStateList.valueOf(ui.ACCENT);
        android.content.res.ColorStateList sliderTrack = android.content.res.ColorStateList.valueOf(ui.LINE);
        sb.setProgressTintList(sliderAccent);
        sb.setThumbTintList(sliderAccent);
        sb.setProgressBackgroundTintList(sliderTrack);
        sb.setMax(max - min);
        sb.setProgress(gp.getInt(key, def) - min);
        sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar s, int v, boolean user) {
                if (!user) return;
                val.setText((v + min) + "%");
                gp.edit().putInt(key, v + min).apply();
                View root = shell.root();
                if (root != null) root.setBackground(ui.pageBackground());
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar s) { }
            @Override public void onStopTrackingTouch(android.widget.SeekBar s) { }
        });
        c.addView(sb, new LinearLayout.LayoutParams(-1, ui.dp(34)));
        return c;
    }


    // ============================================================ VIP

    private View vipLocked(NativeVipAccessPolicy.Feature f) {
        LinearLayout p = newPage();
        LinearLayout box = ui.section("FITUR VIP", null);
        box.addView(ui.num(VipStatus.describe(f), land ? 26 : 22, ui.TEXT));
        box.addView(ui.text("Kode VIP berlaku offline untuk perangkat ini.", 12.5f, ui.MUTED, false), ui.margins(0, 6, 0, 14));
        android.widget.Button go = ui.accentButton("Masukkan Kode VIP");
        go.setOnClickListener(v -> shell.open("settings", "VIP"));
        box.addView(go, ui.match());
        p.addView(box);
        return wrap(p);
    }

    private View vipBenefitLocked(String heading, String description) {
        LinearLayout p = newPage();
        addPageIntro(p, "PENGATURAN / AKSES VIP", heading,
                "Fitur ini tersedia saat entitlement KeeyX VIP aktif.",
                "Fitur VIP");
        LinearLayout box = ui.section(heading, "Benefit KeeyX VIP");
        box.addView(ui.text(description, 12.5f, ui.MUTED, false));
        android.widget.Button go = ui.accentButton("Lihat status dan benefit VIP");
        go.setOnClickListener(v -> shell.open("settings", "VIP"));
        box.addView(go, ui.margins(0, 12, 0, 0));
        p.addView(box);
        return wrap(p);
    }

    private View vipScreen() {
        LinearLayout p = newPage();
        boolean on = VipStatus.active(a);
        addPageIntro(p, "PENGATURAN / VIP", "KeeyX VIP",
                "Periksa status entitlement, aktifkan kode resmi, dan lihat pembagian fitur Gratis dan VIP.",
                on ? "VIP aktif" : "KeeyX Free");
        boolean localCodeActive = NativeProCode.isActive(a);
        long until = localCodeActive ? NativeProCode.activeUntil(a) : 0L;
        final String dev = NativeProCode.deviceId(a);

        LinearLayout status = ui.section("STATUS VIP", on ? "Aktif" : "Gratis");
        status.addView(ui.num(on ? "VIP AKTIF" : "KEEY X FREE", land ? 34 : 28, on ? KxUi.GOLD : ui.TEXT));
        String detail;
        if (!on) detail = "Akun/perangkat ini menggunakan akses Free. Gameplay inti, kompetisi, pengelolaan skuad, dan save tetap tersedia.";
        else if (!localCodeActive) detail = "VIP akun terverifikasi dari server KeeyX.";
        else if (until == -1) detail = "Kode VIP permanen aktif di perangkat ini.";
        else if (until > 0) {
            long days = Math.max(0, (until - System.currentTimeMillis()) / 86400000L);
            detail = "Kode VIP berlaku sampai " + new java.text.SimpleDateFormat("d MMM yyyy, HH:mm", java.util.Locale.forLanguageTag("id-ID"))
                    .format(new java.util.Date(until)) + " (" + days + " hari lagi).";
        } else detail = "Status VIP belum dapat diverifikasi.";
        status.addView(ui.text(detail, 12.5f, ui.MUTED, false), ui.margins(0, 6, 0, 0));

        LinearLayout id = ui.section("ID PERANGKAT", "Kirim ke admin KeeyX");
        TextView idv = ui.num(dev, land ? 28 : 22, ui.TEXT);
        idv.setTextIsSelectable(true);
        id.addView(idv);
        android.widget.Button copy = ui.button("Salin ID", false);
        copy.setOnClickListener(v -> {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("ID perangkat KeeyX", dev));
            toast("ID perangkat disalin");
        });
        id.addView(copy, ui.margins(0, 10, 0, 0));

        LinearLayout redeem = ui.section("MASUKKAN KODE VIP", null);
        EditText in = new EditText(a);
        ui.styleInput(in);
        in.setHint("Tempel kode VIP di sini");
        in.setTextColor(ui.TEXT);
        in.setHintTextColor(ui.MUTED);
        in.setMinLines(2);
        in.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        redeem.addView(in, ui.match());
        android.widget.Button act = ui.accentButton("Aktifkan");
        act.setOnClickListener(v -> {
            if (NativeProCode.redeem(a, in.getText().toString())) {
                toast("VIP aktif");
                host.reapplyTheme();
                shell.refresh();
            } else {
                toast("Kode tidak sah, sudah habis, atau dibuat untuk HP lain");
            }
        });
        redeem.addView(act, ui.margins(0, 10, 0, 0));
        if (!NativeProCode.storedCode(a).isEmpty()) {
            android.widget.Button rm = ui.button("Hapus kode dari HP ini", false);
            rm.setOnClickListener(v -> new KxDialog(a)
                    .setTitle("Hapus kode VIP?")
                    .setMessage("Kode bisa dimasukkan lagi nanti selama masih berlaku.")
                    .setNegativeButton("Batal", null)
                    .setPositiveButton("Hapus", (d, w) -> { NativeProCode.clear(a); host.reapplyTheme(); shell.refresh(); })
                    .show());
            redeem.addView(rm, ui.margins(0, 8, 0, 0));
        }

        LinearLayout feats = ui.section("PEMBAGIAN FITUR", null);
        String[][] rows = {
                {"VIP", "Musik lengkap: playlist, tambah lagu, equalizer, kontrol volume, timer, overlay, dan pemutaran background"},
                {"VIP", "Kustomisasi tema, warna aksen, dan preset tampilan"},
                {"VIP", "Editor pemain Offline tingkat lanjut dan aksi massal"},
                {"VIP", "Pengaturan lanjutan dana klub, pelatih, dan saldo karier Offline"},
                {"Gratis", "Gameplay inti, pertandingan, kompetisi, klub, musim, dan statistik"},
                {"Gratis", "Susunan skuad, formasi, kontrak, transfer, dan trofi"},
                {"Gratis", "Impor/ekspor .Xsave dan penyimpanan karier dasar"}};
        for (String[] r : rows) {
            LinearLayout row = ui.hbox();
            row.setPadding(0, ui.dp(6), 0, ui.dp(6));
            boolean v = "VIP".equals(r[0]);
            TextView tag = ui.chip(r[0], v ? KxUi.INK : ui.TEXT, v ? KxUi.GOLD : ui.PANEL2);
            row.addView(tag, new LinearLayout.LayoutParams(ui.dp(64), -2));
            TextView t = ui.text(r[1], 12.5f, ui.TEXT, false);
            t.setPadding(ui.dp(10), 0, 0, 0);
            row.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            feats.addView(row);
        }
        LinearLayout left = ui.vbox();
        left.addView(status);
        left.addView(id, ui.margins(0, 12, 0, 0));
        LinearLayout right = ui.vbox();
        right.addView(redeem);
        right.addView(feats, ui.margins(0, 12, 0, 0));
        p.addView(ui.columns(land, new float[]{1f, 1f}, left, right));
        return wrap(p);
    }

    // ============================================================ data pack

    private LinearLayout dataPackBox(DataPackManager.Pack pack, String title, String destLabel, String hint) {
        LinearLayout box = ui.section(title, destLabel);
        boolean done = DataPackManager.isInstalled(a, pack);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
        cl.bottomMargin = ui.dp(12);
        box.addView(ui.chip(done ? "Terpasang" : "Belum terpasang", done ? KxUi.INK : ui.TEXT, done ? KxUi.GREEN : ui.PANEL2), cl);
        if (hint != null && !hint.trim().isEmpty()) {
            box.addView(ui.text(hint, 12, ui.MUTED, false), ui.margins(0, 0, 0, 8));
        }
        java.io.File destination = pack == DataPackManager.Pack.DATA
                ? DataPackManager.dataFolder(a)
                : pack == DataPackManager.Pack.KOMENTATOR
                        ? DataPackManager.commentaryFolder(a) : DataPackManager.pesdbFolder(a);
        TextView location = ui.text("Lokasi penyimpanan · " + destination.getAbsolutePath(),
                10.5f, ui.MUTED, false);
        location.setTextIsSelectable(true);
        box.addView(location, ui.margins(0, 0, 0, 10));
        TextView status = ui.text(DataPackManager.isRunning(pack) ? "Proses berjalan…" : "", 12, ui.MUTED, false);
        // Unduh: link bawaan (atau link pengguna). Impor: arsip .zip/.rar yang sudah ada di HP.
        boolean hasLink = pack == DataPackManager.Pack.PESDB || !DataPackManager.url(a, pack).trim().isEmpty();
        String installLabel = done
                ? (pack == DataPackManager.Pack.PESDB ? "Perbarui Data PESDB" : "Pasang ulang")
                : (pack == DataPackManager.Pack.PESDB ? "Unduh Data PESDB" : "Unduh & pasang");
        android.widget.Button install = ui.button(installLabel, hasLink);
        install.setOnClickListener(v -> startDataPack(pack, install, status));
        android.widget.Button imp = ui.button("Impor file", pack == DataPackManager.Pack.PESDB || !hasLink);
        imp.setOnClickListener(v -> {
            if (DataPackManager.isRunning()) { toast(Lang.t("Unduhan lain masih berjalan")); return; }
            host.pickDataPack(pack);
        });
        LinearLayout row = ui.hbox();
        row.addView(install, ui.weight(1f, 0));
        row.addView(imp, ui.weight(1f, 8));
        box.addView(row, ui.match());
        status.setVisibility(DataPackManager.isRunning(pack) ? View.VISIBLE : View.GONE);
        box.addView(status, ui.margins(0, 10, 0, 0));
        if (pack == DataPackManager.Pack.PESDB) {
            box.addView(ui.text("Sumber otomatis: GitHub Releases · versi stabil pesdb-data-vX.Y.Z", 12, ui.MUTED, false),
                    ui.margins(0, 10, 0, 0));
        } else {
            TextView change = ui.text("Ubah link / password", 12.5f, ui.ACCENT, true);
            change.setPadding(0, ui.dp(10), 0, 0);
            change.setOnClickListener(v -> editDataPackLink(pack));
            box.addView(change);
        }
        return box;
    }

    private void startDataPack(DataPackManager.Pack pack, android.widget.Button install, TextView status) {
        if (pack == DataPackManager.Pack.PESDB) {
            startLatestPesdbPack(install, status);
            return;
        }
        String link = DataPackManager.url(a, pack);
        if (link.isEmpty()) { editDataPackLink(pack); return; }
        installDataPackAtUrl(pack, link, install, status);
    }

    private void startLatestPesdbPack(android.widget.Button install, TextView status) {
        if (DataPackManager.isRunning()) { toast("Unduhan lain masih berjalan"); return; }
        install.setEnabled(false);
        status.setVisibility(View.VISIBLE);
        status.setText("Memeriksa GitHub Releases…");
        new Thread(() -> {
            try {
                PesdbReleaseCatalog.ReleaseInfo release = PesdbReleaseCatalog.fetchLatest();
                a.runOnUiThread(() -> {
                    status.setText("Mengunduh PESDB Data Pack v" + release.version + "…");
                    installDataPackAtUrl(DataPackManager.Pack.PESDB, release.assetUrl, install, status);
                });
            } catch (Exception e) {
                a.runOnUiThread(() -> {
                    String message = "Gagal memeriksa PESDB Release: " + (e.getMessage() == null ? "jaringan tidak tersedia" : e.getMessage());
                    status.setText(message);
                    install.setEnabled(true);
                    toast(message);
                });
            }
        }, "keeyx-pesdb-release-check").start();
    }

    private void installDataPackAtUrl(DataPackManager.Pack pack, String link,
                                      android.widget.Button install, TextView status) {
        if (DataPackManager.needsLegacyStoragePermission()
                && a.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            a.requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 4201);
            toast("Izinkan akses penyimpanan, lalu ketuk lagi");
            install.setEnabled(true);
            return;
        }
        if (DataPackManager.isRunning()) { toast("Unduhan lain masih berjalan"); install.setEnabled(true); return; }
        install.setEnabled(false);
        status.setVisibility(View.VISIBLE);
        status.setText(Lang.t("Menyiapkan…"));
        DataPackManager.install(a, pack, link, "", new DataPackManager.Listener() {
            @Override public void onProgress(String s) { status.setText(Lang.t(s)); }
            @Override public void onDone(boolean ok, String message) {
                status.setText(Lang.t(message));
                install.setEnabled(true);
                toast(Lang.t(message));
                if (ok) shell.refresh();
            }
            @Override public void onNeedPassword(boolean wrong) { editDataPackLink(pack); }
        });
    }

    /** Dialog opsional untuk mengganti link & password (disembunyikan dari tampilan utama). */
    private void editDataPackLink(DataPackManager.Pack pack) {
        LinearLayout f = ui.vbox();
        f.setPadding(ui.dp(20), ui.dp(8), ui.dp(20), 0);
        f.addView(ui.text("Kosongkan = link bawaan.", 12, ui.MUTED, false), ui.margins(0, 0, 0, 8));
        EditText in = new EditText(a);
        ui.styleInput(in);
        in.setSingleLine(true);
        in.setHint(DataPackManager.hasBuiltInUrl(pack) ? "Link bawaan sudah ada" : "https://…");
        in.setText(DataPackManager.userUrl(a, pack));
        in.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        f.addView(in, ui.match());
        EditText pw = new EditText(a);
        ui.styleInput(pw);
        pw.setSingleLine(true);
        pw.setHint(DataPackManager.hasBuiltInPassword(pack) ? "Password bawaan sudah ada" : "Password (kosongkan bila tidak ada)");
        pw.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        f.addView(pw, ui.match());
        new KxDialog(a)
                .setTitle("Ubah link · " + (pack == DataPackManager.Pack.DATA ? "Data" : pack == DataPackManager.Pack.PESDB ? "PESDB" : "Komentator"))
                .setView(f)
                .setNegativeButton("Batal", null)
                .setPositiveButton("Unduh & pasang", (d, w) -> {
                    DataPackManager.setUrl(a, pack, in.getText().toString().trim());
                    String link = DataPackManager.url(a, pack);
                    if (link.isEmpty()) { toast("Isi link dulu"); return; }
                    if (DataPackManager.needsLegacyStoragePermission()
                            && a.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                        a.requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 4201);
                        toast("Izinkan akses penyimpanan, lalu ketuk lagi");
                        return;
                    }
                    DataPackManager.install(a, pack, link, pw.getText().toString(), new DataPackManager.Listener() {
                        @Override public void onProgress(String s) { }
                        @Override public void onDone(boolean ok, String message) { toast(message); if (ok) shell.refresh(); }
                    });
                }).show();
    }

    /** Hasil pemilih file Data Pack (dari MainActivity). */
    public void onDataPackFile(DataPackManager.Pack pack, android.net.Uri uri) { importDataPack(pack, uri, null); }

    private void importDataPack(final DataPackManager.Pack pack, final android.net.Uri uri, final String password) {
        if (DataPackManager.needsLegacyStoragePermission()
                && a.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            a.requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 4201);
            toast(Lang.t("Izinkan akses penyimpanan, lalu impor lagi"));
            return;
        }
        final AlertDialog dlg = new KxDialog(a)
                .setTitle(Lang.t("Impor") + " · " + (pack == DataPackManager.Pack.DATA ? "Data Pack"
                        : pack == DataPackManager.Pack.PESDB ? "PESDB Release Data Pack" : Lang.t("Komentator")))
                .setMessage(Lang.t("Menyiapkan…"))
                .setCancelable(false)
                .setPositiveButton(Lang.t("Tutup"), null)
                .show();
        final android.widget.Button close = dlg.getButton(AlertDialog.BUTTON_POSITIVE);
        if (close != null) close.setEnabled(false);
        DataPackManager.importFromUri(a, pack, uri, password, new DataPackManager.Listener() {
            @Override public void onProgress(String s) { dlg.setMessage(Lang.t(s)); }
            @Override public void onDone(boolean ok, String message) {
                if (!dlg.isShowing()) return;
                dlg.setMessage(Lang.t(message));
                dlg.setCancelable(true);
                if (close != null) close.setEnabled(true);
                if (ok) shell.refresh();
            }
            @Override public void onNeedPassword(boolean wrong) { KxDialog.close(dlg); askPackPassword(pack, uri, wrong); }
        });
    }

    private void askPackPassword(final DataPackManager.Pack pack, final android.net.Uri uri, boolean wrong) {
        final EditText pw = new EditText(a);
        ui.styleInput(pw);
        pw.setSingleLine(true);
        pw.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        pw.setHint(Lang.t("Password arsip"));
        LinearLayout f = ui.vbox();
        f.setPadding(ui.dp(20), ui.dp(8), ui.dp(20), 0);
        f.addView(pw, ui.match());
        new KxDialog(a)
                .setTitle(Lang.t(wrong ? "Password salah" : "Arsip dikunci password"))
                .setView(f)
                .setNegativeButton(Lang.t("Batal"), null)
                .setPositiveButton(Lang.t("Ekstrak"), (d, w) -> importDataPack(pack, uri, pw.getText().toString()))
                .show();
    }

    /** Database pages are read-only views of the active .Xsave; they never invent catalog rows. */
    private View databaseNeedsSave(String category) {
        LinearLayout page = newPage();
        addPageIntro(page, "DATABASE / " + category.toUpperCase(Locale.ROOT),
                "Database " + category,
                "Buka file karier .Xsave untuk melihat data yang benar-benar tersedia. Database tidak mengisi klub atau pemain contoh.",
                "Sumber lokal");
        LinearLayout panel = ui.section("SUMBER DATA DIPERLUKAN", "Tidak ada save aktif");
        panel.addView(ui.text("Pemain, tim, liga, dan kompetisi dibaca dari data karier yang dibuka di KeeyX. Pilih atau impor file .Xsave terlebih dahulu.", 12.5f, ui.MUTED, false));
        android.widget.Button open = ui.accentButton("Buka / Impor .Xsave");
        open.setOnClickListener(v -> host.openSave());
        panel.addView(open, ui.margins(0, 12, 0, 0));
        page.addView(panel);
        return wrap(page);
    }

    /** Daftar tim benar-benar dibaca dari member list tiap kompetisi di save aktif. */
    private View databaseTeams() {
        if (sd == null || repo == null) return databaseNeedsSave("Tim");
        LinearLayout page = newPage();
        List<Long> leagues = new ArrayList<>(sd.availableLeagues());
        JSONObject ownState = sd.myState();
        if (ownState != null && sd.competition() > 0 && !leagues.contains(sd.competition())) {
            leagues.add(0, sd.competition());
        }
        if (leagues.isEmpty()) return noData(page, "Belum ada daftar tim/keanggotaan liga pada save ini.");
        if (databaseTeamLeague < 0 || !leagues.contains(databaseTeamLeague)) {
            databaseTeamLeague = leagues.contains(sd.competition()) ? sd.competition() : leagues.get(0);
        }

        addPageIntro(page, "DATABASE / TIM", "Database tim",
                "Telusuri klub yang tercatat pada kompetisi di save aktif. Pilih liga atau cari nama klub.",
                "Tim terdaftar");
        String[] leagueLabels = new String[leagues.size()];
        for (int i = 0; i < leagues.size(); i++) {
            long id = leagues.get(i);
            leagueLabels[i] = SeasonData.leagueName(id);
        }
        page.addView(chipRow(leagueLabels, SeasonData.leagueName(databaseTeamLeague), selected -> {
            for (int i = 0; i < leagueLabels.length; i++) {
                if (leagueLabels[i].equals(selected)) {
                    databaseTeamLeague = leagues.get(i);
                    shell.refresh();
                    return;
                }
            }
        }), ui.margins(0, 0, 0, 10));

        EditText query = new EditText(a);
        query.setSingleLine(true);
        query.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        query.setHint("Cari nama klub…");
        query.setText(databaseTeamQuery);
        ui.styleInput(query);
        android.widget.Button search = ui.button("Cari", true);
        search.setOnClickListener(v -> {
            databaseTeamQuery = query.getText().toString().trim();
            shell.refresh();
        });
        query.setOnEditorActionListener((view, action, event) -> {
            databaseTeamQuery = view.getText().toString().trim();
            shell.refresh();
            return true;
        });
        LinearLayout searchRow = ui.hbox();
        searchRow.addView(query, new LinearLayout.LayoutParams(0, ui.dp(48), 1f));
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(ui.dp(72), ui.dp(48));
        searchLp.leftMargin = ui.dp(8);
        searchRow.addView(search, searchLp);
        page.addView(searchRow, ui.margins(0, 0, 0, 10));

        JSONObject state = sd.otherState(databaseTeamLeague);
        List<Long> ids = new ArrayList<>(new LinkedHashSet<>(sd.members(state, databaseTeamLeague)));
        Collections.sort(ids, (left, right) -> sd.clubName(left).compareToIgnoreCase(sd.clubName(right)));
        String needle = databaseTeamQuery.toLowerCase(Locale.ROOT);
        List<SeasonData.Row> standings = state == null
                ? Collections.emptyList() : sd.standings(state, databaseTeamLeague);
        Map<Long, SeasonData.Row> table = new HashMap<>();
        for (SeasonData.Row row : standings) table.put(row.id, row);

        int shown = 0;
        for (int i = 0; i < ids.size(); i++) {
            final long teamId = ids.get(i);
            String name = sd.clubName(teamId);
            if (!needle.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(needle)
                    && !String.valueOf(teamId).contains(needle)) continue;
            shown++;
            SeasonData.Row stat = table.get(teamId);
            LinearLayout card = ui.section(name, teamId == sd.myTeam() ? "KLUB AKTIF" : SeasonData.leagueName(databaseTeamLeague));
            LinearLayout row = ui.hbox();
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(crest(teamId, 42), new LinearLayout.LayoutParams(ui.dp(42), ui.dp(42)));
            LinearLayout detail = ui.vbox();
            detail.setPadding(ui.dp(10), 0, ui.dp(4), 0);
            detail.addView(ui.single(name, 13.5f, ui.TEXT, true));
            String numbers = stat == null ? "Statistik belum tersedia"
                    : stat.p + " main  ·  " + stat.w + "M " + stat.d + "S " + stat.l + "K  ·  " + stat.pts + " poin";
            detail.addView(ui.text(numbers, 11, ui.MUTED, false), ui.margins(0, 3, 0, 0));
            row.addView(detail, new LinearLayout.LayoutParams(0, -2, 1f));
            android.widget.Button more = ui.button("Detail", false);
            more.setOnClickListener(v -> showDatabaseTeamDetail(teamId, stat));
            row.addView(more);
            card.addView(row);
            page.addView(card, ui.margins(0, 0, 0, 8));
        }
        LinearLayout footer = ui.section("HASIL", shown + " / " + ids.size() + " tim");
        footer.addView(ui.text("Sumber: daftar anggota kompetisi pada file karier aktif. Data yang tidak ada di save tidak ditambahkan otomatis.", 11, ui.MUTED, false));
        page.addView(footer, ui.margins(0, 4, 0, 0));
        if (shown == 0) {
            LinearLayout empty = ui.section("TIDAK ADA HASIL", null);
            empty.addView(ui.text("Tidak ditemukan klub dengan kata kunci tersebut.", 12, ui.MUTED, false));
            android.widget.Button reset = ui.button("Hapus pencarian", false);
            reset.setOnClickListener(v -> { databaseTeamQuery = ""; shell.refresh(); });
            empty.addView(reset, ui.margins(0, 8, 0, 0));
            page.addView(empty, 0);
        }
        return wrap(page);
    }

    private void showDatabaseTeamDetail(long teamId, SeasonData.Row stat) {
        StringBuilder message = new StringBuilder();
        message.append("Kompetisi: ").append(SeasonData.leagueName(databaseTeamLeague)).append("\n")
                .append("ID klub: ").append(teamId).append("\n");
        if (teamId == sd.myTeam()) message.append("Status: klub karier aktif\n");
        if (stat != null) {
            message.append("Main: ").append(stat.p).append("\n")
                    .append("Menang / Seri / Kalah: ").append(stat.w).append(" / ")
                    .append(stat.d).append(" / ").append(stat.l).append("\n")
                    .append("Gol: ").append(stat.gf).append("–").append(stat.ga).append("\n")
                    .append("Selisih gol: ").append(KxUi.signed(stat.gd())).append("\n")
                    .append("Poin: ").append(stat.pts);
        } else {
            message.append("Statistik hasil belum tersedia pada save ini.");
        }
        new KxDialog(a).setTitle(sd.clubName(teamId)).setMessage(message.toString())
                .setPositiveButton("Tutup", null).show();
    }

    /** Liga menampilkan kompetisi yang punya state/member list di save, bukan katalog rekaan. */
    private View databaseLeagues() {
        if (sd == null || repo == null) return databaseNeedsSave("Liga");
        LinearLayout page = newPage();
        addPageIntro(page, "DATABASE / LIGA", "Database liga",
                "Daftar liga yang benar-benar tersedia pada karier ini, beserta jumlah tim dan putaran aktif.",
                "Save aktif");
        List<Long> leagues = new ArrayList<>(sd.availableLeagues());
        JSONObject own = sd.myState();
        if (own != null && sd.competition() > 0 && !leagues.contains(sd.competition())) leagues.add(0, sd.competition());
        if (leagues.isEmpty()) return noData(page, "Belum ada data keanggotaan liga pada save ini.");

        for (long id : leagues) {
            JSONObject state = sd.otherState(id);
            List<Long> teams = sd.members(state, id);
            int round = state == null ? 0 : sd.currentRound(state);
            int totalRounds = state == null ? 0 : sd.totalRounds(state);
            LinearLayout card = ui.section(SeasonData.leagueName(id), SeasonData.leagueCountry(id));
            card.addView(ui.text(teams.size() + " tim  ·  Pekan " + round + (totalRounds > 0 ? " / " + totalRounds : ""),
                    12, ui.MUTED, false));
            android.widget.Button open = ui.accentButton("Lihat klasemen dan jadwal");
            open.setOnClickListener(v -> {
                leagueSel = id;
                shell.open("season", "Liga");
            });
            card.addView(open, ui.margins(0, 10, 0, 0));
            page.addView(card, ui.margins(0, 0, 0, 9));
        }
        return wrap(page);
    }

    /** Kompetisi Eropa/antar-liga memakai data fase dan pertandingan yang tersimpan pada save. */
    private View databaseCompetitions() {
        if (sd == null || repo == null) return databaseNeedsSave("Kompetisi");
        LinearLayout page = newPage();
        addPageIntro(page, "DATABASE / KOMPETISI", "Database kompetisi",
                "Jelajahi kompetisi yang memiliki fase, peserta, klasemen, atau jadwal pada save aktif.",
                "Kompetisi lokal");
        List<String> keys = sd.europeKeys();
        if (keys.isEmpty()) {
            LinearLayout empty = ui.section("KOMPETISI EROPA", "Belum tersedia");
            empty.addView(ui.text("Save ini belum memuat fase kompetisi Eropa. Liga domestik yang tersedia tetap dapat dibuka dari tab Liga.", 12, ui.MUTED, false));
            page.addView(empty);
        } else {
            for (String key : keys) {
                List<SeasonData.Row> rows = sd.europeTable(key);
                int matches = sd.europeMatches(key).size();
                LinearLayout card = ui.section(SeasonData.europeName(key), rows.size() + " tim terdaftar");
                card.addView(ui.text(matches + " pertandingan tersimpan dalam jadwal kompetisi.", 12, ui.MUTED, false));
                android.widget.Button open = ui.accentButton("Buka klasemen dan matchday");
                open.setOnClickListener(v -> {
                    euroSel = key;
                    euroMd = -1;
                    shell.open("season", "Eropa");
                });
                card.addView(open, ui.margins(0, 10, 0, 0));
                page.addView(card, ui.margins(0, 0, 0, 9));
            }
        }
        LinearLayout online = ui.section("KOMPETISI ONLINE", "Server KeeyX");
        online.addView(ui.text("Kompetisi resmi online menggunakan katalog dan jadwal milik server; data tersebut terpisah dari save karier lokal.", 12, ui.MUTED, false));
        android.widget.Button league = ui.button("X League", false);
        league.setOnClickListener(v -> shell.open("league", "Beranda"));
        android.widget.Button rank = ui.accentButton("X Majesty / All Rank");
        rank.setOnClickListener(v -> shell.open("majesty", "Beranda"));
        LinearLayout actions = ui.hbox();
        actions.addView(league, ui.weight(1f, 0));
        actions.addView(rank, ui.weight(1f, 8));
        online.addView(actions, ui.margins(0, 10, 0, 0));
        page.addView(online, ui.margins(0, 4, 0, 0));
        return wrap(page);
    }

    private View dataPack() {
        LinearLayout p = newPage();
        int ready = (DataPackManager.isInstalled(a, DataPackManager.Pack.DATA) ? 1 : 0)
                + (DataPackManager.isInstalled(a, DataPackManager.Pack.KOMENTATOR) ? 1 : 0)
                + (DataPackManager.isInstalled(a, DataPackManager.Pack.PESDB) ? 1 : 0);
        addPageIntro(p, "DATABASE / DATA PACK", "Pusat Data KeeyX",
                "Kelola berkas game, komentator, serta paket mapping PESDB melalui satu tempat.",
                ready + " / 3 terpasang");
        LinearLayout a1 = dataPackBox(DataPackManager.Pack.DATA, "DATA PACK",
                "folder data aplikasi", "Paket data game disimpan di folder privat KeeyX, terpisah dari folder Download.");
        LinearLayout a2 = dataPackBox(DataPackManager.Pack.KOMENTATOR, "DATA PACK · KOMENTATOR",
                "folder komentator aplikasi", "Paket audio komentator dikelola terpisah agar tidak menimpa data game.");
        LinearLayout a3 = dataPackBox(DataPackManager.Pack.PESDB, "PESDB RELEASE DATA PACK",
                "folder PESDB aplikasi", "Mapping identitas dan foto pemain diambil dari GitHub Releases versi stabil.");
        p.addView(ui.columns(land, new float[]{1f, 1f, 1f}, a1, a2, a3));
        return wrap(p);
    }

    private void editSlug(long id) {
        ClubCrests crests = ClubCrests.get(a);
        EditText in = new EditText(a);
        ui.styleInput(in);
        in.setSingleLine(true);
        in.setHint("mis. fc-barcelona");
        in.setText(crests.override(id));
        LinearLayout wrapBox = ui.vbox();
        wrapBox.setPadding(ui.dp(20), ui.dp(8), ui.dp(20), 0);
        wrapBox.addView(in, ui.match());
        new KxDialog(a)
                .setTitle("Slug FootyLogos · " + sd.clubName(id))
                .setMessage("Bagian akhir alamat klub di footylogos.com. Kosongkan = otomatis.")
                .setView(wrapBox)
                .setNegativeButton("Batal", null)
                .setPositiveButton("Simpan", (d, w) -> {
                    try { crests.setOverride(id, in.getText().toString()); shell.refresh(); }
                    catch (Exception e) { toast(GameLabels.msg(e)); }
                }).show();
    }

    /** Langsung ke sakelar "tampil di atas aplikasi lain" milik KeeyX (Android tidak mengizinkan aplikasi menyalakannya sendiri). */
    private void openOverlayPermission() {
        try {
            a.startActivity(new android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    android.net.Uri.parse("package:" + a.getPackageName())));
        } catch (RuntimeException e) {
            try { a.startActivity(new android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION)); }
            catch (RuntimeException e2) { toast("Pengaturan izin tidak tersedia di HP ini."); }
        }
    }

    // ------------------------------------------------------------------ tombol volume melayang

    /** Pengaturan tombol volume melayang (dari VolumeBridge lama: kunci & rentang nilai yang sama). */
    private View volumeScreen() {
        if (!VipStatus.active(a))
            return vipBenefitLocked("TOMBOL VOLUME VIP", "Tombol volume mengambang di atas aplikasi lain merupakan benefit VIP. Status VIP diverifikasi melalui entitlement KeeyX.");
        LinearLayout p = newPage();
        addPageIntro(p, "PENGATURAN / KONTROL TERPADU", "Floating Volume + Musik KeeyX",
                "Gelembung vinyl ringkas. Ketuk untuk menampilkan kontrol Volume, Vinyl, dan Musik sekaligus; ketuk area luar untuk merapikan kembali.",
                "VIP · Floating Dock");
        final android.content.SharedPreferences vp = a.getSharedPreferences(VolumeService.PREFS, android.content.Context.MODE_PRIVATE);
        if (!"custom".equals(vp.getString("cmode", "app")) && !"album".equals(vp.getString("cmode", "app")))
            vp.edit().putInt("c1", ui.ACCENT | 0xFF000000).putInt("c2", ui.ACCENT2 | 0xFF000000).apply();
        boolean vip = VipStatus.active(a);
        boolean perm = android.provider.Settings.canDrawOverlays(a);
        boolean on = vp.getBoolean("enabled", false) && perm && vip;

        LinearLayout st = idxCard("DOCK KEEYX · VOLUME / VINYL / MUSIK");
        st.addView(ui.text("Dock ringkas menampilkan ikon Volume, Vinyl, dan Musik seperti referensi. Ikon Volume membuka slider +/− dan mute; Vinyl memutar atau menjeda; Musik membuka pemutar lengkap. Ketuk area kosong di luar dock untuk merapikan panel.", 12.5f, ui.MUTED, false), ui.margins(0, 0, 0, 10));
        st.addView(ui.text(on ? "Aktif" : !vip ? "Fitur VIP" : !perm ? "Izin \"Tampil di atas aplikasi lain\" belum diberikan" : "Mati",
                15, on ? KxUi.GREEN : ui.TEXT, true), ui.margins(0, 0, 0, 10));
        android.widget.Button tg = ui.button(on ? "Matikan" : "Nyalakan", !on);
        tg.setOnClickListener(v -> {
            if (on) {
                vp.edit().putBoolean("enabled", false).apply();
                VolumeService.stopNow(a);
                shell.refresh();
                return;
            }
            if (!VipStatus.active(a)) { toast("Tombol volume melayang adalah fitur VIP."); shell.open("settings", "VIP"); return; }
            vp.edit().putBoolean("enabled", true).apply();
            if (android.provider.Settings.canDrawOverlays(a)) { VolumeService.start(a); shell.refresh(); }
            else {
                openOverlayPermission();
            }
        });
        st.addView(tg, ui.match());
        p.addView(st);

        LinearLayout look = idxCard("KUSTOMISASI FLOATING DOCK");
        LinearLayout setRow = ui.hbox();
        setRow.addView(ui.text("Atur ukuran, transparansi, posisi, aksen, dan model vinyl", 13, ui.TEXT, true),
                new LinearLayout.LayoutParams(0, -2, 1f));
        android.widget.Button setButton = ui.button("Atur", true);
        setButton.setOnClickListener(v -> {
            final android.app.AlertDialog[] settingsDialog = new android.app.AlertDialog[1];
            LinearLayout body = ui.vbox();
            body.setPadding(ui.dp(4), ui.dp(8), ui.dp(4), 0);
            String colorMode = vp.getString("cmode", "app");
            boolean custom = "custom".equals(colorMode);
            String selectedColor = "album".equals(colorMode) ? "Ikut warna artwork" : custom ? "Warna pilihan" : "Ikut tema KeeyX";
            body.addView(ui.text("Warna aksen tombol", 12, ui.MUTED, false));
            body.addView(chipRow(new String[]{"Ikut tema KeeyX", "Ikut warna artwork", "Warna pilihan"}, selectedColor,
                    it -> {
                        String mode = it.startsWith("Ikut warna") ? "album" : it.startsWith("Warna") ? "custom" : "app";
                        android.content.SharedPreferences.Editor editor = vp.edit().putString("cmode", mode);
                        if ("app".equals(mode)) editor.putInt("c1", ui.ACCENT | 0xFF000000).putInt("c2", ui.ACCENT2 | 0xFF000000);
                        editor.apply();
                        if (settingsDialog[0] != null) settingsDialog[0].dismiss();
                        setButton.postDelayed(() -> setButton.performClick(), 160);
                    }));
            if ("album".equals(colorMode)) {
                body.addView(ui.text("Aksen mengikuti warna artwork lagu aktif; sampul album otomatis tampil pada label piringan saat tersedia.",
                        11, ui.MUTED, false), ui.margins(0, 8, 0, 0));
            }
            if (custom) {
                final String[] colorNames = {"Silver", "Champagne Gold", "Graphite", "Emerald", "Crimson", "Platinum"};
                final int[] colors = {0xFFC5C9CE,0xFFD6AD58,0xFF7C858D,0xFF43A47A,0xFFC65B5B,0xFFEEEEEE};
                int selectedIndex = 0;
                int savedColor = vp.getInt("color", colors[1]);
                for (int ci = 0; ci < colors.length; ci++) if (colors[ci] == savedColor) selectedIndex = ci;
                body.addView(chipRow(colorNames, colorNames[selectedIndex], it -> {
                    for (int ci = 0; ci < colorNames.length; ci++) if (colorNames[ci].equals(it)) {
                        vp.edit().putInt("color", colors[ci]).apply();
                        if (settingsDialog[0] != null) settingsDialog[0].dismiss();
                        setButton.postDelayed(() -> setButton.performClick(), 160);
                        break;
                    }
                }), ui.margins(0, 8, 0, 0));
            }
            body.addView(volSwitch(vp, "tap_to_expand",
                    "Gunakan mode satu vinyl (ketuk untuk tampilkan kontrol)", false),
                    ui.margins(0, 0, 0, 8));
            body.addView(ui.text(vp.getBoolean("tap_to_expand", false)
                            ? "Aktif: dock ringkas menjadi satu vinyl. Ketuk vinyl untuk menampilkan Volume dan Musik."
                            : "Nonaktif: tiga ikon Volume, Vinyl, dan Musik selalu terlihat seperti desain referensi.",
                    11, ui.MUTED, false), ui.margins(0, 0, 0, 8));
            int savedDockSize = Math.max(32, Math.min(80, vp.getInt("size", 48)));
            String dockSizeLabel = savedDockSize < 45 ? "S" : savedDockSize < 59 ? "M" : "L";
            final String[] dockSizes = {"S", "M", "L"};
            body.addView(ui.text("Ukuran dock", 12, ui.MUTED, false), ui.margins(0, 0, 0, 4));
            body.addView(chipRow(dockSizes, dockSizeLabel, selected -> {
                int value = "S".equals(selected) ? 40 : "M".equals(selected) ? 52 : 68;
                vp.edit().putInt("size", value).apply();
                if (settingsDialog[0] != null) settingsDialog[0].dismiss();
                setButton.postDelayed(() -> setButton.performClick(), 160);
            }), ui.margins(0, 0, 0, 6));
            body.addView(volSlider(vp, "size", "Ukuran dock (presisi)", 32, 80, 48, " dp"));
            body.addView(volSlider(vp, "opacity", "Transparansi dock", 20, 100, 80, "%"));
            body.addView(volSlider(vp, "show", "Persentase dock yang terlihat saat menempel di tepi", 30, 100, 100, "%"));
            body.addView(ui.text("30% = sebagian kecil dock tetap terlihat; 100% = seluruh dock terlihat. Pengaturan ini berlaku saat dock menempel di sisi kiri/kanan layar.",
                    11, ui.MUTED, false), ui.margins(0, 2, 0, 6));
            body.addView(volSlider(vp, "dock_gap", "Jarak antar ikon", 2, 12, 4, " dp"));
            body.addView(volSwitch(vp, "remember_position", "Ingat posisi terakhir", true),
                    ui.margins(0, 8, 0, 0));

            // Expanded panel presets from the KeeyX Floating Volume + Musik reference.
            body.addView(ui.divider(), ui.margins(0, 12, 0, 8));
            body.addView(ui.text("Gaya panel expanded", 12, ui.MUTED, false));
            final String[] panelStyles = {"Modern (Default)", "Glass", "Neon Frame", "Minimal"};
            int panelStyleIndex = Math.max(0, Math.min(3, vp.getInt("panel_style", 0)));
            body.addView(chipRow(panelStyles, panelStyles[panelStyleIndex], selected -> {
                for (int index = 0; index < panelStyles.length; index++) {
                    if (panelStyles[index].equals(selected)) {
                        vp.edit().putInt("panel_style", index).apply();
                        break;
                    }
                }
            }));
            body.addView(volSlider(vp, "panel_opacity", "Transparansi panel expanded", 40, 100, 96, "%"));

            android.content.SharedPreferences musicPrefs =
                    a.getSharedPreferences(KxMusicOverlay.POS, android.content.Context.MODE_PRIVATE);
            String[] modelLabels = KxMusicModelView.LABELS;
            String selectedModel = musicPrefs.getString(KxMusicModelView.PREF_KEY, "vinyl");
            String selectedLabel = modelLabels[0];
            for (int n = 0; n < KxMusicModelView.IDS.length; n++) {
                if (KxMusicModelView.IDS[n].equals(selectedModel)) selectedLabel = modelLabels[n];
            }
            body.addView(ui.text("Artwork tengah / model pemutar", 12, ui.MUTED, false),
                    ui.margins(0, 10, 0, 4));
            body.addView(chipRow(modelLabels, selectedLabel, it -> {
                for (int n = 0; n < modelLabels.length; n++) if (modelLabels[n].equals(it)) {
                    musicPrefs.edit().putString(KxMusicModelView.PREF_KEY, KxMusicModelView.IDS[n]).apply();
                    break;
                }
            }));
            body.addView(ui.divider(), ui.margins(0, 12, 0, 8));
            body.addView(ui.text("Dock memakai aksen tema KeeyX atau warna artwork album. Artwork album tampil di label tengah piringan; tidak menutupi kontrol speaker maupun musik.",
                    11, ui.MUTED, false), ui.margins(0, 8, 0, 0));
            android.widget.Switch visible = new android.widget.Switch(a);
            visible.setText("Tampilkan floating dock");
            visible.setTextColor(ui.TEXT);
            visible.setChecked(vp.getBoolean("visible", true));
            visible.setOnCheckedChangeListener((b, checked) -> {
                vp.edit().putBoolean("visible", checked).apply();
                if (VolumeService.instance != null) VolumeService.instance.applyVisibility();
                else if (checked && VolumeService.wanted(a)) VolumeService.start(a);
            });
            body.addView(visible, ui.margins(0, 8, 0, 0));
            android.widget.ScrollView scroll = new android.widget.ScrollView(a);
            scroll.setFillViewport(false);
            scroll.setVerticalScrollBarEnabled(false);
            scroll.addView(body);
            settingsDialog[0] = new KxDialog(a).setTitle("Tombol volume").setView(scroll)
                    .setPositiveButton("Selesai", (d, w) -> { shell.refresh(); KxDialog.close(d); }).show();
        });
        setRow.addView(setButton);
        look.addView(setRow);
        p.addView(look, ui.margins(0, 12, 0, 0));
        return wrap(p);
    }

    /** index.html #glPanel: Mode tampilan Biasa / Transparan + Transparansi (0–85%) + Gelap (0–90%). */
        /** Daftar klub (liga karier aktif) untuk logo tombol volume. */
    private void pickClubLogo() {
        if (host.save() == null || sd == null) { toast("Buka karier dulu untuk memilih klub."); return; }
        final List<Long> ids = new ArrayList<>();
        JSONObject st = sd.myState();
        for (long id : sd.members(st, sd.competition())) if (!ids.contains(id)) ids.add(id);
        if (ids.isEmpty()) { toast("Daftar klub tidak ditemukan di save."); return; }
        Collections.sort(ids, (x, y) -> sd.clubName(x).compareToIgnoreCase(sd.clubName(y)));
        String[] names = new String[ids.size()];
        for (int i = 0; i < names.length; i++) names[i] = sd.clubName(ids.get(i));
        new KxDialog(a).setTitle("Logo klub untuk tombol")
                .setItems(names, (d, w) -> useClubLogo(ids.get(w), names[w]))
                .setNegativeButton("Batal", null).show();
    }

    private void useClubLogo(long id, String name) {
        ClubCrests.get(a).fetch(id, name, b -> {
            if (b == null) { toast("Logo " + name + " belum bisa dimuat (cek internet)."); return; }
            if (VolumeService.saveLogo(a, b)) {
                a.getSharedPreferences(VolumeService.PREFS, android.content.Context.MODE_PRIVATE).edit()
                        .putString("logo_src", "club").putBoolean("logo", true).putLong("logo_club", id).apply();
                toast("Logo " + name + " dipasang di tombol volume.");
            }
        });
    }

    private View volSlider(final android.content.SharedPreferences vp, final String key, String label, final int min, final int max, int def, final String unit) {
        LinearLayout c = ui.vbox();
        LinearLayout r = ui.hbox();
        r.addView(ui.text(label, 12.5f, ui.TEXT, false), new LinearLayout.LayoutParams(0, -2, 1f));
        final TextView val = ui.text(vp.getInt(key, def) + unit, 12.5f, ui.ACCENT, true);
        r.addView(val);
        c.addView(r);
        android.widget.SeekBar sb = new android.widget.SeekBar(a);
        // Track, thumb, dan progress memakai warna tema aktif agar tidak muncul aksen biru default.
        android.content.res.ColorStateList sliderAccent = android.content.res.ColorStateList.valueOf(ui.ACCENT);
        android.content.res.ColorStateList sliderTrack = android.content.res.ColorStateList.valueOf(ui.LINE);
        sb.setProgressTintList(sliderAccent);
        sb.setThumbTintList(sliderAccent);
        sb.setProgressBackgroundTintList(sliderTrack);
        sb.setMax(max - min);
        sb.setProgress(Math.max(0, Math.min(max - min, vp.getInt(key, def) - min)));
        sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar s, int v, boolean user) {
                if (!user) return;
                val.setText((v + min) + unit);
                vp.edit().putInt(key, v + min).apply();
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar s) { }
            @Override public void onStopTrackingTouch(android.widget.SeekBar s) { }
        });
        c.addView(sb, new LinearLayout.LayoutParams(-1, ui.dp(34)));
        return c;
    }

    private View volSwitch(final android.content.SharedPreferences vp, final String key, String label, boolean def) {
        android.widget.Switch sw = new android.widget.Switch(a);
        sw.setText(label);
        sw.setTextColor(ui.TEXT);
        sw.setTextSize(13);
        sw.setChecked(vp.getBoolean(key, def));
        sw.setOnCheckedChangeListener((b, c) -> vp.edit().putBoolean(key, c).apply());
        sw.setPadding(0, ui.dp(6), 0, ui.dp(6));
        return sw;
    }

    // ------------------------------------------------------------------ menu utama

    private View menuTile(String icon, String title, String sub, boolean primary, View.OnClickListener l) {
        LinearLayout t = ui.vbox();
        t.setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12));
        t.setBackground(ui.rect(primary ? KxUi.mix(ui.ACCENT, ui.PANEL, 0.22f) : ui.PANEL2, 12,
                primary ? KxUi.mix(ui.ACCENT, ui.LINE, 0.55f) : ui.LINE));
        t.setMinimumHeight(ui.dp(land ? 92 : 98));
        FrameLayout circle = new FrameLayout(a);
        circle.setBackground(ui.rect(primary ? ui.ACCENT : ui.PANEL, 18, 0));
        KxIconView ic = new KxIconView(a, icon, primary ? ui.ON_ACCENT : ui.TEXT);
        FrameLayout.LayoutParams il = new FrameLayout.LayoutParams(ui.dp(18), ui.dp(18));
        il.gravity = Gravity.CENTER;
        circle.addView(ic, il);
        t.addView(circle, new LinearLayout.LayoutParams(ui.dp(36), ui.dp(36)));
        TextView tt = ui.text(title, 15, ui.TEXT, true);
        tt.setPadding(0, ui.dp(8), 0, 0);
        t.addView(tt);
        TextView st = ui.text(sub, 11, ui.MUTED, false);
        st.setMaxLines(2);
        t.addView(st);
        t.setOnClickListener(l);
        return t;
    }

    private void needCareer() {
        new KxDialog(a)
                .setTitle("Belum ada karier")
                .setMessage("Mulai karier baru atau buka file .Xsave dulu.")
                .setNegativeButton("Buka save", (d, w) -> host.openSave())
                .setPositiveButton("Karier baru", (d, w) -> newCareerWizard())
                .show();
    }

    /** X MAJESTY: All Rank independen, memakai roster resmi dan poin bulanan server. */
    private View majestyWorld() {
        LinearLayout page=newPage();
        addPageIntro(page, "X MAJESTY / GLOBAL RANK", "Panggung Global",
                "Bersaing dalam All Rank, kumpulkan poin, dan pantau posisi pada papan peringkat.",
                "Online · Global");
        if (!KxAccount.hasLogin(a)) {
            LinearLayout gate=ui.section("X MAJESTY","Global Rank · poin kompetitif");
            gate.addView(ui.text("Login akun KeeyX untuk memilih klub resmi, memainkan All Rank, dan melihat peringkat global. Data ini terpisah dari .Xsave dan GM.",12,ui.MUTED,false));
            android.widget.Button login=ui.accentButton("Login akun KeeyX");
            login.setOnClickListener(v->shell.open("settings","Akun"));
            gate.addView(login,ui.margins(0,12,0,0));
            page.addView(gate);
            return wrap(page);
        }
        View rank = allRankPanel();
        View leaderboard = allRankLeaderboardPanel();
        page.addView(ui.columns(land, new float[]{1f, 1f}, rank, leaderboard));
        return wrap(page);
    }

    /** X LEAGUE uses the existing server-owned league dashboard, without mixing All Rank controls. */
    private View onlineLeagueWorld() {
        LinearLayout page=newPage();
        addPageIntro(page, "X LEAGUE / OFFICIAL COMPETITION", "Kompetisi Resmi",
                "Registrasi klub, jalani musim, pantau klasemen, dan kelola aktivitas liga online.",
                "Online · Server");
        if (!KxAccount.hasLogin(a)) {
            LinearLayout gate=ui.section("X LEAGUE","Liga resmi · data dikelola server");
            gate.addView(ui.text("Login akun KeeyX untuk registrasi klub, jadwal, klasemen, transfer, dan riwayat musim. Karier Offline tetap tersimpan terpisah di .Xsave.",12,ui.MUTED,false));
            android.widget.Button login=ui.accentButton("Login akun KeeyX");
            login.setOnClickListener(v->shell.open("settings","Akun"));
            gate.addView(login,ui.margins(0,12,0,0));
            page.addView(gate);
            return wrap(page);
        }
        TextView status=ui.text("Memuat data liga...",12,ui.MUTED,false);
        LinearLayout hero=ui.section("X LEAGUE","Kompetisi resmi · dikelola otomatis oleh sistem");
        hero.addView(ui.text("Gunakan skuad Master League. Divisi, grup, jadwal, klasemen, promosi, dan degradasi diatur otomatis oleh KeeyX.",12,ui.MUTED,false));
        hero.addView(status,ui.margins(0,10,0,0));
        android.widget.Button refresh=ui.button("Muat ulang dashboard",true);
        android.widget.Button register=ui.button("Daftar Liga Online",false);
        hero.addView(refresh,ui.margins(0,12,0,0));
        hero.addView(register,ui.margins(0,8,0,0));
        page.addView(hero);
        LinearLayout overviewLeft=ui.vbox(),overviewRight=ui.vbox();
        TextView totals=addLeaguePanel(overviewLeft,"RINGKASAN MUSIM","Statistik akun dan pencapaian","Gelar 0 · Podium 0\nPromosi 0 · Degradasi 0\nPoin KeeyX 0");
        TextView league=addLeaguePanel(overviewLeft,"LIGA SAYA","Divisi · grup · peserta","Belum ada keanggotaan liga aktif.");
        TextView table=addLeaguePanel(overviewRight,"KLASEMEN","Peringkat klub di musim berjalan","Klasemen akan tampil setelah terdaftar.");
        TextView fixtures=addLeaguePanel(overviewRight,"JADWAL PERTANDINGAN","38 ronde · kandang dan tandang","Jadwal pertandingan akan tampil di sini.");
        page.addView(ui.columns(land,new float[]{1f,1f},overviewLeft,overviewRight),
                ui.margins(0,0,0,10));
        android.widget.Button calendar=ui.button("Kalender musim & agenda ronde",false);
        page.addView(calendar,ui.margins(0,6,0,0));
        calendar.setOnClickListener(v->showOnlineSeasonCalendar());
        android.widget.Button remind=ui.button("Ingatkan jadwal berikutnya",false);
        page.addView(remind,ui.margins(0,6,0,0));
        remind.setOnClickListener(v->sendNextOnlineFixtureReminder());
        android.widget.Button inbox=ui.button("Pusat notifikasi Liga Online",false);
        page.addView(inbox,ui.margins(0,6,0,0));
        inbox.setOnClickListener(v->showOnlineNotificationCenter());
        android.widget.Button notificationSettings=ui.button("Pengaturan notifikasi",false);
        page.addView(notificationSettings,ui.margins(0,6,0,0));
        notificationSettings.setOnClickListener(v->showOnlineNotificationSettings());
        TextView awards=addLeaguePanel(page,"HASIL MUSIM","Hadiah poin dan pergerakan divisi","Belum ada hasil musim yang tercatat.");
        TextView performance=addLeaguePanel(page,"PERFORMA KLUB","Rekap statistik klub pada musim aktif","Statistik tampil setelah klub terdaftar.");
        TextView seasonHistory=addLeaguePanel(page,"RIWAYAT MUSIM","Rekap pencapaian musim sebelumnya","Belum ada riwayat musim.");
        LinearLayout playerStats=ui.section("STATISTIK PEMAIN ONLINE","Peringkat dari seluruh laga online terverifikasi");
        playerStats.addView(ui.text("Top skor, assist terbanyak, dan rating terbaik dari seluruh kompetisi online.",11,ui.MUTED,false));
        LinearLayout rankActions=ui.hbox();
        android.widget.Button topGoals=ui.button("Top skor",false),topAssists=ui.button("Assist",false),topRating=ui.button("Rating",false);
        // Three compact rank actions must remain usable on 320dp portrait phones.
        for (android.widget.Button action : new android.widget.Button[]{topGoals,topAssists,topRating}) {
            action.setMinWidth(0);
            action.setMinimumWidth(0);
            action.setSingleLine(true);
            action.setEllipsize(android.text.TextUtils.TruncateAt.END);
            action.setTextSize(11.5f);
            action.setPadding(ui.dp(3), ui.dp(6), ui.dp(3), ui.dp(6));
        }
        topGoals.setOnClickListener(v->showOnlineRank("goals"));
        topAssists.setOnClickListener(v->showOnlineRank("assists"));
        topRating.setOnClickListener(v->showOnlineRank("rating"));
        rankActions.addView(topGoals,ui.weight(1,0));rankActions.addView(topAssists,ui.weight(1,6));rankActions.addView(topRating,ui.weight(1,6));
        playerStats.addView(rankActions,ui.margins(0,10,0,0));
        android.widget.Button topAppear=ui.button("Penampilan",false),clean=ui.button("Clean sheet",false),saves=ui.button("Save kiper",false),cards=ui.button("Kartu",false),redCards=ui.button("Kartu merah",false);
        for (android.widget.Button action : new android.widget.Button[]{topAppear,clean,saves}) {
            action.setMinWidth(0);
            action.setMinimumWidth(0);
            action.setSingleLine(true);
            action.setEllipsize(android.text.TextUtils.TruncateAt.END);
            action.setTextSize(11.5f);
            action.setPadding(ui.dp(3), ui.dp(6), ui.dp(3), ui.dp(6));
        }
        topAppear.setOnClickListener(v->showOnlineRank("appearances"));
        clean.setOnClickListener(v->showOnlineRank("clean_sheets"));
        saves.setOnClickListener(v->showOnlineRank("saves"));
        cards.setOnClickListener(v->showOnlineRank("yellow_cards"));
        redCards.setOnClickListener(v->showOnlineRank("red_cards"));
        LinearLayout rankActions2=ui.hbox();
        rankActions2.addView(topAppear,ui.weight(1,0));rankActions2.addView(clean,ui.weight(1,6));rankActions2.addView(saves,ui.weight(1,6));
        playerStats.addView(rankActions2,ui.margins(0,6,0,0));
        playerStats.addView(cards,ui.margins(0,6,0,0));playerStats.addView(redCards,ui.margins(0,6,0,0));
        page.addView(playerStats,ui.margins(0,10,0,0));
        LinearLayout transferPanel=ui.section("BURSA TRANSFER LIGA ONLINE","Penawaran antarklub · diproses server");
        transferPanel.addView(ui.text("Ajukan pemain dari skuad Master League atau tinjau penawaran yang masuk. Transfer berlaku setelah klub tujuan menyetujui.",11,ui.MUTED,false));
        android.widget.Button manageTransfers=ui.accentButton("Buka bursa transfer online");
        transferPanel.addView(manageTransfers,ui.margins(0,10,0,0));
        manageTransfers.setOnClickListener(v->openOnlineTransferMarket(manageTransfers));
        page.addView(transferPanel,ui.margins(0,10,0,0));
        page.addView(playTogetherPanel(),ui.margins(0,10,0,0));
        refresh.setOnClickListener(v->loadOnlineLeagueDashboard(status,totals,league,table,fixtures,awards,performance,seasonHistory));
        register.setOnClickListener(v->selectOfficialOnlineClub(status,register,totals,league,table,fixtures,awards,performance,seasonHistory));
        calendar.setOnClickListener(v->showOnlineSeasonCalendar());
        loadOnlineLeagueDashboard(status,totals,league,table,fixtures,awards,performance,seasonHistory);
        return wrap(page);
    }

    private View allRankLeaderboardPanel() {
        LinearLayout panel=ui.section("PERINGKAT GLOBAL","All Rank · poin kompetitif bulanan");
        TextView status=ui.text("Memuat peringkat global…",12,ui.MUTED,false);
        TextView rows=ui.text("Menyiapkan klasemen…",12,ui.TEXT,false);
        rows.setLineSpacing(ui.dp(4),1f);
        android.widget.Button refresh=ui.button("Perbarui peringkat",false);
        panel.addView(status,ui.margins(0,8,0,0));
        panel.addView(rows,ui.margins(0,10,0,0));
        panel.addView(refresh,ui.margins(0,10,0,0));
        refresh.setOnClickListener(v->loadAllRankLeaderboard(status,rows,refresh));
        loadAllRankLeaderboard(status,rows,refresh);
        return panel;
    }

    private void loadAllRankLeaderboard(TextView status,TextView rows,android.widget.Button refresh) {
        NativeBackendConfig cfg=NativeBackendConfig.fromBuildConfig();
        if(!KxAccount.hasLogin(a)){status.setText("Login akun KeeyX untuk melihat peringkat global.");rows.setText("");refresh.setEnabled(false);return;}
        refresh.setEnabled(false);refresh.setText("Memuat…");
        leagueExecutor.execute(()->{
            try {
                String token=prepareOnlineTokenOnWorker(cfg);
                JSONObject result=new NativeOnlineApiClient(cfg.apiBaseUrl).allRankLeaderboard(token,"");
                JSONArray leaderboard=result==null?null:result.optJSONArray("leaderboard");
                JSONObject mine=result==null?null:result.optJSONObject("me");
                String period=result==null?"":result.optString("period","");
                String reset=result==null?"":result.optString("next_reset_at","");
                StringBuilder text=new StringBuilder();
                if(leaderboard==null||leaderboard.length()==0)text.append("Belum ada hasil All Rank pada periode ini.");
                else for(int i=0;i<leaderboard.length()&&i<20;i++){
                    JSONObject row=leaderboard.optJSONObject(i);if(row==null)continue;
                    int rank=row.optInt("rank",i+1),points=row.optInt("points"),played=row.optInt("played");
                    String club=row.optString("club_name","Klub");
                    text.append(String.format(Locale.US,"%02d  %s\n",rank,club));
                    text.append("     ").append(points).append(" poin · ").append(played).append(" laga")
                        .append(" · W ").append(row.optInt("won")).append(" / D ").append(row.optInt("drawn"))
                        .append(" / L ").append(row.optInt("lost"))
                        .append(" · GD ").append(row.optInt("goal_difference")).append("\n");
                }
                if(mine!=null){
                    text.append("\nPOSISI KLUBMU\n").append("#").append(mine.optInt("rank"))
                        .append(" · ").append(mine.optString("club_name","Klub"))
                        .append(" · ").append(mine.optInt("points")).append(" poin");
                }else text.append("\nKlubmu belum memiliki hasil terverifikasi pada periode ini.");
                String summary="Periode "+(period.isEmpty()?"bulan berjalan":period)
                    +(reset.isEmpty()?"":" · reset berikutnya "+reset);
                String output=text.toString();
                leagueMain.post(()->{
                    if(!KxDialog.alive(a))return;
                    status.setText(summary);rows.setText(output);refresh.setEnabled(true);refresh.setText("Perbarui peringkat");
                });
            }catch(Exception e){
                String message="Peringkat global belum dapat dimuat: "+GameLabels.msg(e);
                leagueMain.post(()->{
                    if(!KxDialog.alive(a))return;
                    status.setText(message);rows.setText("");refresh.setEnabled(true);refresh.setText("Coba lagi");
                });
            }
        });
    }

    /** Tab Beranda › Online: semua mode main bersama. */
    /** Legacy Online shortcut is a gateway only; X LEAGUE and X MAJESTY keep independent dashboards. */
    private View onlineScreen() {
        LinearLayout page = newPage();
        addPageIntro(page, "X UNIVERSE / ONLINE WORLDS", "Pilih Dunia Online",
                "Pilih kompetisi resmi X League atau peringkat global X Majesty. Keduanya memiliki progres dan dashboard terpisah.",
                "2 DUNIA");

        LinearLayout league = ui.vbox();
        league.addView(menuTile("trophy", "X LEAGUE",
                "Kompetisi resmi berbasis server: registrasi klub, jadwal, klasemen, dan musim.",
                true, v -> shell.open("league", "Beranda")));

        LinearLayout majesty = ui.vbox();
        majesty.addView(menuTile("starf", "X MAJESTY",
                "Peringkat global berbasis poin kompetitif, statistik, dan riwayat musim.",
                false, v -> shell.open("majesty", "Beranda")));

        page.addView(ui.columns(land, new float[]{1f, 1f}, league, majesty),
                ui.margins(0, 0, 0, 12));

        LinearLayout note = ui.section("PROGRES TERPISAH", null);
        note.addView(ui.text("X League memakai data kompetisi server. X Majesty memakai poin dan peringkat global. Keduanya tidak mengubah karier Offline atau file .Xsave.",
                12, ui.MUTED, false));
        page.addView(note);
        return wrap(page);
    }

    /** All Rank mandiri: klub/30 pemain resmi dan susunan 11+13 terpisah dari Online League. */
    private View allRankPanel() {
        LinearLayout panel=ui.section("ALL RANK","Peringkat global berbasis poin kompetitif");
        panel.addView(ui.text("Pilih klub resmi dan susun 11 pemain utama + 13 cadangan. Hasil pertandingan menambah poin peringkat; tidak ada taruhan atau pemotongan GM per pertandingan.",11,ui.MUTED,false));
        TextView status=ui.text("Memeriksa profil All Rank…",12,ui.MUTED,false);
        panel.addView(status,ui.margins(0,8,0,0));
        LinearLayout actions=ui.hbox();
        android.widget.Button setup=ui.button("Pilih klub resmi",false);
        android.widget.Button play=ui.accentButton("Main All Rank");
        setup.setOnClickListener(v->setupAllRankProfile(status,setup));
        play.setOnClickListener(v->startAllRank(status,play));
        actions.addView(setup,ui.weight(1,0));
        actions.addView(play,ui.weight(1,8));
        panel.addView(actions,ui.margins(0,10,0,0));
        loadAllRankProfileStatus(status);
        return panel;
    }

    private void loadAllRankProfileStatus(TextView status) {
        NativeBackendConfig cfg=NativeBackendConfig.fromBuildConfig();
        if(!KxAccount.hasLogin(a)){status.setText("Login akun KeeyX untuk mengaktifkan All Rank.");return;}
        leagueExecutor.execute(()->{
            try {
                String token=prepareOnlineTokenOnWorker(cfg);
                JSONObject profile=new NativeOnlineApiClient(cfg.apiBaseUrl).allRankProfile(token);
                String message=profile==null?"Belum ada klub All Rank. Pilih klub resmi terlebih dahulu.":
                    profile.optString("club_name","Klub resmi")+" · "+profile.optInt("player_count")+" pemain resmi tersimpan.";
                leagueMain.post(()->{if(KxDialog.alive(a))status.setText(message);});
            } catch(Exception e) {
                String message="Profil All Rank belum dapat dimuat: "+GameLabels.msg(e);
                leagueMain.post(()->{if(KxDialog.alive(a))status.setText(message);});
            }
        });
    }

    private void setupAllRankProfile(TextView status,android.widget.Button button) {
        NativeBackendConfig cfg=NativeBackendConfig.fromBuildConfig();
        if(!KxAccount.hasLogin(a)){status.setText("Login akun KeeyX terlebih dahulu untuk memilih klub All Rank.");toast("Login akun KeeyX terlebih dahulu.");return;}
        button.setEnabled(false);button.setText("Memuat klub…");
        leagueExecutor.execute(()->{
            try {
                String token=prepareOnlineTokenOnWorker(cfg);
                NativeOnlineApiClient api=new NativeOnlineApiClient(cfg.apiBaseUrl);
                JSONArray clubs=api.onlineCatalogClubs(token);
                ArrayList<JSONObject> choices=new ArrayList<>();ArrayList<String> labels=new ArrayList<>();
                for(int i=0;clubs!=null&&i<clubs.length();i++){
                    JSONObject club=clubs.optJSONObject(i);if(club==null)continue;
                    String id=club.optString("club_id",""),name=club.optString("club_name","");
                    if(id.isEmpty()||name.isEmpty()||club.optInt("player_count")<30)continue;
                    choices.add(club);labels.add(name+" · 30 pemain");
                }
                leagueMain.post(()->{
                    button.setEnabled(true);button.setText("Pilih klub resmi");
                    if(choices.isEmpty()){status.setText("Katalog resmi belum menyediakan klub dengan 30 pemain tervalidasi.");return;}
                    new KxDialog(a).setTitle("PILIH KLUB ALL RANK")
                        .setMessage("Roster 30 pemain diambil dan diverifikasi server. Ini tidak mengubah klub atau save Offline.")
                        .setItems(labels.toArray(new String[0]),(d,w)->{
                            if(w<0||w>=choices.size())return;
                            JSONObject chosen=choices.get(w);
                            button.setEnabled(false);button.setText("Menyimpan…");
                            leagueExecutor.execute(()->{
                                try {
                                    JSONObject saved=api.saveAllRankProfile(token,chosen.optString("club_id",""));
                                    JSONObject profile=api.allRankProfile(token);
                                    String msg=profile==null?"Profil tersimpan, tetapi roster belum dapat dimuat.":
                                        profile.optString("club_name",chosen.optString("club_name"))+" · "+profile.optInt("player_count")+" pemain resmi siap.";
                                    leagueMain.post(()->{button.setEnabled(true);button.setText("Pilih klub resmi");status.setText(msg);});
                                } catch(Exception e){String msg="Gagal menyimpan klub: "+GameLabels.msg(e);
                                    leagueMain.post(()->{button.setEnabled(true);button.setText("Pilih klub resmi");status.setText(msg);});}
                            });
                        }).setNegativeButton("Batal",null).show();
                });
            } catch(Exception e){String msg=GameLabels.msg(e);leagueMain.post(()->{
                button.setEnabled(true);button.setText("Pilih klub resmi");status.setText("Katalog gagal dimuat: "+msg);
            });}
        });
    }

    private void startAllRank(TextView status,android.widget.Button button) {
        NativeBackendConfig cfg=NativeBackendConfig.fromBuildConfig();
        if(!KxAccount.hasLogin(a)){status.setText("Login akun KeeyX terlebih dahulu untuk bermain All Rank.");toast("Login akun KeeyX terlebih dahulu.");return;}
        button.setEnabled(false);button.setText("Memuat roster…");
        leagueExecutor.execute(()->{
            try {
                String token=prepareOnlineTokenOnWorker(cfg);
                JSONObject profile=new NativeOnlineApiClient(cfg.apiBaseUrl).allRankProfile(token);
                JSONArray players=profile==null?null:profile.optJSONArray("players");
                if(players==null||players.length()!=30)throw new IllegalStateException("Pilih klub resmi All Rank terlebih dahulu; roster server harus berisi 30 pemain.");
                ArrayList<String> keys=new ArrayList<>(),labels=new ArrayList<>();
                for(int i=0;i<players.length();i++){
                    JSONObject row=players.optJSONObject(i);
                    if(row==null)throw new IllegalStateException("Data roster resmi rusak.");
                    String card=row.optString("card_id",""),serial=row.optString("serial_id","");
                    JSONObject player=row.optJSONObject("player");
                    if(card.isEmpty()||serial.isEmpty()||player==null)throw new IllegalStateException("Identitas pemain resmi tidak valid.");
                    keys.add(card+":"+serial);
                    labels.add(player.optString("name",player.optString("short_name","Pemain "+(i+1)))+" · "+player.optString("position", "Resmi"));
                }
                leagueMain.post(()->{
                    button.setEnabled(true);button.setText("Main All Rank");
                    chooseAllRankStartingXi(token,profile.optString("club_name","Klub resmi"),keys,labels);
                });
            }catch(Exception e){String msg=GameLabels.msg(e);leagueMain.post(()->{
                button.setEnabled(true);button.setText("Main All Rank");status.setText(msg);
            });}
        });
    }

    private void chooseAllRankStartingXi(String token,String clubName,ArrayList<String> keys,ArrayList<String> labels) {
        final boolean[] checked=new boolean[keys.size()];
        new KxDialog(a).setTitle("ALL RANK · STARTING XI")
            .setMessage(clubName+"\nPilih tepat 11 pemain utama dari roster resmi 30 pemain.")
            .setMultiChoiceItems(labels.toArray(new String[0]),checked,(d,w,selected)->checked[w]=selected)
            .setNegativeButton("Batal",null)
            .setPositiveButton("Lanjut", (d,w)->{
                JSONArray xi=new JSONArray();java.util.HashSet<String> used=new java.util.HashSet<>();
                for(int i=0;i<checked.length;i++)if(checked[i]){xi.put(keys.get(i));used.add(keys.get(i));}
                if(xi.length()!=11){toast("Pilih tepat 11 pemain utama.");return;}
                chooseAllRankBench(token,clubName,keys,labels,xi,used);
            }).show();
    }

    private void chooseAllRankBench(String token,String clubName,ArrayList<String> keys,ArrayList<String> labels,
            JSONArray xi,java.util.Set<String> used) {
        ArrayList<String> benchKeys=new ArrayList<>(),benchLabels=new ArrayList<>();
        for(int i=0;i<keys.size();i++)if(!used.contains(keys.get(i))){benchKeys.add(keys.get(i));benchLabels.add(labels.get(i));}
        final boolean[] checked=new boolean[benchKeys.size()];
        new KxDialog(a).setTitle("ALL RANK · CADANGAN")
            .setMessage("Pilih tepat 13 pemain cadangan dari sisa roster.")
            .setMultiChoiceItems(benchLabels.toArray(new String[0]),checked,(d,w,selected)->checked[w]=selected)
            .setNegativeButton("Kembali",(d,w)->chooseAllRankStartingXi(token,clubName,keys,labels))
            .setPositiveButton("Mulai pertandingan",(d,w)->{
                JSONArray bench=new JSONArray();for(int i=0;i<checked.length;i++)if(checked[i])bench.put(benchKeys.get(i));
                if(bench.length()!=13){toast("Pilih tepat 13 pemain cadangan.");return;}
                JSONObject tactics=new JSONObject();
                try{tactics.put("f",TacticsStore.formation(a,true));tactics.put("s",TacticsStore.style(a,true));}
                catch(org.json.JSONException e){toast(GameLabels.msg(e));return;}
                startAllRankQueue(token,xi,bench,tactics);
            }).show();
    }

    private void startAllRankQueue(String token,JSONArray xi,JSONArray bench,JSONObject tactics) {
        onlineCancel=false;
        final AlertDialog wait=new KxDialog(a).setTitle("ALL RANK · POIN KOMPETITIF")
            .setMessage("Mencari lawan untuk peringkat global. Tidak ada taruhan atau pemotongan saldo GM per pertandingan.")
            .setNegativeButton("Batal",(d,w)->onlineCancel=true).setCancelable(false).show();
        new Thread(()->{
            NativeOnlineApiClient api=new NativeOnlineApiClient(NativeBackendConfig.fromBuildConfig().apiBaseUrl);
            try{
                NativeOnlineApiClient.Match found=api.joinAllRank(token,xi,bench,tactics,false);
                long deadline=System.currentTimeMillis()+40000;
                while(found==null&&!onlineCancel&&System.currentTimeMillis()<deadline){Thread.sleep(2000);found=api.poll(token);}
                if(found==null){try{api.leave(token);}catch(Exception ignored){}
                    boolean cancelled=onlineCancel;a.runOnUiThread(()->{KxDialog.close(wait);if(!cancelled)toast("Lawan belum tersedia. Tidak ada saldo GM yang dipotong; coba lagi nanti.");});return;}
                final NativeOnlineApiClient.Match match=found;
                LocalMatch.Outcome outcome=LocalMatch.resolve(match.home,match.away,match.iAmHome);
                outcome.verified=true;JSONArray goals=new JSONArray();
                for(MatchEngine.Goal goal:outcome.result.goals){
                    JSONObject item=new JSONObject().put("s",goal.side).put("m",goal.minute).put("p",stripSide(goal.scorer));
                    item.put("a",goal.assist==null?JSONObject.NULL:stripSide(goal.assist));goals.put(item);
                }
                String reportStatus=api.report(token,match.id,goals);
                a.runOnUiThread(()->{KxDialog.close(wait);onlineMode=true;
                    if("done".equals(reportStatus))toast("Hasil All Rank diverifikasi dan poin peringkat diperbarui.");
                    else toast("Hasil All Rank menunggu laporan lawan untuk verifikasi poin.");
                    watchLocal(outcome);
                });
            }catch(Exception e){String msg=GameLabels.msg(e);a.runOnUiThread(()->{KxDialog.close(wait);toast("All Rank: "+msg);});}
        },"keeyx-all-rank").start();
    }

    /** Pilih klub dan skuad dari katalog resmi server; tidak menyentuh save Offline. */
    private void selectOfficialOnlineClub(TextView status,android.widget.Button button,TextView totals,
            TextView league,TextView table,TextView fixtures,TextView awards,TextView performance,TextView seasonHistory) {
        if(!KxAccount.hasLogin(a)){status.setText("Login akun KeeyX terlebih dahulu.");return;}
        final NativeBackendConfig cfg=NativeBackendConfig.fromBuildConfig();
        button.setEnabled(false);button.setText("Memuat klub resmi...");
        leagueExecutor.execute(()->{
            try {
                String token=prepareOnlineTokenOnWorker(cfg);
                NativeOnlineApiClient api=new NativeOnlineApiClient(cfg.apiBaseUrl);
                JSONArray clubs=api.onlineCatalogClubs(token);
                ArrayList<JSONObject> available=new ArrayList<>();ArrayList<String> labels=new ArrayList<>();
                for(int i=0;clubs!=null&&i<clubs.length();i++){
                    JSONObject club=clubs.optJSONObject(i);if(club==null)continue;
                    String id=club.optString("club_id",""),name=club.optString("club_name","");
                    if(id.isEmpty()||name.isEmpty()||club.optInt("player_count")<30)continue;
                    available.add(club);labels.add(name+" · 30 pemain resmi");
                }
                leagueMain.post(()->{
                    button.setEnabled(true);button.setText("Daftar Liga Online");
                    if(available.isEmpty()){
                        status.setText("Katalog klub resmi belum tersedia atau belum memiliki 30 pemain tervalidasi. Pendaftaran ditahan; tidak memakai data .Xsave Offline.");
                        return;
                    }
                    new KxDialog(a).setTitle("PILIH KLUB RESMI").setMessage("Pilih klub dari katalog server KeeyX. Skuad Online akan dibuat server dan terpisah dari Offline.")
                        .setItems(labels.toArray(new String[0]),(d,w)->{
                            if(w<0||w>=available.size())return;
                            registerOfficialOnlineClub(status,button,totals,league,table,fixtures,awards,performance,seasonHistory,
                                token,available.get(w));
                        }).setNegativeButton("Batal",null).show();
                });
            }catch(Exception e){String msg=e.getMessage()==null?"Gagal memuat katalog resmi":e.getMessage();
                leagueMain.post(()->{button.setEnabled(true);button.setText("Daftar Liga Online");status.setText(msg);});}
        });
    }

    private void registerOfficialOnlineClub(TextView status,android.widget.Button button,TextView totals,
            TextView league,TextView table,TextView fixtures,TextView awards,TextView performance,TextView seasonHistory,
            String token,JSONObject club) {
        final String clubId=club.optString("club_id",""),clubName=club.optString("club_name","");
        if(clubId.isEmpty()||clubName.isEmpty()){status.setText("Identitas klub resmi tidak valid.");return;}
        button.setEnabled(false);button.setText("Memuat roster resmi...");
        status.setText("Mengambil katalog pemain resmi untuk klub terpilih.");
        leagueExecutor.execute(()->{
            try {
                NativeOnlineApiClient api=new NativeOnlineApiClient(NativeBackendConfig.fromBuildConfig().apiBaseUrl);
                JSONObject catalog=api.officialPlayers(token,clubId,"");
                JSONArray rows=catalog==null?null:catalog.optJSONArray("players");
                ArrayList<String> keys=new ArrayList<>(),labels=new ArrayList<>();
                for(int i=0;rows!=null&&i<rows.length();i++){
                    JSONObject row=rows.optJSONObject(i);if(row==null)continue;
                    String card=row.optString("card_id",""),serial=row.optString("serial_id","");
                    JSONObject player=row.optJSONObject("player");
                    if(player==null)player=row; // catalog endpoint returns flat player identity/name fields
                    if(card.isEmpty()||serial.isEmpty()||!clubId.equals(row.optString("club_id",clubId)))continue;
                    keys.add(card+":"+serial);
                    labels.add(player.optString("name",player.optString("short_name","Pemain"))+
                        " · "+player.optString("position","Resmi"));
                }
                leagueMain.post(()->{
                    button.setEnabled(true);button.setText("Daftar Liga Online");
                    if(keys.size()<30){
                        status.setText("Katalog klub ini hanya menyediakan "+keys.size()+
                            " pemain valid. Registrasi membutuhkan tepat 30 pemain resmi; pendaftaran belum dikirim.");
                        return;
                    }
                    chooseOfficialLeagueSquad(status,button,totals,league,table,fixtures,awards,performance,
                        seasonHistory,token,clubId,clubName,keys,labels);
                });
            }catch(Exception e){
                String msg=e.getMessage()==null?"Gagal memuat roster resmi":e.getMessage();
                leagueMain.post(()->{button.setEnabled(true);button.setText("Daftar Liga Online");
                    status.setText("Roster resmi gagal dimuat: "+msg);});
            }
        });
    }

    private void chooseOfficialLeagueSquad(TextView status,android.widget.Button button,TextView totals,
            TextView league,TextView table,TextView fixtures,TextView awards,TextView performance,TextView seasonHistory,
            String token,String clubId,String clubName,ArrayList<String> catalogKeys,ArrayList<String> catalogLabels) {
        final boolean[] checked=new boolean[catalogKeys.size()];
        new KxDialog(a).setTitle("X LEAGUE · SKUAD 30 PEMAIN")
            .setMessage(clubName+"\nPilih tepat 30 pemain dari katalog resmi server. Data pemain diambil dan divalidasi server.")
            .setMultiChoiceItems(catalogLabels.toArray(new String[0]),checked,(d,w,selected)->checked[w]=selected)
            .setNegativeButton("Batal",null)
            .setPositiveButton("Lanjut",(d,w)->{
                ArrayList<String> squadKeys=new ArrayList<>(),squadLabels=new ArrayList<>();
                for(int i=0;i<checked.length;i++)if(checked[i]){
                    squadKeys.add(catalogKeys.get(i));squadLabels.add(catalogLabels.get(i));
                }
                if(squadKeys.size()!=30){toast("Pilih tepat 30 pemain untuk skuad X LEAGUE.");return;}
                chooseOfficialLeagueStartingXi(status,button,totals,league,table,fixtures,awards,performance,
                    seasonHistory,token,clubId,clubName,squadKeys,squadLabels);
            }).show();
    }

    private void chooseOfficialLeagueStartingXi(TextView status,android.widget.Button button,TextView totals,
            TextView league,TextView table,TextView fixtures,TextView awards,TextView performance,TextView seasonHistory,
            String token,String clubId,String clubName,ArrayList<String> squadKeys,ArrayList<String> squadLabels) {
        final boolean[] checked=new boolean[squadKeys.size()];
        new KxDialog(a).setTitle("X LEAGUE · STARTING XI")
            .setMessage("Pilih tepat 11 pemain utama dari skuad 30 pemain.")
            .setMultiChoiceItems(squadLabels.toArray(new String[0]),checked,(d,w,selected)->checked[w]=selected)
            .setNegativeButton("Kembali",(d,w)->chooseOfficialLeagueSquad(status,button,totals,league,table,
                fixtures,awards,performance,seasonHistory,token,clubId,clubName,squadKeys,squadLabels))
            .setPositiveButton("Lanjut",(d,w)->{
                ArrayList<String> starters=new ArrayList<>(),remainingKeys=new ArrayList<>(),remainingLabels=new ArrayList<>();
                for(int i=0;i<checked.length;i++){
                    if(checked[i])starters.add(squadKeys.get(i));
                    else {remainingKeys.add(squadKeys.get(i));remainingLabels.add(squadLabels.get(i));}
                }
                if(starters.size()!=11){toast("Pilih tepat 11 pemain utama.");return;}
                chooseOfficialLeagueBench(status,button,totals,league,table,fixtures,awards,performance,
                    seasonHistory,token,clubId,clubName,squadKeys,squadLabels,starters,remainingKeys,remainingLabels);
            }).show();
    }

    private void chooseOfficialLeagueBench(TextView status,android.widget.Button button,TextView totals,
            TextView league,TextView table,TextView fixtures,TextView awards,TextView performance,TextView seasonHistory,
            String token,String clubId,String clubName,ArrayList<String> squadKeys,ArrayList<String> squadLabels,
            ArrayList<String> starters,ArrayList<String> remainingKeys,ArrayList<String> remainingLabels) {
        final boolean[] checked=new boolean[remainingKeys.size()];
        new KxDialog(a).setTitle("X LEAGUE · 13 CADANGAN")
            .setMessage("Pilih tepat 13 pemain cadangan dari 19 pemain skuad yang tersisa.\nBiaya registrasi X LEAGUE: 25 juta GM per klub per musim.")
            .setMultiChoiceItems(remainingLabels.toArray(new String[0]),checked,(d,w,selected)->checked[w]=selected)
            .setNegativeButton("Kembali",(d,w)->chooseOfficialLeagueStartingXi(status,button,totals,league,
                table,fixtures,awards,performance,seasonHistory,token,clubId,clubName,squadKeys,squadLabels))
            .setPositiveButton("Daftarkan klub",(d,w)->{
                JSONArray matchdayKeys=new JSONArray();
                for(String key:starters)matchdayKeys.put(key);
                int count=0;
                for(int i=0;i<checked.length;i++)if(checked[i]){matchdayKeys.put(remainingKeys.get(i));count++;}
                if(count!=13){toast("Pilih tepat 13 pemain cadangan.");return;}
                submitOfficialLeagueRegistration(status,button,totals,league,table,fixtures,awards,performance,
                    seasonHistory,token,clubId,clubName,squadKeys,matchdayKeys);
            }).show();
    }

    private void submitOfficialLeagueRegistration(TextView status,android.widget.Button button,TextView totals,
            TextView league,TextView table,TextView fixtures,TextView awards,TextView performance,TextView seasonHistory,
            String token,String clubId,String clubName,ArrayList<String> squadKeys,JSONArray matchdayKeys) {
        JSONArray squad=new JSONArray();for(String key:squadKeys)squad.put(key);
        button.setEnabled(false);button.setText("Mendaftarkan...");
        status.setText("Mengirim skuad 30 pemain dan matchday 11+13 ke server KeeyX.");
        leagueExecutor.execute(()->{
            try {
                NativeOnlineApiClient api=new NativeOnlineApiClient(NativeBackendConfig.fromBuildConfig().apiBaseUrl);
                JSONObject result=api.registerLeague(token,clubId,clubName,squad,matchdayKeys);
                String message=result.optBoolean("already_registered")?"Akun sudah terdaftar di liga aktif.":
                    "Pendaftaran berhasil. Divisi "+result.optInt("division")+".";
                leagueMain.post(()->{button.setEnabled(true);button.setText("Daftar Liga Online");status.setText(message);
                    loadOnlineLeagueDashboard(status,totals,league,table,fixtures,awards,performance,seasonHistory);});
            }catch(Exception e){
                String msg=e.getMessage()==null?"Pendaftaran gagal":e.getMessage();
                leagueMain.post(()->{button.setEnabled(true);button.setText("Daftar Liga Online");
                    status.setText("Pendaftaran gagal: "+msg);});
            }
        });
    }

    /** UI native bursa transfer Liga Online; semua perubahan skuad tetap dilakukan server. */
    private void openOnlineTransferMarket(android.widget.Button trigger) {
        if(!KxAccount.hasLogin(a)){new KxDialog(a).setTitle("BURSA TRANSFER ONLINE").setMessage("Login akun KeeyX terlebih dahulu.").setPositiveButton("Tutup",null).show();return;}
        final NativeBackendConfig cfg=NativeBackendConfig.fromBuildConfig();
        trigger.setEnabled(false);trigger.setText("Memuat bursa...");
        leagueExecutor.execute(()->{
            try {
                String token=prepareOnlineTokenOnWorker(cfg);
                NativeOnlineApiClient api=new NativeOnlineApiClient(cfg.apiBaseUrl);
                JSONObject mine=api.myLeagues(token);JSONArray leagues=mine.optJSONArray("leagues");
                JSONObject chosen=leagues!=null&&leagues.length()>0?leagues.optJSONObject(0):null;
                if(chosen==null)throw new IllegalStateException("Daftar Liga Online terlebih dahulu.");
                String seasonId=chosen.optString("season_id","");
                if(!seasonId.matches("[0-9a-fA-F-]{36}"))throw new IllegalStateException("Musim liga tidak valid.");
                JSONObject standings=api.leagueStandings(token,seasonId);
                JSONArray clubs=standings.optJSONArray("standings");
                JSONArray offers=api.incomingLeagueTransferOffers(token,seasonId);
                JSONObject budget=api.leagueTransferBudget(token,seasonId); long balance=budget.optLong("balance",0);
                leagueMain.post(()->{
                    trigger.setEnabled(true);trigger.setText("Buka bursa transfer online");
                    showOnlineTransferMenu(token,seasonId,clubs,offers,balance);
                });
            }catch(Exception e){String msg=e.getMessage()==null?"Gagal memuat bursa":e.getMessage();leagueMain.post(()->{
                trigger.setEnabled(true);trigger.setText("Buka bursa transfer online");
                new KxDialog(a).setTitle("BURSA TRANSFER").setMessage(msg).setPositiveButton("Tutup",null).show();
            });}
        });
    }

    private void showOnlineTransferMenu(String token,String seasonId,JSONArray clubs,JSONArray offers,long balance) {
        int incoming=offers==null?0:offers.length();
        String[] actions={"Ajukan transfer pemain", "Penawaran masuk ("+incoming+")", "Riwayat transfer musim ini"};
        new KxDialog(a).setTitle("BURSA TRANSFER LIGA ONLINE")
            .setMessage("Anggaran klub online: "+balance+" KX\nBiaya transfer dibayar klub tujuan dan diterima klub asal setelah penawaran disetujui. Save Master League offline tetap utuh.")
            .setItems(actions,(d,w)->{
                if(w==0)showOnlineTransferTarget(token,seasonId,clubs);
                else if(w==1)showIncomingOnlineOffers(token,seasonId,offers);
                else loadOnlineTransferHistory(token,seasonId);
            }).setNegativeButton("Tutup",null).show();
    }

    private void showOnlineTransferTarget(String token,String seasonId,JSONArray clubs) {
        if(clubs==null||clubs.length()==0){new KxDialog(a).setTitle("KLUB TUJUAN").setMessage("Daftar klub belum tersedia.").setPositiveButton("Tutup",null).show();return;}
        ArrayList<JSONObject> targets=new ArrayList<>();ArrayList<String> labels=new ArrayList<>();
        String own=KxAccount.accountId(a);
        for(int i=0;i<clubs.length();i++){JSONObject c=clubs.optJSONObject(i);if(c==null)continue;
            long id=c.optLong("account_id",0);if(id<=0||String.valueOf(id).equals(own))continue;targets.add(c);
            labels.add(c.optString("club_name","Klub")+" · "+c.optInt("points")+" poin");}
        if(targets.isEmpty()){new KxDialog(a).setTitle("KLUB TUJUAN").setMessage("Belum ada klub tujuan yang tersedia.").setPositiveButton("Tutup",null).show();return;}
        new KxDialog(a).setTitle("PILIH KLUB TUJUAN").setItems(labels.toArray(new String[0]),(d,w)->{
            if(w>=0&&w<targets.size())showOnlineTransferPlayer(token,seasonId,targets.get(w));
        }).setNegativeButton("Batal",null).show();
    }

    private void showOnlineTransferPlayer(String token,String seasonId,JSONObject target) {
        leagueExecutor.execute(()->{
            try {
                NativeOnlineApiClient api=new NativeOnlineApiClient(NativeBackendConfig.fromBuildConfig().apiBaseUrl);
                JSONObject ownRoster=api.leagueRoster(token,seasonId);
                JSONArray players=ownRoster.optJSONArray("players");
                ArrayList<String> labels=new ArrayList<>();ArrayList<String> keys=new ArrayList<>();
                if(players!=null)for(int i=0;i<players.length();i++){
                    JSONObject entry=players.optJSONObject(i);if(entry==null)continue;
                    JSONObject p=entry.optJSONObject("player");if(p==null)p=new JSONObject();
                    String card=entry.optString("card_id",""),serial=entry.optString("serial_id","");
                    if(card.isEmpty()||serial.isEmpty())continue;
                    String name=p.optString("name",p.optString("short_name","Pemain"));
                    keys.add(card+":"+serial);labels.add(name+" · skuad Online");
                }
                leagueMain.post(()->{
                    if(keys.isEmpty()){new KxDialog(a).setTitle("SKUAD ONLINE KOSONG")
                        .setMessage("Server belum memiliki roster Online untuk musim ini. Save Offline tidak digunakan.")
                        .setPositiveButton("Tutup",null).show();return;}
                    String targetName=target.optString("club_name","Klub tujuan");
                    new KxDialog(a).setTitle("PILIH PEMAIN · "+targetName)
                        .setMessage("Sumber pemain adalah skuad Online yang tersimpan di server.")
                        .setItems(labels.toArray(new String[0]),(d,w)->{
                            if(w<0||w>=keys.size())return;
                            showOnlineTransferFee(token,seasonId,target.optLong("account_id",0),
                                keys.get(w),labels.get(w),targetName);
                        }).setNegativeButton("Batal",null).show();
                });
            }catch(Exception e){String msg=e.getMessage()==null?"Gagal memuat skuad Online":e.getMessage();
                leagueMain.post(()->new KxDialog(a).setTitle("SKUAD ONLINE")
                    .setMessage(msg).setPositiveButton("Tutup",null).show());}
        });
    }

    private void showOnlineTransferFee(String token,String seasonId,long target,String playerKey,String playerName,String clubName) {
        LinearLayout form=ui.vbox();
        form.addView(ui.text("Masukkan biaya transfer dalam KX. Isi 0 untuk transfer gratis.",12,ui.MUTED,false));
        EditText feeInput=new EditText(a);ui.styleInput(feeInput);feeInput.setSingleLine(true);feeInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);feeInput.setHint("Biaya transfer (KX)");feeInput.setText("0");
        form.addView(feeInput,ui.margins(0,10,0,0));
        new KxDialog(a).setTitle("NEGOSIASI BIAYA TRANSFER").setView(form).setNegativeButton("Batal",null).setPositiveButton("Kirim penawaran",(d,w)->{
            try { long fee=Long.parseLong(feeInput.getText().toString().trim()); if(fee<0||fee>1000000000L)throw new IllegalArgumentException();
                submitOnlineTransfer(token,seasonId,target,playerKey,playerName,clubName,fee);
            } catch(Exception ex){new KxDialog(a).setTitle("BIAYA TIDAK VALID").setMessage("Masukkan angka 0 sampai 1.000.000.000 KX.").setPositiveButton("Tutup",null).show();}
        }).show();
    }

    private void submitOnlineTransfer(String token,String seasonId,long target,String playerKey,String playerName,String clubName,long transferFee) {
        leagueExecutor.execute(()->{try{NativeOnlineApiClient api=new NativeOnlineApiClient(NativeBackendConfig.fromBuildConfig().apiBaseUrl);
            JSONObject result=api.proposeLeagueTransfer(token,seasonId,target,playerKey,transferFee);JSONObject offer=result.optJSONObject("offer");
            String id=offer==null?"":offer.optString("id","");leagueMain.post(()->new KxDialog(a).setTitle("PENAWARAN TERKIRIM")
                .setMessage(playerName+" ditawarkan ke "+clubName+". Biaya: "+transferFee+" KX\nPenawaran: "+id+"\nSkuad dan anggaran berubah setelah disetujui.")
                .setPositiveButton("Tutup",null).show());
        }catch(Exception e){String msg=e.getMessage()==null?"Transfer gagal":e.getMessage();leagueMain.post(()->new KxDialog(a).setTitle("TRANSFER GAGAL").setMessage(msg).setPositiveButton("Tutup",null).show());}});
    }

    private void showIncomingOnlineOffers(String token,String seasonId,JSONArray offers) {
        if(offers==null||offers.length()==0){new KxDialog(a).setTitle("PENAWARAN MASUK").setMessage("Tidak ada penawaran yang menunggu keputusan.").setPositiveButton("Tutup",null).show();return;}
        ArrayList<JSONObject> items=new ArrayList<>();ArrayList<String> labels=new ArrayList<>();
        for(int i=0;i<offers.length();i++){JSONObject o=offers.optJSONObject(i);if(o==null)continue;items.add(o);
            labels.add(o.optString("player_key","Pemain")+" · dari "+o.optString("from_club","Klub")+" · sampai "+o.optString("expires_at",""));}
        new KxDialog(a).setTitle("PENAWARAN MASUK").setItems(labels.toArray(new String[0]),(d,w)->{
            if(w<0||w>=items.size())return;JSONObject offer=items.get(w);String id=offer.optString("id","");
            new KxDialog(a).setTitle("KEPUTUSAN TRANSFER").setMessage("Terima penawaran pemain dari "+offer.optString("from_club","klub asal")+"?")
                .setPositiveButton("Terima",(x,y)->resolveOnlineTransfer(token,id,true,seasonId))
                .setNegativeButton("Tolak",(x,y)->resolveOnlineTransfer(token,id,false,seasonId)).show();
        }).setNegativeButton("Tutup",null).show();
    }

    private void resolveOnlineTransfer(String token,String offerId,boolean accept,String seasonId) {
        leagueExecutor.execute(()->{try{NativeOnlineApiClient api=new NativeOnlineApiClient(NativeBackendConfig.fromBuildConfig().apiBaseUrl);
            JSONObject result=api.resolveLeagueTransfer(token,offerId,accept);String state=result.optString("status",accept?"accepted":"rejected");
            leagueMain.post(()->new KxDialog(a).setTitle("TRANSFER "+(accept?"DITERIMA":"DITOLAK"))
                .setMessage(accept&&result.optBoolean("rosters_updated")?"Skuad online kedua klub berhasil diperbarui. Save Master League offline tidak berubah.":"Penawaran telah ditolak.")
                .setPositiveButton("Tutup",null).show());
        }catch(Exception e){String msg=e.getMessage()==null?"Keputusan gagal":e.getMessage();leagueMain.post(()->new KxDialog(a).setTitle("GAGAL MEMPROSES PENAWARAN").setMessage(msg).setPositiveButton("Tutup",null).show());}});
    }

    private void loadOnlineTransferHistory(String token,String seasonId) {
        leagueExecutor.execute(()->{try{NativeOnlineApiClient api=new NativeOnlineApiClient(NativeBackendConfig.fromBuildConfig().apiBaseUrl);JSONArray rows=api.leagueTransfers(token,seasonId);
            ArrayList<String> labels=new ArrayList<>();if(rows!=null)for(int i=0;i<rows.length();i++){JSONObject r=rows.optJSONObject(i);if(r!=null)labels.add(r.optString("player_name","Pemain")+" · "+r.optString("from_club","Klub asal")+" → "+r.optString("to_club","Klub tujuan"));}
            String[] data=labels.toArray(new String[0]);leagueMain.post(()->new KxDialog(a).setTitle("RIWAYAT TRANSFER MUSIM INI")
                .setMessage(data.length==0?"Belum ada transfer tercatat.":data.length+" transfer tercatat.")
                .setItems(data,(d,w)->{}).setPositiveButton("Tutup",null).show());
        }catch(Exception e){String msg=e.getMessage()==null?"Riwayat tidak tersedia":e.getMessage();leagueMain.post(()->new KxDialog(a).setTitle("RIWAYAT TRANSFER").setMessage(msg).setPositiveButton("Tutup",null).show());}});
    }

    private TextView addLeaguePanel(LinearLayout page,String title,String subtitle,String initial) {
        LinearLayout panel=ui.section(title,subtitle);TextView value=ui.text(initial,13,ui.TEXT,false);
        panel.addView(value);page.addView(panel,ui.margins(0,10,0,0));return value;
    }

    private void loadOnlineLeagueDashboard(TextView status,TextView totals,TextView league,
            TextView table,TextView fixtures,TextView awards,TextView performance,TextView seasonHistory) {
        if(!KxAccount.hasLogin(a)){status.setText("Login akun KeeyX diperlukan untuk membuka Liga Online.");return;}
        final NativeBackendConfig cfg=NativeBackendConfig.fromBuildConfig();
        status.setText("Menghubungkan ke server KeeyX...");
        leagueExecutor.execute(()->{
            try {
                String token=prepareOnlineTokenOnWorker(cfg);
                NativeOnlineApiClient api=new NativeOnlineApiClient(cfg.apiBaseUrl);
                JSONObject mine=api.myLeagues(token),stats=api.leagueStats(token),t=stats.optJSONObject("totals");
                String total=t==null?"Gelar 0 · Podium 0\nPromosi 0 · Degradasi 0\nPoin KeeyX 0":
                    "Gelar "+t.optInt("titles")+" · Podium "+t.optInt("podiums")+"\nPromosi "+t.optInt("promotions")+
                    " · Degradasi "+t.optInt("relegations")+"\nPoin KeeyX "+t.optLong("reward_points");
                JSONArray seasonAwards=stats.optJSONArray("history");StringBuilder historyText=new StringBuilder();
                if(seasonAwards!=null)for(int hi=0;hi<Math.min(10,seasonAwards.length());hi++){JSONObject h=seasonAwards.optJSONObject(hi);if(h==null)continue;
                    if(historyText.length()>0)historyText.append("\n");historyText.append("Musim ").append(h.optInt("season_no",hi+1)).append(" · Posisi ").append(h.optInt("final_position"))
                        .append(" · ").append(h.optInt("reward_points")).append(" poin · ").append(h.optString("movement","stay"));}
                if(historyText.length()==0)historyText.append("Belum ada musim yang selesai.");
                JSONArray ls=mine.optJSONArray("leagues");JSONObject chosen=ls!=null&&ls.length()>0?ls.optJSONObject(0):null;
                String leagueText="Belum terdaftar di Liga Online KeeyX.",tableText="Belum ada klasemen.",performanceText="Statistik tampil setelah klub terdaftar.";
                String fixtureText="Jadwal belum tersedia.",awardText="Belum ada hasil musim.";
                JSONArray directoryRows=null;
                JSONArray fixtureRows=null;
                if(chosen!=null){
                    String sid=chosen.optString("season_id","");
                    leagueText=chosen.optString("name","Liga KeeyX")+"\nDivisi "+chosen.optInt("division")+
                        " · Musim "+chosen.optInt("season_no")+"\nStatus: "+chosen.optString("season_status")+
                        " · "+chosen.optInt("member_count")+"/20 klub";
                    if(sid.matches("[0-9a-fA-F-]{36}")){
                        JSONObject st=api.leagueStandings(token,sid);JSONArray rows=st.optJSONArray("standings");
                        directoryRows=rows;
                        if(rows!=null&&rows.length()>0){StringBuilder b=new StringBuilder();for(int i=0;i<Math.min(10,rows.length());i++){
                            JSONObject r=rows.optJSONObject(i);if(r!=null)b.append(i+1).append(". ").append(r.optString("club_name","Klub"))
                                .append(" · ").append(r.optInt("points")).append(" pt · ").append(r.optInt("played")).append(" main\n");}
                            tableText=b.toString().trim();
                            String accountId=KxAccount.store(a).currentAccountId();for(int pi=0;pi<rows.length();pi++){JSONObject pr=rows.optJSONObject(pi);if(pr!=null&&accountId.equals(pr.optString("account_id"))){int gf=pr.optInt("goals_for"),ga=pr.optInt("goals_against");performanceText="Peringkat "+(pi+1)+" dari "+rows.length()+" klub\nMain "+pr.optInt("played")+" · Menang "+pr.optInt("won")+" · Seri "+pr.optInt("drawn")+" · Kalah "+pr.optInt("lost")+"\nGol "+gf+" · Kebobolan "+ga+" · Selisih "+pr.optInt("goal_difference")+"\nPoin "+pr.optInt("points");break;}}
                        }else tableText="Klasemen menunggu pertandingan.";
                        JSONObject f=api.leagueFixtures(token,sid);JSONArray fa=f.optJSONArray("fixtures");fixtureRows=fa;
                        try {
                            JSONArray incoming=api.incomingLeagueTransferOffers(token,sid);
                            JSONArray transfers=api.leagueTransfers(token,sid);
                            processOnlineTransferNotifications(sid,incoming,transfers);
                        } catch(Exception notificationError) { /* Notifikasi transfer tidak boleh menggagalkan dashboard. */ }
                        if(fa!=null&&fa.length()>0){StringBuilder b=new StringBuilder();int playedCount=0,unplayedCount=0;
                            for(int i=0;i<fa.length();i++){JSONObject r=fa.optJSONObject(i);if(r==null)continue;
                                if("played".equals(r.optString("status")))playedCount++;else unplayedCount++;}
                            b.append("Sudah dimainkan: ").append(playedCount).append(" · Belum dimainkan: ").append(unplayedCount).append("\n\n");
                            for(int i=0;i<Math.min(8,fa.length());i++){
                                JSONObject r=fa.optJSONObject(i);if(r!=null)b.append("R").append(r.optInt("round_no")).append(" · ")
                                    .append(r.optString("home_club","Kandang")).append(" vs ").append(r.optString("away_club","Tandang"))
                                    .append(" · ").append("played".equals(r.optString("status"))?"Selesai":"Belum dimainkan")
                                    .append(" · ").append(formatOnlineSchedule(r.optString("scheduled_at",""))).append("\n");}
                            fixtureText=b.toString().trim();}
                        else fixtureText="Jadwal aktif setelah grup berisi 20 klub.";
                        JSONObject mv=api.leagueMovements(token,sid);JSONArray ma=mv.optJSONArray("movements");
                        if(ma!=null)for(int i=0;i<ma.length();i++){JSONObject r=ma.optJSONObject(i);
                            if(r!=null&&r.optString("account_id").equals(KxAccount.store(a).currentAccountId())){
                                awardText="Posisi akhir: "+r.optInt("final_position")+"\nStatus: "+r.optString("movement")+
                                    "\nDivisi berikutnya: "+r.optInt("next_division");break;}}
                    }
                }
                if(fixtureRows!=null && chosen!=null) {
                    String seasonId=chosen.optString("season_id","");
                    a.getSharedPreferences("keeyx_online_league_notifications",Context.MODE_PRIVATE).edit()
                        .putString("latest_season_id",seasonId).putString("season_"+seasonId+"_fixtures_json",fixtureRows.toString()).apply();
                    processOnlineLeagueNotifications(seasonId,fixtureRows);
                    processOnlineContractAlerts(token,seasonId);
                }
                final String x1=total,x2=leagueText,x3=tableText,x4=fixtureText,x5=awardText,x6=performanceText,x7=historyText.toString();
                final JSONArray clubDirectory=directoryRows;
                final JSONArray matchHistory=fixtureRows;
                leagueMain.post(()->{status.setText("Terhubung · data diperbarui dari server.");totals.setText(x1);
                    league.setText(x2);table.setText(x3);fixtures.setText(x4);awards.setText(x5);performance.setText(x6);seasonHistory.setText(x7);
                    if(clubDirectory!=null&&clubDirectory.length()>0){
                        table.setText(x3+"\n\nKetuk untuk melihat profil klub dan lawan.");
                        fixtures.setText(x4+"\n\nKetuk untuk membuka direktori klub lawan.");
                        table.setOnClickListener(v->showOnlineClubDirectory(clubDirectory));
                        fixtures.setOnClickListener(v->showOnlineFixtureHistory(matchHistory));
                    }else{table.setOnClickListener(null);fixtures.setOnClickListener(null);}
                });
            }catch(Exception e){String msg=e.getMessage()==null?"Koneksi gagal":e.getMessage();leagueMain.post(()->status.setText("Gagal memuat: "+msg));}
        });
    }

    /** Kalender musim dengan filter ronde, status pertandingan, dan klub. */
    private void showOnlineSeasonCalendar() {
        android.content.SharedPreferences prefs=a.getSharedPreferences("keeyx_online_league_notifications",Context.MODE_PRIVATE);
        String seasonId=prefs.getString("latest_season_id","");
        String raw=seasonId.isEmpty()?null:prefs.getString("season_"+seasonId+"_fixtures_json",null);
        if(raw==null){new KxDialog(a).setTitle("KALENDER LIGA ONLINE")
            .setMessage("Jadwal belum tersimpan. Muat ulang dashboard setelah liga memiliki fixture.")
            .setPositiveButton("Tutup",null).show();return;}
        try {
            JSONArray all=new JSONArray(raw);
            String[] filters={"Semua pertandingan","Belum dimainkan","Sudah dimainkan","Pilih klub","Pilih ronde"};
            new KxDialog(a).setTitle("FILTER KALENDER MUSIM")
                .setMessage("Saring agenda berdasarkan status, klub, atau ronde.")
                .setItems(filters,(dialog,index)->{
                    if(index==0)showFilteredOnlineCalendar(all,null,null,null);
                    else if(index==1)showFilteredOnlineCalendar(all,"scheduled",null,null);
                    else if(index==2)showFilteredOnlineCalendar(all,"played",null,null);
                    else if(index==3)showOnlineCalendarClubFilter(all);
                    else if(index==4)showOnlineCalendarRoundFilter(all);
                }).setNegativeButton("Tutup",null).show();
        }catch(Exception e){new KxDialog(a).setTitle("KALENDER TIDAK TERSEDIA")
            .setMessage("Data agenda tidak valid. Muat ulang dashboard.").setPositiveButton("Tutup",null).show();}
    }

    private void showOnlineCalendarClubFilter(JSONArray all) {
        LinkedHashSet<String> clubs=new LinkedHashSet<>();
        for(int i=0;i<all.length();i++){JSONObject f=all.optJSONObject(i);if(f==null)continue;
            String h=f.optString("home_club","").trim(),v=f.optString("away_club","").trim();
            if(!h.isEmpty())clubs.add(h);if(!v.isEmpty())clubs.add(v);}
        ArrayList<String> names=new ArrayList<>(clubs);Collections.sort(names,String.CASE_INSENSITIVE_ORDER);
        if(names.isEmpty()){showFilteredOnlineCalendar(all,null,null,null);return;}
        new KxDialog(a).setTitle("PILIH KLUB").setItems(names.toArray(new String[0]),
            (d,w)->showFilteredOnlineCalendar(all,null,names.get(w),null))
            .setNegativeButton("Kembali",(d,w)->showOnlineSeasonCalendar()).show();
    }

    private void showOnlineCalendarRoundFilter(JSONArray all) {
        TreeSet<Integer> rounds=new TreeSet<>();
        for(int i=0;i<all.length();i++){JSONObject f=all.optJSONObject(i);if(f!=null&&f.optInt("round_no")>0)rounds.add(f.optInt("round_no"));}
        ArrayList<Integer> nums=new ArrayList<>(rounds);String[] labels=new String[nums.size()];
        for(int i=0;i<nums.size();i++)labels[i]="Ronde "+nums.get(i);
        new KxDialog(a).setTitle("PILIH RONDE").setItems(labels,
            (d,w)->{if(w>=0&&w<nums.size())showFilteredOnlineCalendar(all,null,null,nums.get(w));})
            .setNegativeButton("Kembali",(d,w)->showOnlineSeasonCalendar()).show();
    }

    private void showFilteredOnlineCalendar(JSONArray all,String statusFilter,String clubFilter,Integer roundFilter) {
        LinkedHashMap<Integer,JSONArray> rounds=new LinkedHashMap<>();int matched=0;
        for(int i=0;i<all.length();i++){
            JSONObject f=all.optJSONObject(i);if(f==null)continue;
            String state=f.optString("status","scheduled");
            if(statusFilter!=null && !("played".equals(statusFilter)?"played".equals(state):!"played".equals(state)))continue;
            if(clubFilter!=null&&!clubFilter.equals(f.optString("home_club"))&&!clubFilter.equals(f.optString("away_club")))continue;
            int round=f.optInt("round_no",0);if(round<=0||(roundFilter!=null&&round!=roundFilter))continue;
            JSONArray group=rounds.get(round);if(group==null){group=new JSONArray();rounds.put(round,group);}group.put(f);matched++;
        }
        if(matched==0){new KxDialog(a).setTitle("HASIL FILTER KALENDER").setMessage("Tidak ada pertandingan yang cocok dengan filter.")
            .setPositiveButton("Kembali",(d,w)->showOnlineSeasonCalendar()).show();return;}
        ArrayList<Integer> numbers=new ArrayList<>(rounds.keySet());Collections.sort(numbers);
        String[] labels=new String[numbers.size()];
        for(int i=0;i<numbers.size();i++){JSONArray group=rounds.get(numbers.get(i));int played=0;
            for(int j=0;j<group.length();j++){JSONObject f=group.optJSONObject(j);if(f!=null&&"played".equals(f.optString("status")))played++;}
            labels[i]="Ronde "+numbers.get(i)+" · "+played+"/"+group.length()+" selesai";}
        String filterLabel=clubFilter!=null?clubFilter:roundFilter!=null?"Ronde "+roundFilter:statusFilter==null?"Semua pertandingan":statusFilter.equals("played")?"Sudah dimainkan":"Belum dimainkan";
        new KxDialog(a).setTitle("KALENDER · "+filterLabel).setMessage(matched+" pertandingan ditemukan.")
            .setItems(labels,(d,w)->{if(w>=0&&w<numbers.size())showOnlineRoundAgenda(numbers.get(w),rounds.get(numbers.get(w)));})
            .setNegativeButton("Filter lagi",(d,w)->showOnlineSeasonCalendar()).show();
    }

    private void showOnlineRoundAgenda(int round,JSONArray fixtures) {
        ArrayList<String> rows=new ArrayList<>();
        for(int i=0;i<fixtures.length();i++){
            JSONObject f=fixtures.optJSONObject(i);if(f==null)continue;
            String line=f.optString("home_club","Kandang")+" vs "+f.optString("away_club","Tandang");
            if("played".equals(f.optString("status")))line+=" · "+f.optInt("home_score")+"-"+f.optInt("away_score");
            else line+=" · Belum dimainkan";
            line+=" · "+formatOnlineSchedule(f.optString("scheduled_at",""));
            rows.add(line);
        }
        new KxDialog(a).setTitle("AGENDA RONDE "+round)
            .setItems(rows.toArray(new String[0]),(d,w)->showOnlineRoundAgenda(round,fixtures))
            .setNegativeButton("Kembali",(d,w)->showOnlineSeasonCalendar()).show();
    }

    /** Mengambil peringatan kontrak resmi server dan mengubah perubahan baru menjadi notifikasi lokal. */
    private void processOnlineContractAlerts(String token,String seasonId) {
        if(token==null||token.trim().isEmpty()||seasonId==null||seasonId.isEmpty())return;
        try {
            NativeOnlineApiClient api=new NativeOnlineApiClient(NativeBackendConfig.fromBuildConfig().apiBaseUrl);
            JSONObject response=api.leagueContractAlerts(token,seasonId);
            JSONArray alerts=response.optJSONArray("alerts");
            if(alerts==null)return;
            android.content.SharedPreferences prefs=a.getSharedPreferences("keeyx_online_league_notifications",Context.MODE_PRIVATE);
            String prefix="contract_alert_"+seasonId+"_";
            JSONArray inbox;
            try { inbox=new JSONArray(prefs.getString("notification_center_json","[]")); }
            catch(Exception ignored){inbox=new JSONArray();}
            boolean changed=false;
            for(int i=0;i<alerts.length();i++) {
                JSONObject item=alerts.optJSONObject(i);if(item==null)continue;
                String player=item.optString("player_key","");if(player.isEmpty())continue;
                int weeks=item.optInt("weeks_remaining",0);
                String type=item.optString("alert",weeks<=0?"expired":"expiring_soon");
                String fingerprint=type+":"+weeks;
                String key=prefix+player;
                if(!isOnlineNotificationCategoryEnabled("contract"))continue;
                if(fingerprint.equals(prefs.getString(key,null)))continue;
                String title="expired".equals(type)?"Kontrak pemain telah habis":"Kontrak pemain segera habis";
                String message="Pemain "+player+" · "+("expired".equals(type)?"kedaluwarsa":"sisa "+weeks+" minggu");
                int notificationId=(key.hashCode()&0x7fffffff);
                postOnlineContractNotification(notificationId,title,message);
                JSONObject entry=new JSONObject();entry.put("title",title);entry.put("message",message);
                entry.put("category","contract");entry.put("event_key",key+":"+fingerprint);
                entry.put("season_id",seasonId);entry.put("player_key",player);entry.put("weeks_remaining",weeks);
                entry.put("timestamp",System.currentTimeMillis());
                JSONArray next=new JSONArray();next.put(entry);
                for(int j=0;j<Math.min(inbox.length(),49);j++){JSONObject prior=inbox.optJSONObject(j);if(prior!=null)next.put(prior);}
                inbox=next;changed=true;prefs.edit().putString(key,fingerprint).apply();
            }
            if(changed)prefs.edit().putString("notification_center_json",inbox.toString()).apply();
        } catch(Exception ignored) { /* Dashboard tetap berfungsi saat endpoint alert tidak tersedia. */ }
    }

    private boolean isOnlineNotificationCategoryEnabled(String category) {
        android.content.SharedPreferences prefs=a.getSharedPreferences("keeyx_online_league_notifications",Context.MODE_PRIVATE);
        String key="notify_"+(category==null?"match":category.toLowerCase(java.util.Locale.ROOT));
        return prefs.getBoolean(key,true);
    }

    /** Pengaturan kategori notifikasi disimpan lokal dan bertahan setelah aplikasi ditutup. */
    private void showOnlineNotificationSettings() {
        android.content.SharedPreferences prefs=a.getSharedPreferences("keeyx_online_league_notifications",Context.MODE_PRIVATE);
        String[] labels={"Jadwal & hasil pertandingan","Transfer pemain","Kontrak pemain"};
        String[] keys={"notify_match","notify_transfer","notify_contract"};
        boolean[] checked=new boolean[keys.length];
        for(int i=0;i<keys.length;i++)checked[i]=prefs.getBoolean(keys[i],true);
        new KxDialog(a).setTitle("PENGATURAN NOTIFIKASI")
            .setMessage("Pilih kategori yang boleh mengirim notifikasi dan masuk ke pusat notifikasi.")
            .setMultiChoiceItems(labels,checked,(d,which,isChecked)->checked[which]=isChecked)
            .setNegativeButton("Batal",null)
            .setPositiveButton("Simpan",(d,w)->{
                android.content.SharedPreferences.Editor edit=prefs.edit();
                for(int i=0;i<keys.length;i++)edit.putBoolean(keys[i],checked[i]);
                edit.apply();
                new KxDialog(a).setTitle("PENGATURAN DISIMPAN")
                    .setMessage("Preferensi notifikasi KeeyX berhasil disimpan.")
                    .setPositiveButton("OK",null).show();
            }).show();
    }

    /** Menambahkan event lintas fitur ke inbox lokal secara idempoten; maksimal 50 item. */
    private void addOnlineNotificationCenterEntry(String eventKey,String category,String title,String message,String seasonId) {
        if(eventKey==null||eventKey.isEmpty()||!isOnlineNotificationCategoryEnabled(category))return;
        android.content.SharedPreferences prefs=a.getSharedPreferences("keeyx_online_league_notifications",Context.MODE_PRIVATE);
        String seenKey="center_seen_"+eventKey;
        if(prefs.getBoolean(seenKey,false))return;
        JSONArray inbox;
        try{inbox=new JSONArray(prefs.getString("notification_center_json","[]"));}catch(Exception ignored){inbox=new JSONArray();}
        try {
            JSONObject entry=new JSONObject();entry.put("event_key",eventKey);entry.put("category",category);
            entry.put("title",title);entry.put("message",message);entry.put("season_id",seasonId);
            entry.put("timestamp",System.currentTimeMillis());
            JSONArray next=new JSONArray();next.put(entry);
            for(int i=0;i<Math.min(inbox.length(),49);i++){JSONObject prior=inbox.optJSONObject(i);if(prior!=null)next.put(prior);}
            prefs.edit().putString("notification_center_json",next.toString()).putBoolean(seenKey,true).apply();
        }catch(Exception ignored){}
    }

    /** Menggabungkan penawaran masuk dan transfer selesai ke pusat notifikasi yang sama. */
    private void processOnlineTransferNotifications(String seasonId,JSONArray offers,JSONArray transfers) {
        if(seasonId==null||seasonId.isEmpty())return;
        if(offers!=null)for(int i=0;i<offers.length();i++){
            JSONObject offer=offers.optJSONObject(i);if(offer==null)continue;
            String id=offer.optString("id","");if(id.isEmpty()||!isOnlineNotificationCategoryEnabled("transfer"))continue;
            String player=offer.optString("player_key","pemain");
            String from=offer.optString("from_club","Klub lain");
            String title="Penawaran transfer masuk";
            String message=from+" menawarkan "+player+" untuk klub Anda.";
            addOnlineNotificationCenterEntry("transfer_offer:"+seasonId+":"+id,"transfer",title,message,seasonId);
            postOnlineLeagueNotification(("transfer_offer:"+id).hashCode()&0x7fffffff,title,message);
        }
        android.content.SharedPreferences prefs=a.getSharedPreferences("keeyx_online_league_notifications",Context.MODE_PRIVATE);
        if(transfers!=null)for(int i=0;i<transfers.length();i++){
            JSONObject transfer=transfers.optJSONObject(i);if(transfer==null)continue;
            String id=transfer.optString("id","");if(id.isEmpty()||!isOnlineNotificationCategoryEnabled("transfer"))continue;
            String player=transfer.optString("player_name",transfer.optString("player_key","pemain"));
            String from=transfer.optString("from_club","Klub asal"),to=transfer.optString("to_club","Klub tujuan");
            String title="Transfer pemain selesai";
            String message=player+" · "+from+" → "+to;
            addOnlineNotificationCenterEntry("transfer_done:"+seasonId+":"+id,"transfer",title,message,seasonId);
        }
    }

    /** Pusat notifikasi native menyimpan ringkasan terbaru pada perangkat. */
    private void showOnlineNotificationCenter() {
        android.content.SharedPreferences prefs=a.getSharedPreferences("keeyx_online_league_notifications",Context.MODE_PRIVATE);
        try {
            JSONArray entries=new JSONArray(prefs.getString("notification_center_json","[]"));
            ArrayList<String> rows=new ArrayList<>();
            for(int i=0;i<entries.length();i++) {
                JSONObject item=entries.optJSONObject(i);if(item==null)continue;
                String rawCategory=item.optString("category","match");
                if(!isOnlineNotificationCategoryEnabled(rawCategory))continue;
                String category=rawCategory.toUpperCase(java.util.Locale.ROOT);
                rows.add("["+category+"] "+item.optString("title","Notifikasi Liga Online")+"\n"+item.optString("message",""));
            }
            if(rows.isEmpty())rows.add("Belum ada notifikasi Liga Online.");
            new KxDialog(a).setTitle("PUSAT NOTIFIKASI KEEYX")
                .setItems(rows.toArray(new String[0]),(d,w)->{})
                .setNeutralButton("Hapus riwayat",(d,w)->prefs.edit().putString("notification_center_json","[]").apply())
                .setPositiveButton("Tutup",null).show();
        } catch(Exception e) {
            new KxDialog(a).setTitle("PUSAT NOTIFIKASI KEEYX").setMessage("Riwayat notifikasi belum tersedia.")
                .setPositiveButton("Tutup",null).show();
        }
    }

    private void postOnlineContractNotification(int id,String title,String message) {
        try {
            NotificationManager manager=(NotificationManager)a.getSystemService(Context.NOTIFICATION_SERVICE);
            if(manager==null||!manager.areNotificationsEnabled())return;
            if(Build.VERSION.SDK_INT>=33&&a.checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=android.content.pm.PackageManager.PERMISSION_GRANTED)return;
            String channel="keeyx_online_contracts";
            if(Build.VERSION.SDK_INT>=26&&manager.getNotificationChannel(channel)==null)
                manager.createNotificationChannel(new NotificationChannel(channel,"Kontrak Liga Online",NotificationManager.IMPORTANCE_DEFAULT));
            Notification.Builder builder=Build.VERSION.SDK_INT>=26?new Notification.Builder(a,channel):new Notification.Builder(a);
            manager.notify(id,builder.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title)
                .setContentText(message).setStyle(new Notification.BigTextStyle().bigText(message)).setAutoCancel(true).build());
        } catch(Exception ignored) { }
    }

    /** Notifikasi lokal berbasis perubahan fixture yang diterima dari server saat dashboard disegarkan. */
    private void processOnlineLeagueNotifications(String seasonId, JSONArray fixtures) {
        if (seasonId == null || seasonId.isEmpty() || fixtures == null || !isOnlineNotificationCategoryEnabled("match")) return;
        if (Build.VERSION.SDK_INT >= 33 && a.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED) return;
        android.content.SharedPreferences prefs = a.getSharedPreferences("keeyx_online_league_notifications", Context.MODE_PRIVATE);
        String prefix = "season_" + seasonId + "_";
        boolean initialized = prefs.getBoolean(prefix + "initialized", false);
        android.content.SharedPreferences.Editor edit = prefs.edit();
        JSONObject next = null;
        int nextRound = Integer.MAX_VALUE;
        for (int i=0;i<fixtures.length();i++) {
            JSONObject f=fixtures.optJSONObject(i); if(f==null) continue;
            String id=f.optString("id", ""); if(id.isEmpty()) continue;
            String state=f.optString("status", "scheduled");
            String fingerprint=state+":"+f.optInt("home_score")+":"+f.optInt("away_score");
            String key=prefix+id;
            String old=prefs.getString(key, null);
            if(initialized && "played".equals(state) && old!=null && !old.startsWith("played:")) {
                String title="Hasil pertandingan Liga Online";
                String body=f.optString("home_club","Kandang")+" "+f.optInt("home_score")+" - "+f.optInt("away_score")+" "+f.optString("away_club","Tandang");
                postOnlineLeagueNotification((int)(id.hashCode() & 0x7fffffff),title,body);
                addOnlineNotificationCenterEntry("match_result:"+seasonId+":"+id,"match",title,body,seasonId);
            }
            if("scheduled".equals(state) && f.optInt("round_no",Integer.MAX_VALUE)<nextRound) { next=f; nextRound=f.optInt("round_no",Integer.MAX_VALUE); }
            edit.putString(key,fingerprint);
        }
        if(next!=null) {
            prefs.edit().putString("latest_season_id",seasonId).putString("next_fixture_json",next.toString()).apply();
            String id=next.optString("id", ""); String scheduleKey=prefix+"next_fixture_notified_"+id;
            if(!prefs.getBoolean(scheduleKey,false)) {
                String title="Jadwal Liga Online KeeyX";
                String body="Ronde "+next.optInt("round_no")+": "+next.optString("home_club","Kandang")+" vs "+next.optString("away_club","Tandang");
                postOnlineLeagueNotification((int)(id.hashCode() & 0x7fffffff),title,body);
                addOnlineNotificationCenterEntry("match_schedule:"+seasonId+":"+id,"match",title,body,seasonId);
                edit.putBoolean(scheduleKey,true);
            }
        }
        edit.putBoolean(prefix+"initialized",true).apply();
    }

    /** Pengingat manual untuk laga terdekat; tidak mengarang tanggal/jam karena fixture hanya memiliki nomor ronde. */
    private void sendNextOnlineFixtureReminder() {
        if(!isOnlineNotificationCategoryEnabled("match")) {
            new KxDialog(a).setTitle("PENGINGAT DINONAKTIFKAN")
                .setMessage("Aktifkan kategori jadwal & hasil di Pengaturan notifikasi.")
                .setPositiveButton("OK",null).show();
            return;
        }
        if (Build.VERSION.SDK_INT >= 33 && a.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            new KxDialog(a).setTitle("IZIN NOTIFIKASI")
                .setMessage("Aktifkan izin notifikasi KeeyX di pengaturan Android untuk menerima pengingat.")
                .setPositiveButton("Tutup",null).show();return;
        }
        NotificationManager nm=(NotificationManager)a.getSystemService(Context.NOTIFICATION_SERVICE);
        if(nm==null || !nm.areNotificationsEnabled()) {
            new KxDialog(a).setTitle("NOTIFIKASI NONAKTIF")
                .setMessage("Notifikasi KeeyX sedang dinonaktifkan di pengaturan Android.")
                .setPositiveButton("Tutup",null).show();return;
        }
        android.content.SharedPreferences prefs=a.getSharedPreferences("keeyx_online_league_notifications",Context.MODE_PRIVATE);
        String raw=prefs.getString("next_fixture_json",null);
        if(raw==null){new KxDialog(a).setTitle("PENGINGAT LIGA ONLINE")
            .setMessage("Belum ada jadwal yang tersedia. Muat ulang dashboard setelah liga memiliki fixture.")
            .setPositiveButton("Tutup",null).show();return;}
        try {
            JSONObject f=new JSONObject(raw);String id=f.optString("id","");
            String body="Ronde "+f.optInt("round_no")+": "+f.optString("home_club","Kandang")+
                " vs "+f.optString("away_club","Tandang")+" · belum dimainkan";
            postOnlineLeagueNotification((id+"_manual").hashCode() & 0x7fffffff,"Pengingat Liga Online KeeyX",body);
            new KxDialog(a).setTitle("PENGINGAT DIKIRIM").setMessage(body)
                .setPositiveButton("Tutup",null).show();
        } catch(Exception e){new KxDialog(a).setTitle("PENGINGAT GAGAL")
            .setMessage("Data jadwal tidak valid. Muat ulang dashboard.").setPositiveButton("Tutup",null).show();}
    }

    private void postOnlineLeagueNotification(int id,String title,String message) {
        try {
            NotificationManager manager=(NotificationManager)a.getSystemService(Context.NOTIFICATION_SERVICE);
            if(manager==null)return;
            String channel="keeyx_online_league";
            if(Build.VERSION.SDK_INT>=26 && manager.getNotificationChannel(channel)==null)
                manager.createNotificationChannel(new NotificationChannel(channel,"Liga Online KeeyX",NotificationManager.IMPORTANCE_DEFAULT));
            Notification.Builder builder=Build.VERSION.SDK_INT>=26?new Notification.Builder(a,channel):new Notification.Builder(a);
            Notification notification=builder.setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title).setContentText(message).setStyle(new Notification.BigTextStyle().bigText(message))
                .setAutoCancel(true).build();
            manager.notify(id,notification);
        } catch(Exception ignored) { }
    }

    private void showOnlineClubDirectory(JSONArray rows) {
        if(rows==null||rows.length()==0)return;
        ArrayList<JSONObject> clubs=new ArrayList<>();
        ArrayList<String> labels=new ArrayList<>();
        for(int i=0;i<rows.length();i++){
            JSONObject r=rows.optJSONObject(i);if(r==null)continue;
            clubs.add(r);labels.add((i+1)+". "+r.optString("club_name","Klub")+" · "+r.optInt("points")+" pt");
        }
        if(clubs.isEmpty())return;
        new KxDialog(a).setTitle("KLUB & PROFIL LAWAN")
            .setItems(labels.toArray(new String[0]),(dialog,index)->{
                if(index<0||index>=clubs.size())return;
                JSONObject c=clubs.get(index);
                String name=c.optString("club_name","Klub");
                String detail="Peringkat: "+(index+1)+"\n"+
                    "Main: "+c.optInt("played")+"\nMenang: "+c.optInt("won")+
                    " · Seri: "+c.optInt("drawn")+" · Kalah: "+c.optInt("lost")+"\n"+
                    "Gol: "+c.optInt("goals_for")+"-"+c.optInt("goals_against")+
                    " · Selisih: "+c.optInt("goal_difference")+"\nPoin: "+c.optInt("points");
                new KxDialog(a).setTitle(name).setMessage(detail)
                    .setPositiveButton("Kembali",(d,w)->showOnlineClubDirectory(rows)).show();
            }).setNegativeButton("Tutup",null).show();
    }

    private void showOnlineFixtureHistory(JSONArray fixtures) {
        if(fixtures==null||fixtures.length()==0){
            new KxDialog(a).setTitle("RIWAYAT PERTANDINGAN")
                .setMessage("Jadwal belum tersedia. Liga mulai berjalan setelah 20 klub terdaftar.")
                .setPositiveButton("Tutup",null).show();
            return;
        }
        ArrayList<JSONObject> matches=new ArrayList<>();
        ArrayList<String> labels=new ArrayList<>();
        for(int i=0;i<fixtures.length();i++){
            JSONObject f=fixtures.optJSONObject(i);if(f==null)continue;
            String home=f.optString("home_club","Kandang"),away=f.optString("away_club","Tandang");
            String state=f.optString("status","scheduled");
            String score="played".equals(state)?" · "+f.optInt("home_score")+"-"+f.optInt("away_score"):" · Belum dimainkan";
            matches.add(f);labels.add("Ronde "+f.optInt("round_no")+" · "+home+" vs "+away+score);
        }
        if(matches.isEmpty())return;
        new KxDialog(a).setTitle("JADWAL & RIWAYAT LAGA · "+matches.size()+" PERTANDINGAN")
            .setItems(labels.toArray(new String[0]),(dialog,index)->{
                if(index<0||index>=matches.size())return;
                JSONObject f=matches.get(index);
                String state=f.optString("status","scheduled");
                String result="played".equals(state)?"Skor akhir: "+f.optInt("home_score")+" - "+f.optInt("away_score"):
                    "Status: Belum dimainkan";
                String detail="Ronde: "+f.optInt("round_no")+"\nKandang: "+f.optString("home_club","Klub")+
                    "\nTandang: "+f.optString("away_club","Klub")+"\n"+result;
                String playedAt=f.optString("played_at","");
                if(!playedAt.isEmpty()&&!"null".equals(playedAt))detail+="\nWaktu: "+playedAt;
                new KxDialog(a).setTitle("DETAIL PERTANDINGAN").setMessage(detail)
                    .setPositiveButton("Kembali",(d,w)->showOnlineFixtureHistory(fixtures)).show();
            }).setNegativeButton("Tutup",null).show();
    }

    private void newCareerWizard() {
        shell.showExternal(new KxMlEntry(this, a, ui, shell, host,
                hasCareerNow() ? repo : null, hasCareerNow() ? sd : null).newGame());
    }

    private void pickNewClub(final int li) {
        final NewCareer.League lg = NewCareer.LEAGUES[li];
        final Integer[] order = new Integer[lg.clubs.length];
        for (int i = 0; i < order.length; i++) order[i] = i;
        java.util.Arrays.sort(order, (x, y) -> lg.power[y] != lg.power[x] ? lg.power[y] - lg.power[x] : lg.clubs[x].compareToIgnoreCase(lg.clubs[y]));
        String[] labels = new String[order.length];
        for (int i = 0; i < order.length; i++) labels[i] = NewCareer.clubLabel(li, order[i]);
        new KxDialog(a)
                .setTitle(lg.name + " · pilih klub")
                .setItems(labels, (d, w) -> askCoachName(li, order[w]))
                .setNegativeButton("Kembali", (d, w) -> newCareerWizard())
                .show();
    }

    void askCoachName(final int li, final int ci) {
        final EditText in = new EditText(a);
        ui.styleInput(in);
        in.setSingleLine(true);
        in.setHint("Nama pelatih");
        in.setText("Pelatih KeeyX");
        LinearLayout f = ui.vbox();
        f.setPadding(ui.dp(20), ui.dp(8), ui.dp(20), 0);
        f.addView(in, ui.match());
        String club = NewCareer.LEAGUES[li].clubs[ci];
        boolean officialSource = hasOfficialRosterSource(host.save());
        new KxDialog(a)
                .setTitle(club)
                .setMessage(officialSource
                        ? "Klub pilihan memerlukan 30 pemain resmi dari save sumber. Klub lain memakai data resmi yang tersedia dan dilengkapi KeeyX bila ada data yang kurang."
                        : "Belum ada katalog roster resmi. Setelah ini kamu bisa membuka .Xsave resmi atau mulai memakai skuad fiktif KeeyX.")
                .setView(f)
                .setNegativeButton("Kembali", (d, w) -> newCareerWizard())
                .setPositiveButton("Mulai", (d, w) -> startNewCareer(li, ci, in.getText().toString()))
                .show();
    }

    private boolean hasOfficialRosterSource(SaveFileCodec.SaveDocument source) {
        if (source == null) return false;
        try {
            NativeCareerRepository src = NativeCareerRepository.of(source);
            return NewCareer.isOfficialSourceWorld(src.metaObject("iml_world_v1"));
        } catch (Exception unreadable) {
            return false;
        }
    }

    private void startNewCareer(int li, int ci, String coach) {
        SaveFileCodec.SaveDocument cur = host.save();
        if (!hasOfficialRosterSource(cur)) {
            new KxDialog(a)
                    .setTitle("Save roster resmi belum tersedia")
                    .setMessage("Untuk memakai pemain asli, buka .Xsave yang memiliki katalog roster resmi.\n\nAtau mulai sekarang dengan skuad fiktif KeeyX. " +
                            (cur == null ? "" : "Karier aktif saat ini tidak akan dipakai sebagai sumber roster; sesi akan diganti dengan karier baru."))
                    .setNegativeButton("Buka save resmi", (d, w) -> host.openSave())
                    .setPositiveButton("Mulai skuad KeeyX", (d, w) ->
                            createNewCareer(li, ci, coach, null, false))
                    .show();
            return;
        }
        Runnable go = () -> createNewCareer(li, ci, coach, cur, true);
        if (cur.hasUnexportedChanges()) {
            new KxDialog(a)
                    .setTitle("Ganti karier?")
                    .setMessage("Save aktif punya perubahan yang belum disimpan ke file. Simpan dulu, atau lanjut dan buang perubahan itu.")
                    .setNegativeButton("Batal", null)
                    .setNeutralButton("Simpan dulu", (d, w) -> host.exportSave())
                    .setPositiveButton("Lanjut", (d, w) -> go.run())
                    .show();
        } else go.run();
    }

    /**
     * Official mode is deliberately strict; generated mode is an explicit user choice and
     * never pretends that fictional KeeyX players are PES roster data.
     */
    private void createNewCareer(int li, int ci, String coach,
                                 SaveFileCodec.SaveDocument source, boolean requireOfficial) {
        try {
            NewCareer.Options o = new NewCareer.Options();
            o.league = li;
            o.club = ci;
            o.coachName = coach;
            o.seed = System.currentTimeMillis() & 0x7fffffffL;
            o.requireSelectedOfficialSquad = requireOfficial;

            int realClubs = 0;
            if (requireOfficial) {
                if (source == null)
                    throw new IllegalStateException("Save sumber resmi belum dimuat. Buka file .Xsave resmi terlebih dahulu.");
                final NativeCareerRepository src;
                try {
                    src = NativeCareerRepository.of(source);
                } catch (Exception unreadable) {
                    throw new IllegalStateException("Save sumber tidak dapat dibaca sebagai data karier resmi: "
                            + GameLabels.msg(unreadable));
                }
                final JSONObject world;
                try {
                    world = src.metaObject("iml_world_v1");
                } catch (Exception unreadable) {
                    throw new IllegalStateException("Metadata roster resmi iml_world_v1 tidak dapat dibaca: "
                            + GameLabels.msg(unreadable));
                }
                if (world == null || world.optJSONObject("players") == null) {
                    throw new IllegalStateException("Save yang dibuka tidak memiliki katalog pemain resmi iml_world_v1. Buka save PES resmi yang lengkap.");
                }
                if (!NewCareer.isOfficialSourceWorld(world)) {
                    throw new IllegalStateException("Save ini tidak memiliki roster resmi yang dapat dipakai sebagai sumber. Buka .Xsave resmi atau mulai dengan skuad KeeyX.");
                }
                o.sourceWorld = world;
                o.sourceCards = new java.util.HashMap<>();
                for (int i = 0; i < src.playerCount(); i++)
                    o.sourceCards.put(src.cardAt(i), src.player(i));
                for (int c = 0; c < NewCareer.LEAGUES[li].clubs.length; c++) {
                    long cid = NewCareer.sourceClubId(world,
                            NewCareer.LEAGUES[li].clubs[c], NewCareer.clubId(li, c));
                    if (NewCareer.realSquad(world, cid).size() >= NewCareer.SQUAD_SIZE) realClubs++;
                }
            }

            JSONObject root = NewCareer.build(o);
            SaveFileCodec.SaveDocument doc = SaveFileCodec.read(new java.io.ByteArrayInputStream(
                    root.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            doc.markDirty();
            host.loadDocument(doc);
            shell.open("home", "Ikhtisar");
            if (requireOfficial) {
                toast("Klub pilihan memakai 30 pemain resmi. " + realClubs + "/"
                        + NewCareer.LEAGUES[li].clubs.length
                        + " klub memiliki skuad resmi lengkap; klub lain dilengkapi KeeyX bila sumbernya kurang. Tekan Simpan untuk membuat .Xsave.");
            } else {
                toast("Karier KeeyX dimulai dengan skuad fiktif. Pemain bukan roster resmi PES. Tekan Simpan untuk membuat file .Xsave.");
            }
        } catch (Exception e) {
            toast("Gagal membuat karier: " + GameLabels.msg(e));
        }
    }

    // ------------------------------------------------------------------ lewati laga
    private View skipButton() {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.Button skip = ui.button("Lewati laga · dihitung KeeyX", true);
        skip.setOnClickListener(v -> confirmSkip());
        android.widget.Button replay = ui.button("Replay tersimpan", false);
        replay.setOnClickListener(v -> showReplayLibrary());
        LinearLayout.LayoutParams main = new LinearLayout.LayoutParams(0, -2, 1f);
        LinearLayout.LayoutParams extra = new LinearLayout.LayoutParams(0, -2, 0.78f);
        extra.leftMargin = dp(8);
        row.addView(skip, main);
        row.addView(replay, extra);
        return row;
    }

    private int dp(float value) {
        return Math.max(1, (int) (value * a.getResources().getDisplayMetrics().density + 0.5f));
    }

    private void showReplayLibrary() {
        List<String> saved = MatchReplay.Store.listIds(a);
        if (saved.isEmpty()) {
            new KxDialog(a).setTitle("Replay tersimpan")
                    .setMessage("Belum ada replay pertandingan. Putar atau simulasikan laga untuk membuat replay.")
                    .setPositiveButton("OK", null).show();
            return;
        }
        List<String> ids = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (int i = 0; i < saved.size() && ids.size() < 12; i++) {
            String id = saved.get(i);
            try {
                MatchReplay.Recording recording = MatchReplay.Store.load(a, id);
                ids.add(id);
                String date = DateTimeFormatter.ofPattern("dd MMM HH:mm", Locale.getDefault())
                        .withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(recording.createdAtMillis));
                labels.add(recording.homeName + "  " + recording.homeGoals() + " - "
                        + recording.awayGoals() + "  " + recording.awayName + "\n" + date);
            } catch (Exception ignored) {
                // One damaged file must not prevent other valid replays from appearing.
            }
        }
        if (ids.isEmpty()) {
            new KxDialog(a).setTitle("Replay tersimpan")
                    .setMessage("File replay ditemukan, tetapi tidak ada yang bisa dibaca.")
                    .setPositiveButton("OK", null).show();
            return;
        }
        new KxDialog(a).setTitle("REPLAY PERTANDINGAN")
                .setItems(labels.toArray(new String[0]), (d, which) -> {
                    if (which >= 0 && which < ids.size()) MatchReplayDialog.show(a, ids.get(which));
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    /** Play the next Offline career fixture with direct player controls, then commit the real result. */
    private void playCareerFixture() {
        try {
            if (repo.readOnlyReason() != null) {
                toast(repo.readOnlyReason());
                return;
            }
            final int round = MatchDay.nextRound(repo);
            if (round < 0) {
                toast("Tidak ada pertandingan tersisa untuk dimainkan.");
                return;
            }
            host.career().backup("sebelum mainkan pertandingan pekan " + round);
            final Tactics tactics = TacticsStore.current(a, repo);
            final MatchDay.Fixture fixture = MatchDay.nextFixture(repo);
            if (fixture.round != round) {
                throw new IllegalStateException("Jadwal berubah. Buka ulang halaman Master League.");
            }

            final long userTeamId = sd.myTeam();
            final long opponentTeamId = fixture.mineIsHome ? fixture.away : fixture.home;
            final String homeName = sd.clubName(fixture.home);
            final String awayName = sd.clubName(fixture.away);
            final PlayMatch game = new PlayMatch(
                    fixture.mine, fixture.opponent, fixture.names, fixture.seed, tactics, fixture.bench);
            final MatchReplay.Recorder recorder = new MatchReplay.Recorder(
                    homeName, awayName, fixture.seed, fixture.mineIsHome, game);
            game.setReplayRecorder(recorder);
            final boolean[] committed = {false};

            final Runnable commitResult = () -> {
                if (committed[0]) return;
                committed[0] = true;
                try {
                    // The in-game exit confirmation explicitly promises that KeeyX will calculate the final result.
                    if (!game.finished) game.finishNow();
                    MatchEngine.Result result = game.toResult(fixture.mineIsHome, fixture.seed);
                    JSONObject stats = game.statisticsSnapshot(userTeamId, opponentTeamId, fixture.mineIsHome);
                    MatchDay.Report report = MatchDay.playNextRound(repo, result, tactics, stats);
                    shell.refresh();
                    showSkipResult(report);

                    final android.content.Context replayContext = a.getApplicationContext();
                    new Thread(() -> {
                        try {
                            final String replayId = MatchReplay.Store.save(replayContext, recorder);
                            a.runOnUiThread(() -> {
                                if (!a.isFinishing() && !a.isDestroyed())
                                    offerMatchReplay(replayId, homeName, awayName);
                            });
                        } catch (java.io.IOException replayError) {
                            final String message = GameLabels.msg(replayError);
                            a.runOnUiThread(() -> {
                                if (!a.isFinishing() && !a.isDestroyed())
                                    toast("Hasil pertandingan tersimpan, tetapi replay gagal disimpan: " + message);
                            });
                        }
                    }, "KeeyX-PlayableMatch-Replay").start();
                } catch (Exception saveError) {
                    toast("Gagal menyimpan hasil pertandingan: " + GameLabels.msg(saveError));
                }
            };

            PlayMatchView.show(a, game, homeName, awayName, fixture.mineIsHome,
                    new PlayMatchView.Callback() {
                        @Override public void finished(PlayMatch completed) { commitResult.run(); }
                        @Override public void quit(PlayMatch current) { commitResult.run(); }
                    });
        } catch (Exception e) {
            toast("Pertandingan tidak dapat dimulai: " + GameLabels.msg(e));
        }
    }

    private void confirmSkip() {
        if (!VipStatus.require(a, NativeVipAccessPolicy.Feature.MATCH_SIMULATION)) return;
        int r = MatchDay.nextRound(repo);
        if (r < 0) { toast("Tidak ada pekan yang bisa dilewati"); return; }
        String[] opts = {Lang.t("Simulasikan hasil"), Lang.t("Tonton simulasi")};
        new KxDialog(a)
                .setTitle("Pekan " + r)
                .setItems(opts, (d, w) -> {
                    if (w == 0) runRound(r, false);
                    else if (w == 1) runRound(r, true);
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void runRound(int r, boolean watch) {
        try {
            host.career().backup("sebelum lewati pekan " + r);
            final Tactics tactics = TacticsStore.current(a, repo);
            final MatchDay.Fixture fixture = MatchDay.nextFixture(repo);
            if (fixture.round != r) throw new IllegalStateException("Pekan pertandingan berubah. Muat ulang jadwal.");
            final long userTeamId = sd.myTeam();
            final long opponentTeamId = fixture.mineIsHome ? fixture.away : fixture.home;
            final AIMatchSimulation simulation = new AIMatchSimulation(
                    fixture.mine, fixture.opponent, fixture.names, fixture.seed,
                    tactics, fixture.bench, fixture.mineIsHome, userTeamId, opponentTeamId);
            final String homeName = sd.clubName(fixture.home);
            final String awayName = sd.clubName(fixture.away);
            simulation.prepareReplay(homeName, awayName);
            final boolean[] committed = {false};

            final Runnable commitResult = () -> {
                if (committed[0]) return;
                committed[0] = true;
                try {
                    if (!simulation.isFinished()) simulation.finishNow();
                    final MatchEngine.Result actualResult = simulation.result();
                    final org.json.JSONObject actualStats = simulation.statisticsSnapshot();
                    final MatchDay.Report report = MatchDay.playNextRound(repo, actualResult, tactics, actualStats);
                    shell.refresh();
                    showSkipResult(report);
                    final android.content.Context replayContext = a.getApplicationContext();
                    new Thread(() -> {
                        try {
                            final String replayId = simulation.saveReplay(replayContext);
                            a.runOnUiThread(() -> {
                                if (!a.isFinishing() && !a.isDestroyed())
                                    offerMatchReplay(replayId, homeName, awayName);
                            });
                        } catch (java.io.IOException replayError) {
                            final String message = GameLabels.msg(replayError);
                            a.runOnUiThread(() -> {
                                if (!a.isFinishing() && !a.isDestroyed())
                                    toast("Hasil laga tersimpan, tetapi replay gagal disimpan: " + message);
                            });
                        }
                    }, "KeeyX-MatchReplay-Writer").start();
                } catch (Exception saveError) {
                    toast("Gagal menyimpan hasil laga AI: " + GameLabels.msg(saveError));
                }
            };

            if (watch) {
                PlayMatchView.showSpectator(a, simulation, homeName, awayName,
                        fixture.mineIsHome, fixture.home, fixture.away, new PlayMatchView.Callback() {
                            @Override public void finished(PlayMatch game) { commitResult.run(); }
                            @Override public void quit(PlayMatch game) { commitResult.run(); }
                        });
            } else {
                // Skip Match advances exactly the same 60 Hz AI simulation used by Watch.
                simulation.finishNow();
                commitResult.run();
            }
        } catch (Exception e) { toast("Gagal: " + GameLabels.msg(e)); }
    }

    private void offerMatchReplay(String replayId, String homeName, String awayName) {
        new KxDialog(a)
                .setTitle("Replay pertandingan siap")
                .setMessage(homeName + " vs " + awayName + "\nReplay 3D disimpan di perangkat ini.")
                .setPositiveButton("Tonton Replay", (d, w) -> MatchReplayDialog.show(a, replayId))
                .setNegativeButton("Nanti", null)
                .show();
    }

    /** Hasil mesin simulasi hanya menyimpan skor/event gol; statistik visual bukan data faktual. */
    private void showSkipResult(MatchDay.Report rep) {
        showSkipResult(rep, null, true, 0, null);
    }

    private void showSkipResult(MatchDay.Report rep, MatchStats st, boolean team0IsHome, int myTeam, NameFn nm) {
        StringBuilder m = new StringBuilder();
        m.append(sd.clubName(rep.home)).append("  ").append(rep.homeGoals).append(" - ").append(rep.awayGoals)
                .append("  ").append(sd.clubName(rep.away));
        if (!rep.myScorers.isEmpty()) {
            m.append("\n\nGol:");
            for (String g : rep.myScorers) m.append("\n• ").append(g);
        }
        m.append("\n\n").append(rep.otherMatches).append(" laga lain pekan ini ikut dihitung.");
        if (rep.trainingGains != null && !rep.trainingGains.isEmpty()) {
            m.append("\n\nLatihan:");
            for (String g : rep.trainingGains) m.append("\n• ").append(g);
        }
        if (rep.seasonFinished) m.append("\n\nMusim liga selesai.");
        String t = "WIN".equals(rep.result) ? "Menang" : "DRAW".equals(rep.result) ? "Seri" : "Kalah";
        showReport(t + " · Pekan " + rep.round, m.toString(), sd.clubName(rep.home), sd.clubName(rep.away), st, team0IsHome, myTeam, nm);
    }


    // ------------------------------------------------------------------ laga online + rank
    private boolean onlineMode;
    private volatile boolean onlineCancel;
    private AlertDialog rankDialog;

    /** Semua mode main bersama dalam satu kartu: realtime, simulasi, rank, dan tanding lokal. */
    private static final String PES_PACKAGE = "com.pes2018.port";

    /** Membuka game PES 2018 port. Masuk ke pertandingan dilakukan di dalam PES (tidak bisa dipicu dari luar). */
    private void openPes() {
        android.content.Intent i = a.getPackageManager().getLaunchIntentForPackage(PES_PACKAGE);
        if (i == null) { toast("Game PES belum terpasang (" + PES_PACKAGE + ")."); return; }
        i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
        try { a.startActivity(i); } catch (Exception e) { toast("Gagal membuka PES: " + GameLabels.msg(e)); }
    }

    private View playTogetherPanel() {
        LinearLayout p = ui.section("MAIN BERSAMA", "online & lokal");
        android.widget.Button live = ui.accentButton("Laga realtime");
        live.setOnClickListener(v -> startOnline(true));
        p.addView(live);
        p.addView(ui.text("Atur formasi, gaya main, dan ganti pemain langsung saat laga berjalan.", 11, ui.MUTED, false), ui.margins(2, 4, 2, 10));
        LinearLayout row = ui.hbox();
        android.widget.Button sim = ui.button("Simulasi", false);
        sim.setOnClickListener(v -> startOnline(false));
        android.widget.Button rank = ui.button("Rank", false);
        rank.setOnClickListener(v -> showOnlineRank("goals"));
        row.addView(sim, ui.weight(1, 0));
        row.addView(rank, ui.weight(1, 8));
        p.addView(row);
        if (host.save() != null) {
            p.addView(ui.divider(), ui.margins(0, 12, 0, 12));
            p.addView(localMatchButton());
            p.addView(ui.text("Tanding lokal: 2 HP di Wi-Fi/hotspot yang sama, tanpa akun.", 11, ui.MUTED, false), ui.margins(2, 4, 2, 0));
        }
        return p;
    }

    private String prepareOnlineTokenOnWorker(NativeBackendConfig cfg) {
        if (cfg == null || !cfg.hasApiEndpoint())
            throw new IllegalStateException("Server KeeyX belum dikonfigurasi.");
        if (!KxAccount.hasLogin(a))
            throw new IllegalStateException("Login akun KeeyX terlebih dahulu.");
        String token = KxAccount.prepareCloudAccessToken(a);
        if (token == null || token.trim().isEmpty())
            throw new IllegalStateException("Sesi akun tidak dapat diperbarui. Login kembali.");
        return token;
    }

    private String onlineToken(NativeBackendConfig cfg) {
        if (!cfg.hasApiEndpoint()) { toast("Server KeeyX belum dikonfigurasi."); return null; }
        NativeAccountSessionStore st = KxAccount.store(a);
        String token = st.accessToken();
        if (token == null && st.refreshToken() == null) { toast("Login akun dulu untuk laga online."); shell.open("settings", "Akun"); return null; }
        if (token == null || st.accessExpiresAt() < System.currentTimeMillis() / 1000L + 60) {
            // Token akses berlaku singkat: perbarui di latar lalu minta ketuk sekali lagi.
            KxAccount.refresh(a, null);
            toast("Menyegarkan sesi akun… ketuk sekali lagi.");
            return null;
        }
        return token;
    }

    /** Online memakai roster resmi server; tidak membaca repo, activeSave, atau .Xsave Offline. */
    private void startOnline(final boolean live) {
        final NativeBackendConfig cfg = NativeBackendConfig.fromBuildConfig();
        if (!KxAccount.hasLogin(a)) { toast("Login akun KeeyX terlebih dahulu."); return; }
        new Thread(() -> {
            try {
                final String token = prepareOnlineTokenOnWorker(cfg);
                NativeOnlineApiClient api = new NativeOnlineApiClient(cfg.apiBaseUrl);
                JSONObject mine = api.myLeagues(token);
                JSONArray leagues = mine.optJSONArray("leagues");
                JSONObject chosen = leagues != null && leagues.length() > 0 ? leagues.optJSONObject(0) : null;
                if (chosen == null) throw new IllegalStateException("Daftar Liga Online terlebih dahulu agar roster resmi tersedia.");
                String seasonId = chosen.optString("season_id", "");
                if (!seasonId.matches("[0-9a-fA-F-]{36}")) throw new IllegalStateException("Musim Liga Online tidak valid.");
                JSONArray players = api.leagueRoster(token, seasonId).optJSONArray("players");
                if (players == null || players.length() != 30) throw new IllegalStateException("Roster Online server harus berisi tepat 30 pemain.");
                ArrayList<String> keys = new ArrayList<>(), labels = new ArrayList<>();
                for (int i = 0; i < players.length(); i++) {
                    JSONObject row = players.optJSONObject(i);
                    if (row == null) throw new IllegalStateException("Data roster Online rusak.");
                    String card = row.optString("card_id", ""), serial = row.optString("serial_id", "");
                    if (card.isEmpty() || serial.isEmpty()) throw new IllegalStateException("Identitas pemain Online tidak valid.");
                    JSONObject player = row.optJSONObject("player");
                    if (player == null) player = new JSONObject();
                    keys.add(card + ":" + serial);
                    labels.add(player.optString("name", player.optString("short_name", "Pemain " + (i + 1))));
                }
                a.runOnUiThread(() -> chooseOnlineStartingXi(token, seasonId, live, keys, labels));
            } catch (Exception e) {
                a.runOnUiThread(() -> toast(GameLabels.msg(e)));
            }
        }, "keeyx-online-roster").start();
    }

    private void chooseOnlineStartingXi(String token, String seasonId, boolean live,
            ArrayList<String> keys, ArrayList<String> labels) {
        final boolean[] checked = new boolean[keys.size()];
        new KxDialog(a).setTitle("PILIH STARTING XI · 11 PEMAIN")
            .setMessage("Pilih 11 pemain dari roster resmi server. Save Offline tidak digunakan.")
            .setMultiChoiceItems(labels.toArray(new String[0]), checked, (dialog, which, selected) -> checked[which] = selected)
            .setNegativeButton("Batal", null)
            .setPositiveButton("Lanjut", (dialog, which) -> {
                JSONArray xi = new JSONArray();
                java.util.HashSet<String> used = new java.util.HashSet<>();
                for (int i = 0; i < checked.length; i++) if (checked[i]) {
                    xi.put(keys.get(i));
                    used.add(keys.get(i));
                }
                if (xi.length() != 11) { toast("Pilih tepat 11 pemain utama."); return; }
                chooseOnlineBench(token, seasonId, live, keys, labels, xi, used);
            }).show();
    }

    private void chooseOnlineBench(String token, String seasonId, boolean live,
            ArrayList<String> keys, ArrayList<String> labels, JSONArray xi, java.util.Set<String> used) {
        ArrayList<String> benchKeys = new ArrayList<>(), benchLabels = new ArrayList<>();
        for (int i = 0; i < keys.size(); i++) if (!used.contains(keys.get(i))) {
            benchKeys.add(keys.get(i));
            benchLabels.add(labels.get(i));
        }
        final boolean[] checked = new boolean[benchKeys.size()];
        new KxDialog(a).setTitle("PILIH CADANGAN · 13 PEMAIN")
            .setMessage("Pilih 13 pemain dari sisa roster resmi.")
            .setMultiChoiceItems(benchLabels.toArray(new String[0]), checked, (dialog, which, selected) -> checked[which] = selected)
            .setNegativeButton("Kembali", (dialog, which) -> chooseOnlineStartingXi(token, seasonId, live, keys, labels))
            .setPositiveButton("Mulai matchmaking", (dialog, which) -> {
                JSONArray bench = new JSONArray();
                for (int i = 0; i < checked.length; i++) if (checked[i]) bench.put(benchKeys.get(i));
                if (bench.length() != 13) { toast("Pilih tepat 13 pemain cadangan."); return; }
                JSONObject tactics = new JSONObject();
                try {
                    tactics.put("f", TacticsStore.formation(a, true));
                    tactics.put("s", TacticsStore.style(a, true));
                } catch (org.json.JSONException e) {
                    toast(GameLabels.msg(e));
                    return;
                }
                startOnlineQueue(token, seasonId, xi, bench, tactics, live);
            }).show();
    }

    private void startOnlineQueue(String token, String seasonId, JSONArray xi, JSONArray bench,
            JSONObject tactics, boolean live) {
        onlineCancel = false;
        final AlertDialog wait = new KxDialog(a).setTitle(live ? "Laga online realtime" : "Laga online")
            .setMessage("Mencari lawan…")
            .setNegativeButton("Batal", (dialog, which) -> onlineCancel = true).setCancelable(false).show();
        new Thread(() -> {
            final NativeOnlineApiClient api = new NativeOnlineApiClient(NativeBackendConfig.fromBuildConfig().apiBaseUrl);
            try {
                NativeOnlineApiClient.Match found = api.joinOfficial(token, seasonId, xi, bench, tactics, live);
                long deadline = System.currentTimeMillis() + 40000;
                while (found == null && !onlineCancel && System.currentTimeMillis() < deadline) {
                    Thread.sleep(2000);
                    found = api.poll(token);
                }
                if (found == null) {
                    try { api.leave(token); } catch (Exception ignored) { }
                    final boolean cancelled = onlineCancel;
                    a.runOnUiThread(() -> {
                        KxDialog.close(wait);
                        if (!cancelled) toast("Belum ada lawan online. Coba lagi sebentar lagi.");
                    });
                    return;
                }
                final NativeOnlineApiClient.Match match = found;
                if (live) {
                    a.runOnUiThread(() -> {
                        KxDialog.close(wait);
                        new LiveOnlineMatch(a, ui, NativeBackendConfig.fromBuildConfig().apiBaseUrl, token, match).start();
                    });
                    return;
                }
                final LocalMatch.Outcome outcome = LocalMatch.resolve(match.home, match.away, match.iAmHome);
                outcome.verified = true;
                final JSONArray goals = new JSONArray();
                for (MatchEngine.Goal goal : outcome.result.goals) {
                    JSONObject item = new JSONObject().put("s", goal.side).put("m", goal.minute).put("p", stripSide(goal.scorer));
                    item.put("a", goal.assist == null ? JSONObject.NULL : stripSide(goal.assist));
                    goals.put(item);
                }
                try { api.report(token, match.id, goals); } catch (Exception ignored) { }
                a.runOnUiThread(() -> {
                    KxDialog.close(wait);
                    onlineMode = true;
                    watchLocal(outcome);
                });
            } catch (Exception e) {
                a.runOnUiThread(() -> { KxDialog.close(wait); toast(GameLabels.msg(e)); });
            }
        }, "keeyx-online").start();
    }

    private static String stripSide(String key) {
        return key != null && (key.startsWith("h:") || key.startsWith("a:")) ? key.substring(2) : key;
    }

    /** Satu tabel: tap judul kolom Gol / Ast / Rating untuk mengganti urutan. */
    private void showOnlineRank(final String sort) { showOnlineRank(sort, "", 0, ""); }

    private void showOnlineRank(final String sort, final String query) { showOnlineRank(sort,query,0,""); }

    private void showOnlineRank(final String sort, final String query, final int division, final String seasonId) {
        final NativeBackendConfig cfg = NativeBackendConfig.fromBuildConfig();
        if (!KxAccount.hasLogin(a)) { toast("Login akun KeeyX terlebih dahulu."); return; }
        new Thread(() -> {
            try {
                final String token = prepareOnlineTokenOnWorker(cfg);
                final List<NativeOnlineApiClient.Row> rows = new NativeOnlineApiClient(cfg.apiBaseUrl).rank(token, sort, query, division, seasonId);
                a.runOnUiThread(() -> renderRank(rows, sort, query, division, seasonId));
            } catch (Exception e) {
                a.runOnUiThread(() -> toast(GameLabels.msg(e)));
            }
        }, "keeyx-rank").start();
    }

    private void renderRank(List<NativeOnlineApiClient.Row> rows, String sort, String query) { renderRank(rows,sort,query,0,""); }

    private void renderRank(List<NativeOnlineApiClient.Row> rows, String sort, String query, int division, String seasonId) {
        LinearLayout box = ui.vbox();
        box.setPadding(ui.dp(16), ui.dp(2), ui.dp(16), ui.dp(8));
        box.addView(ui.text("Cari pemain atau klub, lalu pilih urutan statistik.", 11, ui.MUTED, false), ui.margins(0, 0, 0, 8));
        LinearLayout searchRow = ui.hbox();
        android.widget.EditText search = new android.widget.EditText(a);
        search.setSingleLine(true); search.setText(query == null ? "" : query);
        search.setHint("Nama pemain / klub"); search.setTextColor(ui.TEXT); search.setHintTextColor(ui.MUTED);
        searchRow.addView(search, ui.weight(1, 0));
        android.widget.Button find = ui.button("Cari", true);
        find.setOnClickListener(v -> showOnlineRank(sort, search.getText().toString().trim(), division, seasonId));
        searchRow.addView(find, new LinearLayout.LayoutParams(-2, -2));
        box.addView(searchRow, ui.margins(0, 0, 0, 8));
        LinearLayout filterRow=ui.hbox();
        android.widget.EditText divInput=new android.widget.EditText(a);divInput.setSingleLine(true);divInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        divInput.setHint("Divisi 1-10 (opsional)");divInput.setTextColor(ui.TEXT);divInput.setHintTextColor(ui.MUTED);
        if(division>0)divInput.setText(String.valueOf(division));
        filterRow.addView(divInput,ui.weight(0.9f,0));
        final String[] selectedSeason={seasonId==null?"":seasonId};
        android.widget.Button seasonPicker=ui.button(selectedSeason[0].isEmpty()?"Semua musim":"Musim dipilih",false);
        seasonPicker.setOnClickListener(v->{int d=0;try{String raw=divInput.getText().toString().trim();if(!raw.isEmpty())d=Integer.parseInt(raw);if(d<0||d>10)throw new NumberFormatException();}catch(Exception ex){toast("Divisi harus 1 sampai 10.");return;}
            final int divisionFilter=d;seasonPicker.setEnabled(false);new Thread(()->{try{NativeBackendConfig localCfg=NativeBackendConfig.fromBuildConfig();String freshToken=prepareOnlineTokenOnWorker(localCfg);JSONArray options=new NativeOnlineApiClient(localCfg.apiBaseUrl).rankSeasons(freshToken,divisionFilter);a.runOnUiThread(()->{seasonPicker.setEnabled(true);if(options==null||options.length()==0){toast("Belum ada musim yang tersedia untuk akun/divisi ini.");return;}ArrayList<String> labels=new ArrayList<>();ArrayList<String> ids=new ArrayList<>();labels.add("Semua musim");ids.add("");for(int i=0;i<options.length();i++){JSONObject item=options.optJSONObject(i);if(item==null)continue;String id=item.optString("season_id","");if(id.isEmpty())continue;labels.add("Divisi "+item.optInt("division")+" · Musim "+item.optInt("season_no")+" · "+item.optString("league_name","Liga KeeyX"));ids.add(id);}new KxDialog(a).setTitle("PILIH MUSIM").setItems(labels.toArray(new String[0]),(dialog,index)->{if(index>=0&&index<ids.size()){selectedSeason[0]=ids.get(index);seasonPicker.setText(index==0?"Semua musim":labels.get(index));}}).setNegativeButton("Batal",null).show();});}catch(Exception ex){a.runOnUiThread(()->{seasonPicker.setEnabled(true);toast(GameLabels.msg(ex));});}},"keeyx-rank-seasons").start();});
        filterRow.addView(seasonPicker,ui.weight(1.5f,0));
        android.widget.Button filter=ui.button("Terapkan",false);
        filter.setOnClickListener(v->{int d=0;try{String raw=divInput.getText().toString().trim();if(!raw.isEmpty())d=Integer.parseInt(raw);if(d<0||d>10)throw new NumberFormatException();}catch(Exception ex){toast("Divisi harus 1 sampai 10.");return;}showOnlineRank(sort,search.getText().toString().trim(),d,selectedSeason[0]);});
        filterRow.addView(filter,new LinearLayout.LayoutParams(-2,-2));
        box.addView(filterRow,ui.margins(0,0,0,6));
        android.widget.Button report=ui.button("Laporan akhir musim",false);
        report.setOnClickListener(v->{if(selectedSeason[0].isEmpty()){toast("Pilih musim tertentu terlebih dahulu.");return;}showOnlineSeasonReport(selectedSeason[0]);});
        box.addView(report,new LinearLayout.LayoutParams(-1,-2));
        box.addView(ui.text(division>0?"Filter divisi "+division+(seasonId.isEmpty()?"":" · musim terpilih"):"Tanpa filter divisi: semua divisi",10,ui.MUTED,false));
        LinearLayout head = ui.hbox();
        head.addView(rankCell("#", false, null, Gravity.START), ui.weight(0.6f, 0));
        head.addView(rankCell("Pemain", false, null, Gravity.START), ui.weight(3f, 0));
        head.addView(rankCell("Gol", "goals".equals(sort), "goals", Gravity.CENTER), ui.weight(0.8f, 0));
        head.addView(rankCell("Ast", "assists".equals(sort), "assists", Gravity.CENTER), ui.weight(0.8f, 0));
        head.addView(rankCell("Main", "appearances".equals(sort), "appearances", Gravity.CENTER), ui.weight(0.8f, 0));
        head.addView(rankCell("CS", "clean_sheets".equals(sort), "clean_sheets", Gravity.CENTER), ui.weight(0.8f, 0));
        head.addView(rankCell("Rating", "rating".equals(sort), "rating", Gravity.CENTER), ui.weight(1f, 0));
        box.addView(head, ui.margins(0, 0, 0, 6));
        box.addView(ui.divider());
        if (rows.isEmpty()) {
            box.addView(ui.text("Belum ada laga online yang tercatat.", 13, ui.MUTED, false), ui.margins(0, 16, 0, 8));
        }
        int no = 1;
        for (NativeOnlineApiClient.Row r : rows) {
            LinearLayout row = ui.hbox();
            row.setPadding(0, ui.dp(8), 0, ui.dp(8));
            int medal = no == 1 ? KxUi.GOLD : no == 2 ? 0xFFC5CDD9 : no == 3 ? 0xFFD08C5B : ui.MUTED;
            row.addView(ui.text(String.valueOf(no), 13, medal, no <= 3), ui.weight(0.6f, 0));
            LinearLayout who = ui.vbox();
            who.addView(ui.text(r.name, 13, ui.TEXT, true));
            who.addView(ui.text(r.club + " · " + r.matches + " laga", 10, ui.MUTED, false));
            row.addView(who, ui.weight(3f, 0));
            row.setOnClickListener(v -> showOnlinePlayerProfile(r.key));
            row.addView(num(String.valueOf(r.goals), "goals".equals(sort)), ui.weight(0.8f, 0));
            row.addView(num(String.valueOf(r.assists), "assists".equals(sort)), ui.weight(0.8f, 0));
            row.addView(num(String.valueOf(r.appearances), "appearances".equals(sort)), ui.weight(0.8f, 0));
            row.addView(num(String.valueOf(r.cleanSheets), "clean_sheets".equals(sort)), ui.weight(0.8f, 0));
            row.addView(num(String.format(Locale.US, "%.1f", r.rating), "rating".equals(sort)), ui.weight(1f, 0));
            box.addView(row);
            box.addView(ui.divider());
            no++;
        }
        android.widget.ScrollView sv = new android.widget.ScrollView(a);
        sv.addView(box);
        if (rankDialog != null) KxDialog.close(rankDialog);
        rankDialog = new KxDialog(a).setTitle("Rank online").setView(sv).setNegativeButton("Tutup", null).show();
    }

    private void showOnlineSeasonReport(final String seasonId) {
        final NativeBackendConfig cfg=NativeBackendConfig.fromBuildConfig();
        if(!KxAccount.hasLogin(a)||seasonId==null||seasonId.isEmpty())return;
        new Thread(()->{
            try{
                final String token=prepareOnlineTokenOnWorker(cfg);
                JSONObject response=new NativeOnlineApiClient(cfg.apiBaseUrl).leagueSeasonReport(token,seasonId);
                JSONObject season=response.optJSONObject("season");
                JSONObject report=response.optJSONObject("report");
                if(season==null)throw new IllegalStateException("Laporan musim belum tersedia atau musim belum selesai.");
                a.runOnUiThread(()->{
                    LinearLayout content=ui.vbox();content.setPadding(ui.dp(16),ui.dp(8),ui.dp(16),ui.dp(12));
                    content.addView(ui.text(season.optString("league_name","Liga KeeyX")+" · Divisi "+season.optInt("division")+" · Musim "+season.optInt("season_no"),14,ui.TEXT,true));
                    content.addView(ui.text("Posisi akhir: "+season.optInt("final_position")+" · "+season.optString("movement","-")+" · "+season.optInt("reward_points")+" poin penghargaan",12,ui.MUTED,false),ui.margins(0,4,0,12));
                    addSeasonReportRows(content,"TOP SKOR",report==null?null:report.optJSONArray("top_scorers"),"goals");
                    addSeasonReportRows(content,"STATISTIK KLUB",report==null?null:report.optJSONArray("club_summary"),"clubs");
                    addSeasonReportRows(content,"KLASEMEN AKHIR",report==null?null:report.optJSONArray("standings"),"table");
                    android.widget.ScrollView scroll=new android.widget.ScrollView(a);scroll.addView(content);
                    new KxDialog(a).setTitle("LAPORAN AKHIR MUSIM").setView(scroll).setPositiveButton("Tutup",null).show();
                });
            }catch(Exception e){a.runOnUiThread(()->toast(GameLabels.msg(e)));}
        },"keeyx-season-report").start();
    }

    private void addSeasonReportRows(LinearLayout parent,String title,JSONArray rows,String type){
        LinearLayout section=ui.section(title,null);
        if(rows==null||rows.length()==0){section.addView(ui.text("Belum ada data.",12,ui.MUTED,false));parent.addView(section,ui.margins(0,8,0,0));return;}
        int limit=Math.min(rows.length(),type.equals("table")?20:10);
        for(int i=0;i<limit;i++){
            JSONObject x=rows.optJSONObject(i);if(x==null)continue;
            String left,right;
            if("goals".equals(type)){left=(i+1)+". "+x.optString("name","Pemain")+" · "+x.optString("club","-");right=x.optInt("goals")+" G / "+x.optInt("assists")+" A";}
            else if("clubs".equals(type)){left=x.optString("club","Klub");right=x.optInt("goals")+" gol · "+x.optInt("players")+" pemain";}
            else {left=(i+1)+". "+x.optString("club_name","Klub");right=x.optInt("points")+" poin · "+x.optInt("goals_for")+":"+x.optInt("goals_against");}
            section.addView(ui.text(left+"     "+right,11.5f,ui.TEXT,i<3),ui.margins(0,4,0,4));
        }
        parent.addView(section,ui.margins(0,8,0,0));
    }

    private void showOnlinePlayerProfile(final String playerKey) {
        final NativeBackendConfig cfg = NativeBackendConfig.fromBuildConfig();
        if (!KxAccount.hasLogin(a) || playerKey == null || playerKey.isEmpty()) return;
        new Thread(() -> {
            try {
                final String token = prepareOnlineTokenOnWorker(cfg);
                JSONObject p = new NativeOnlineApiClient(cfg.apiBaseUrl).playerProfile(token, playerKey);
                if (p == null) throw new IllegalStateException("Profil pemain tidak ditemukan.");
                final JSONObject data = p;
                a.runOnUiThread(() -> {
                    String details = data.optString("club", "-") + "\n\n" +
                        "Gol: " + data.optInt("goals") + "\n" +
                        "Assist: " + data.optInt("assists") + "\n" +
                        "Pertandingan: " + data.optInt("matches") + "\n" +
                        "Penampilan: " + data.optInt("appearances") + "\n" +
                        "Clean sheet: " + data.optInt("clean_sheets") + "\n" +
                        "Kartu kuning: " + data.optInt("yellow_cards") + "\n" +
                        "Kartu merah: " + data.optInt("red_cards") + "\n" +
                        "Penyelamatan: " + data.optInt("saves") + "\n" +
                        "Rating rata-rata: " + String.format(Locale.US, "%.1f", data.optDouble("rating")) + "\n" +
                        "Gol/laga: " + String.format(Locale.US, "%.2f", data.optDouble("goals_per_match")) + "\n" +
                        "Assist/laga: " + String.format(Locale.US, "%.2f", data.optDouble("assists_per_match"));
                    JSONArray clubHistory = data.optJSONArray("club_history");
                    if (clubHistory != null && clubHistory.length() > 0) {
                        StringBuilder history = new StringBuilder("\n\nRiwayat klub per musim\n");
                        for (int i = 0; i < clubHistory.length(); i++) {
                            JSONObject h = clubHistory.optJSONObject(i); if (h == null) continue;
                            history.append("• ").append(h.optString("club", "-"))
                                .append(" · Divisi ").append(h.optInt("division"))
                                .append(" · Musim ").append(h.optInt("season_no"))
                                .append(" · ").append(h.optInt("goals")).append(" gol / ")
                                .append(h.optInt("assists")).append(" assist\n");
                        }
                        details += history.toString();
                    }
                    new KxDialog(a).setTitle(data.optString("name", "Profil pemain"))
                        .setMessage(details).setPositiveButton("Tutup", null).show();
                });
            } catch (Exception e) { a.runOnUiThread(() -> toast(GameLabels.msg(e))); }
        }, "keeyx-player-profile").start();
    }

    private TextView num(String s, boolean active) {
        TextView t = ui.text(s, 13, active ? ui.ACCENT : ui.TEXT, active);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private TextView rankCell(String label, boolean active, final String sortKey, int gravity) {
        TextView t = ui.text(label + (active ? " ▼" : ""), 11, active ? ui.ACCENT : ui.MUTED, true);
        t.setGravity(gravity);
        if (sortKey != null) {
            t.setPadding(0, ui.dp(8), 0, ui.dp(8));
            t.setOnClickListener(v -> showOnlineRank(sortKey));
        }
        return t;
    }

    // ------------------------------------------------------------------ tanding lokal
    private LocalMatch localMatch;

    private View localMatchButton() {
        android.widget.Button b = ui.button("Tanding lokal", false);
        b.setOnClickListener(v -> {
            new KxDialog(a)
                    .setTitle("Tanding lokal")
                    .setMessage("Laga persahabatan 2 HP (Wi-Fi/hotspot sama). Save tidak diubah.")
                    .setPositiveButton("Jadi tuan rumah", (d, w) -> startLocal(true))
                    .setNegativeButton("Gabung", (d, w) -> startLocal(false))
                    .setNeutralButton("Batal", null)
                    .show();
        });
        return b;
    }

    private JSONObject localTeam() throws Exception {
        long me = sd.myTeam();
        repo.stampOnlineBases();
        return LocalMatch.teamPayload(repo, sd.clubName(me), me, "", TacticsStore.current(a, repo, true), true);
    }

    private void startLocal(boolean asHost) {
        onlineMode = false;
        final JSONObject team;
        try { team = localTeam(); } catch (Exception e) { toast(GameLabels.msg(e)); return; }
        if (localMatch != null) localMatch.cancel();
        final LocalMatch lm = new LocalMatch();
        localMatch = lm;
        final AlertDialog wait = new KxDialog(a)
                .setTitle(asHost ? "Tuan rumah" : "Gabung")
                .setMessage(asHost ? "Menyiapkan…" : "Mencari tuan rumah di jaringan…")
                .setNegativeButton("Batal", (d, w) -> lm.cancel())
                .setCancelable(false)
                .show();
        final LocalMatch.Listener l = new LocalMatch.Listener() {
            @Override public void status(String m) { a.runOnUiThread(() -> wait.setMessage(m)); }
            @Override public void done(LocalMatch.Outcome o) { a.runOnUiThread(() -> { KxDialog.close(wait); watchLocal(o); }); }
            @Override public void failed(String m) { a.runOnUiThread(() -> { KxDialog.close(wait); toast(m); }); }
        };
        if (asHost) { lm.host(team, l); return; }
        new Thread(() -> {
            Object lock = KxNet.multicastLock(a);
            List<LocalMatch.Host> hosts;
            try { hosts = lm.discover(4000); } finally { KxNet.release(lock); }
            a.runOnUiThread(() -> {
                if (!wait.isShowing()) return;
                KxDialog.close(wait);
                pickHost(hosts, team, lm, l);
            });
        }, "keeyx-discover").start();
    }

    private void pickHost(List<LocalMatch.Host> hosts, JSONObject team, LocalMatch lm, LocalMatch.Listener l) {
        String[] items = new String[hosts.size() + 1];
        for (int i = 0; i < hosts.size(); i++) items[i] = hosts.get(i).name + "  ·  " + hosts.get(i).address;
        items[hosts.size()] = "Ketik IP tuan rumah…";
        new KxDialog(a)
                .setTitle(hosts.isEmpty() ? "Tuan rumah tidak ditemukan" : "Pilih tuan rumah")
                .setItems(items, (d, which) -> {
                    if (which < hosts.size()) joinWithDialog(hosts.get(which).address, team, lm, l);
                    else askIp(team, lm, l);
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void askIp(JSONObject team, LocalMatch lm, LocalMatch.Listener l) {
        final android.widget.EditText ip = new android.widget.EditText(a);
        ip.setHint("contoh 192.168.43.1");
        ip.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
        new KxDialog(a)
                .setTitle("IP tuan rumah")
                .setMessage("Lihat IP di layar HP tuan rumah.")
                .setView(ip)
                .setPositiveButton("Gabung", (d, w) -> joinWithDialog(ip.getText().toString().trim(), team, lm, l))
                .setNegativeButton("Batal", null)
                .show();
    }

    private void joinWithDialog(String address, JSONObject team, LocalMatch lm, LocalMatch.Listener outer) {
        final AlertDialog wait = new KxDialog(a)
                .setTitle("Gabung").setMessage("Menghubungkan…")
                .setNegativeButton("Batal", (d, w) -> lm.cancel()).setCancelable(false).show();
        lm.join(address, team, new LocalMatch.Listener() {
            @Override public void status(String m) { a.runOnUiThread(() -> wait.setMessage(m)); }
            @Override public void done(LocalMatch.Outcome o) { a.runOnUiThread(() -> { KxDialog.close(wait); watchLocal(o); }); }
            @Override public void failed(String m) { a.runOnUiThread(() -> { KxDialog.close(wait); toast(m); }); }
        });
    }

    /** Preview kedua starting XI sebelum kick-off; foto memakai identitas kartu yang tersedia. */
    private void watchLocal(LocalMatch.Outcome o) {
        showPreMatchLineup(o);
    }

    private void showPreMatchLineup(LocalMatch.Outcome o) {
        final LinearLayout content = ui.vbox();
        content.setPadding(ui.dp(14), ui.dp(8), ui.dp(14), ui.dp(10));
        content.addView(ui.text("SUSUNAN PEMAIN · SEBELUM KICK-OFF", 13, ui.TEXT, true));
        content.addView(ui.text("Periksa starting XI kedua klub sebelum pertandingan dimulai.", 11, ui.MUTED, false),
                ui.margins(0, 3, 0, 12));
        LinearLayout teams = ui.vbox();
        teams.addView(preMatchTeam(o.home, o.homeXi, o.names, "KANDANG"));
        teams.addView(ui.divider());
        teams.addView(preMatchTeam(o.away, o.awayXi, o.names, "TANDANG"));
        content.addView(teams);
        android.widget.ScrollView scroll = new android.widget.ScrollView(a);
        scroll.setFillViewport(false);
        scroll.addView(content);
        new KxDialog(a).setTitle(o.home.optString("club", "Kandang") + "  VS  " + o.away.optString("club", "Tandang"))
                .setView(scroll)
                .setPositiveButton("MULAI PERTANDINGAN", (d, w) ->
                        LiveMatchView.show(a, o.home.optString("club"), o.away.optString("club"),
                                o.homeXi, o.awayXi, o.result, o.names,
                                o.iAmHome ? o.homeT : o.awayT, o.iAmHome,
                                o.home.optLong("clubId", -1L), o.away.optLong("clubId", -1L),
                                () -> showLocalResult(o)))
                .setNegativeButton("Kembali", null)
                .setCancelable(false)
                .show();
    }

    private View preMatchTeam(JSONObject team, List<MatchEngine.Player> players,
                              Map<String, String> names, String side) {
        LinearLayout column = ui.vbox();
        column.setPadding(ui.dp(5), ui.dp(7), ui.dp(5), ui.dp(7));
        LinearLayout heading = ui.hbox();
        heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView sideTag = ui.text(side, 10, ui.ACCENT, true);
        heading.addView(sideTag, ui.weight(1, 0));
        int count = players == null ? 0 : players.size();
        TextView countTag = ui.text(count + " PEMAIN", 9, ui.TEXT, true);
        countTag.setPadding(ui.dp(8), ui.dp(4), ui.dp(8), ui.dp(4));
        countTag.setBackground(ui.rect(ui.PANEL2, 10, ui.LINE));
        heading.addView(countTag);
        column.addView(heading);
        column.addView(ui.text(team.optString("club", "Klub"), 14, ui.TEXT, true),
                ui.margins(0, 3, 0, 3));
        column.addView(ui.divider());
        for (int i = 0; players != null && i < players.size(); i++) {
            MatchEngine.Player player = players.get(i);
            String name = names == null ? "Pemain" : names.get(player.key);
            if (name == null || name.trim().isEmpty()) name = "Pemain " + (i + 1);
            LinearLayout row = ui.hbox();
            row.setGravity(Gravity.CENTER_VERTICAL);
            PlayerPhotoView photo = new PlayerPhotoView(a);
            photo.setPlayer(name, player.group);
            String key = player.key == null ? "" : player.key.replaceFirst("^[ha]:", "");
            String cardId = key;
            int colon = cardId.indexOf(':');
            if (colon >= 0) cardId = cardId.substring(0, colon);
            if (cardId.startsWith("c") || cardId.startsWith("n")) cardId = cardId.substring(1);
            photo.setCard(cardId);
            photo.setPesdbCard(cardId);
            row.addView(photo, new LinearLayout.LayoutParams(ui.dp(42), ui.dp(42)));
            LinearLayout detail = ui.vbox();
            detail.setPadding(ui.dp(5), 0, 0, 0);
            detail.addView(ui.text(name, 10, ui.TEXT, true));
            detail.addView(ui.text(player.group + " · " + Math.round(player.ca), 9, ui.MUTED, false));
            row.addView(detail, ui.weight(1, 0));
            column.addView(row, ui.margins(0, 0, 0, 7));
        }
        return column;
    }

    private void showLocalResult(LocalMatch.Outcome o) {
        MatchEngine.Result r = o.result;
        String hn = o.home.optString("club"), an = o.away.optString("club");
        StringBuilder m = new StringBuilder();
        m.append(hn).append("  ").append(r.home).append(" - ").append(r.away).append("  ").append(an);
        if (!r.goals.isEmpty()) m.append("\n");
        for (MatchEngine.Goal g : r.goals) {
            m.append("\n").append(g.minute).append("'  ").append(o.name(g.scorer));
            if (g.assist != null) m.append(" (").append(o.name(g.assist)).append(")");
            m.append("  · ").append(g.side == 0 ? hn : an);
        }
        m.append("\n\n").append(o.verified
                ? "✓ Perhitungan cocok di kedua HP. Catatan: skuad lawan belum diverifikasi server."
                : "⚠ Perhitungan berbeda di kedua HP. Samakan versi KeeyX.");
        int mine = o.iAmHome ? r.home : r.away, theirs = o.iAmHome ? r.away : r.home;
        String t = mine > theirs ? "Menang" : mine == theirs ? "Seri" : "Kalah";
        LiveMatchSim sim = new LiveMatchSim(o.homeXi, o.awayXi, o.result, o.names);
        sim.finishNow();
        showReport(t + (onlineMode ? " · Laga online" : " · Laga persahabatan"), m.toString(), hn, an, sim.stats, true, o.iAmHome ? 0 : 1, sim::nameOf);
    }

    // ------------------------------------------------------------------ laporan laga (statistik + rating)
    interface NameFn { String name(int i); }

    /**
     * @param st          statistik (indeks tim 0/1 di st)
     * @param team0IsHome tim 0 di st = tuan rumah?
     * @param myTeam      tim milikmu di st (0/1) untuk daftar rating
     */
    private void showReport(String title, String summary, String homeName, String awayName, MatchStats st,
                            boolean team0IsHome, int myTeam, NameFn nm) {
        if (st == null || nm == null) {
            new KxDialog(a).setTitle(title).setMessage(summary).setPositiveButton("OK", null).show();
            return;
        }
        final int home = team0IsHome ? 0 : 1;
        final int away = 1 - home;
        final String[] tabs = {"Overview", "Attack", "Passing", "Defense", "Players"};
        final LinearLayout content = ui.vbox();
        final LinearLayout page = ui.vbox();
        page.setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(12));
        page.addView(ui.text(summary, 13, ui.TEXT, false));

        LinearLayout teams = ui.hbox();
        teams.setGravity(Gravity.CENTER_VERTICAL);
        TextView hn = ui.text(homeName, 12, LiveMatchView.HOME, true);
        teams.addView(hn, ui.weight(1, 0));
        TextView an = ui.text(awayName, 12, LiveMatchView.AWAY, true);
        an.setGravity(Gravity.END);
        teams.addView(an, ui.weight(1, 0));
        page.addView(teams, ui.margins(0, 14, 0, 10));

        final String[] selected = {"Overview"};
        final LinearLayout tabHolder = ui.vbox();
        tabHolder.addView(buildMatchReportTabs(tabs, selected, tabHolder, content,
                st, nm, myTeam, home, away));
        page.addView(tabHolder, ui.margins(0, 0, 0, 10));
        page.addView(content);
        renderMatchReportTab(selected[0], content, st, nm, myTeam, home, away);

        android.widget.ScrollView sv = new android.widget.ScrollView(a);
        sv.setFillViewport(true);
        sv.addView(page);
        new KxDialog(a).setTitle(title).setView(sv).setPositiveButton("OK", null).show();
    }

    private View buildMatchReportTabs(String[] tabs, String[] selected, LinearLayout holder,
                                      LinearLayout content, MatchStats st, NameFn nm, int myTeam,
                                      int home, int away) {
        LinearLayout row = ui.hbox();
        for (String tab : tabs) {
            boolean active = selected[0].equals(tab);
            TextView chip = ui.text(tab, 11, active ? ui.ON_ACCENT : ui.TEXT, true);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(ui.dp(12), ui.dp(9), ui.dp(12), ui.dp(9));
            chip.setBackground(ui.rect(active ? ui.ACCENT : ui.PANEL2, 18, active ? 0 : ui.LINE));
            chip.setOnClickListener(v -> {
                selected[0] = tab;
                holder.removeAllViews();
                holder.addView(buildMatchReportTabs(tabs, selected, holder, content, st, nm,
                        myTeam, home, away));
                renderMatchReportTab(tab, content, st, nm, myTeam, home, away);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = ui.dp(6);
            row.addView(chip, lp);
        }
        return ui.hscroll(row);
    }

    private void renderMatchReportTab(String tab, LinearLayout content, MatchStats st, NameFn nm,
                                      int myTeam, int home, int away) {
        content.removeAllViews();
        if ("Overview".equals(tab)) {
            if (st.possession[0] + st.possession[1] > 0)
                statRow(content, "Penguasaan bola", st.possessionPct(home), st.possessionPct(away), "%");
            else statUnavailableRow(content, "Penguasaan bola");
            statRow(content, "Tembakan", st.shots[home], st.shots[away], "");
            statRow(content, "Tepat sasaran", st.onTarget[home], st.onTarget[away], "");
            int motm = st.manOfTheMatch();
            if (motm >= 0) content.addView(ui.text("★ " + Lang.t("Pemain terbaik") + ": "
                    + nm.name(motm) + "  (" + st.rating(motm) + ")", 13, KxUi.GOLD, true),
                    ui.margins(0, 16, 0, 4));
        } else if ("Attack".equals(tab)) {
            statRow(content, "Tembakan", st.shots[home], st.shots[away], "");
            statRow(content, "Tepat sasaran", st.onTarget[home], st.onTarget[away], "");
            statRow(content, "Sepak pojok", st.corners[home], st.corners[away], "");
            statRow(content, "Gol", st.goals[home], st.goals[away], "");
        } else if ("Passing".equals(tab)) {
            statRow(content, "Operan", st.passes[home], st.passes[away], "");
            if (st.passes[0] + st.passes[1] > 0)
                statRow(content, "Akurasi operan", st.passPct(home), st.passPct(away), "%");
            else statUnavailableRow(content, "Akurasi operan");
        } else if ("Defense".equals(tab)) {
            statRow(content, "Rebut bola", st.tackles[home], st.tackles[away], "");
            statRow(content, "Penyelamatan", st.saves[home], st.saves[away], "");
        } else if ("Players".equals(tab)) {
            int ownOffset = myTeam == 0 ? 0 : 11;
            addMatchRatingList(content, st, nm, ownOffset, "RATING TIM KAMU");
            addMatchRatingList(content, st, nm, 11 - ownOffset, "RATING LAWAN");
        }
    }

    private void addMatchRatingList(LinearLayout col, MatchStats st, NameFn nm, int offset, String heading) {
        col.addView(ui.text(Lang.t(heading), 11, ui.MUTED, true), ui.margins(0, 8, 0, 4));
        java.util.List<Integer> order = new java.util.ArrayList<>();
        for (int i = offset; i < offset + 11; i++)
            if (st.hasPlayerEvidence(i)) order.add(i);
        if (order.isEmpty()) {
            col.addView(ui.text("Belum ada kontribusi pemain yang dapat dinilai.", 11, ui.MUTED, false),
                    ui.margins(0, 2, 0, 6));
            return;
        }
        java.util.Collections.sort(order, (x, y) -> Float.compare(st.rating(y), st.rating(x)));
        for (int i : order) {
            LinearLayout row = ui.hbox();
            String extra = (st.pGoals[i] > 0 ? "  ⚽" + (st.pGoals[i] > 1 ? "×" + st.pGoals[i] : "") : "")
                    + (st.pAssists[i] > 0 ? "  🅰" + (st.pAssists[i] > 1 ? "×" + st.pAssists[i] : "") : "");
            row.addView(ui.text(nm.name(i) + extra, 13, ui.TEXT, false), ui.weight(1, 0));
            float rating = st.rating(i);
            int pillColor = rating >= 8f ? 0xFF2ECC71 : rating >= 7f ? 0xFF9BE15D
                    : rating >= 6f ? 0xFFFFD54F : 0xFFFF7043;
            android.widget.TextView pill = ui.text(String.format(java.util.Locale.ROOT, "%.1f", rating),
                    13, 0xFF0B1220, true);
            pill.setPadding(ui.dp(8), ui.dp(2), ui.dp(8), ui.dp(2));
            android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
            bg.setCornerRadius(ui.dp(4));
            bg.setColor(pillColor);
            pill.setBackground(bg);
            row.addView(pill);
            col.addView(row, ui.margins(0, 3, 0, 3));
        }
    }

    private void statUnavailableRow(LinearLayout col, String label) {
        LinearLayout row = ui.hbox();
        row.addView(ui.text("—", 13, ui.MUTED, true), ui.weight(1, 0));
        TextView title = ui.text(Lang.t(label), 12, ui.MUTED, false);
        title.setGravity(Gravity.CENTER);
        row.addView(title, ui.weight(2, 0));
        TextView unavailable = ui.text("—", 13, ui.MUTED, true);
        unavailable.setGravity(Gravity.END);
        row.addView(unavailable, ui.weight(1, 0));
        col.addView(row, ui.margins(0, 8, 0, 6));
    }

    private void statRow(LinearLayout col, String label, int hv, int av, String unit) {
        LinearLayout row = ui.hbox();
        row.addView(ui.text(hv + unit, 13, ui.TEXT, true), ui.weight(1, 0));
        android.widget.TextView l = ui.text(Lang.t(label), 12, ui.MUTED, false);
        l.setGravity(android.view.Gravity.CENTER);
        row.addView(l, ui.weight(2, 0));
        android.widget.TextView r = ui.text(av + unit, 13, ui.TEXT, true);
        r.setGravity(android.view.Gravity.END);
        row.addView(r, ui.weight(1, 0));
        col.addView(row, ui.margins(0, 6, 0, 2));
        LinearLayout bar = ui.hbox();
        int total = Math.max(1, hv + av);
        View hb = new View(a), ab = new View(a);
        hb.setBackgroundColor(LiveMatchView.HOME);
        ab.setBackgroundColor(LiveMatchView.AWAY);
        bar.addView(hb, new LinearLayout.LayoutParams(0, ui.dp(4), Math.max(0.02f, hv / (float) total)));
        View gap = new View(a);
        bar.addView(gap, new LinearLayout.LayoutParams(ui.dp(3), ui.dp(4)));
        bar.addView(ab, new LinearLayout.LayoutParams(0, ui.dp(4), Math.max(0.02f, av / (float) total)));
        col.addView(bar);
    }

    // ------------------------------------------------------------------ pemasang mod PES 2018
    private View modPes() {
        LinearLayout p = newPage();
        final int tgt = PesModInstaller.target(a);
        int installedCount = PesModInstaller.installed(a).size();
        android.content.SharedPreferences assetPrefs = a.getSharedPreferences(PesModInstaller.PREFS, Context.MODE_PRIVATE);
        final String[] assetCategories = {"Semua", "Wajah", "Kit", "Stadion", "Bola", "Scoreboard", "Tema UI", "Lainnya"};
        String selectedCategory = assetPrefs.getString("asset_category_filter", "Semua");
        if (!Arrays.asList(assetCategories).contains(selectedCategory)) selectedCategory = "Semua";
        final String activeCategory = selectedCategory;
        addPageIntro(p, "MOD & ASET / PES 2018", "Workshop Mod & Aset",
                "Pilih kategori untuk mengelompokkan paket yang kamu impor. Arsip CPK dipasang sebagai patch ke folder game.",
                installedCount + " mod terpasang");
        p.addView(chipRow(assetCategories, activeCategory, category -> {
            assetPrefs.edit().putString("asset_category_filter", category).apply();
            shell.refresh();
        }), ui.margins(0, 0, 0, 10));
        p.addView(ui.text("Kategori dipilih pengguna saat impor; KeeyX tidak menebak isi CPK dari nama arsip.", 11, ui.MUTED, false),
                ui.margins(0, 0, 0, 10));
        LinearLayout box = ui.section("MOD PES 2018", PesModInstaller.TARGETS[tgt][1]);
        String[] tnames = new String[PesModInstaller.TARGETS.length];
        for (int i = 0; i < tnames.length; i++) tnames[i] = PesModInstaller.TARGETS[i][0];
        box.addView(chipRow(tnames, tnames[tgt], it -> {
            for (int i = 0; i < tnames.length; i++) if (tnames[i].equals(it) && i != tgt) { PesModInstaller.setTarget(a, i); shell.refresh(); }
        }), ui.margins(0, 0, 0, 10));
        final String patchPath = PesModInstaller.patchPath(a);
        android.net.Uri tree = PesModInstaller.tree(a);
        String where = PesModInstaller.describeTree(tree);
        box.addView(kv("Folder tujuan", where == null ? "Belum dipilih" : where));
        if (tree != null && !PesModInstaller.isPortFolder(tree)) {
            box.addView(ui.text("Pindahkan isinya ke " + patchPath + "/", 12, KxUi.GOLD, false), ui.margins(0, 6, 0, 0));
        }
        android.widget.Button pick = ui.button(tree == null ? "Pilih folder tujuan" : "Ganti folder tujuan", false);
        pick.setOnClickListener(v -> new KxDialog(a)
                .setTitle("Folder tujuan")
                .setMessage(Lang.t("Pilih " + patchPath + ". Bila ditolak, pilih folder di Download lalu pindahkan isinya."))
                .setPositiveButton("Pilih", (d, w) -> host.pickModTree())
                .setNegativeButton("Batal", null).show());
        box.addView(pick, ui.margins(0, 10, 0, 0));
        String importCategory = "Semua".equals(activeCategory) ? "Lainnya" : activeCategory;
        box.addView(kv("Kategori impor berikutnya", importCategory));
        android.widget.Button add = ui.accentButton("Pasang " + importCategory + " dari ZIP");
        add.setOnClickListener(v -> {
            if (PesModInstaller.tree(a) == null) { toast("Pilih folder tujuan dulu"); return; }
            host.pickModZip();
        });
        box.addView(add, ui.margins(0, 8, 0, 0));
        LinearLayout list = ui.section("TERPASANG", "Subfolder di patch/");
        java.util.Map<String, String> inst = PesModInstaller.installed(a);
        int visibleCount = 0;
        for (java.util.Map.Entry<String, String> e : inst.entrySet()) {
            final String folder = e.getKey();
            String category = assetPrefs.getString("asset_category:" + folder, "Lainnya");
            if (!"Semua".equals(activeCategory) && !activeCategory.equals(category)) continue;
            visibleCount++;
            LinearLayout row = ui.hbox();
            LinearLayout col = ui.vbox();
            col.addView(ui.text(e.getValue(), 13, ui.TEXT, true));
            col.addView(ui.text(category + "  ·  patch/" + folder, 11, ui.MUTED, false));
            row.addView(col, ui.weight(1, 0));
            android.widget.Button del = ui.button("Hapus", false);
            del.setOnClickListener(v -> new KxDialog(a).setTitle("Hapus mod?").setMessage("patch/" + folder)
                    .setPositiveButton("Hapus", (d, w) -> runBusy("Menghapus…", () -> {
                        PesModInstaller.remove(a, folder);
                        assetPrefs.edit().remove("asset_category:" + folder).apply();
                    }, () -> { toast("Mod dihapus"); shell.refresh(); }))
                    .setNegativeButton("Batal", null).show());
            row.addView(del);
            list.addView(row, ui.margins(0, 6, 0, 6));
        }
        if (visibleCount == 0) {
            list.addView(ui.text(installedCount == 0 ? "Belum ada mod terpasang." :
                    "Belum ada paket pada kategori " + activeCategory + ".", 12, ui.MUTED, false));
        }
        p.addView(ui.columns(land, new float[]{1f, 1f}, box, list));
        return p;
    }

    public void onModTree(android.net.Uri uri) {
        PesModInstaller.setTree(a, uri);
        toast(PesModInstaller.isPortFolder(uri) ? "Folder patch port dipilih" : "Folder tujuan disimpan");
        shell.refresh();
    }

    public void onModZip(android.net.Uri uri) { openModZip(uri, null); }

    private void openModZip(final android.net.Uri uri, final String password) {
        final AlertDialog wait = new KxDialog(a).setTitle("Membaca zip…").setCancelable(false).show();
        new Thread(() -> {
            try {
                final PesModInstaller.Opened z = PesModInstaller.open(a, uri, password);
                a.runOnUiThread(() -> { KxDialog.close(wait); choosePlans(z, 0); });
            } catch (PesModInstaller.WrongPassword e) {
                a.runOnUiThread(() -> { KxDialog.close(wait); askModPassword(uri, password != null); });
            } catch (Exception e) {
                a.runOnUiThread(() -> { KxDialog.close(wait); toast("Gagal: " + GameLabels.msg(e)); });
            }
        }, "keeyx-mod-open").start();
    }

    private void askModPassword(final android.net.Uri uri, boolean wasWrong) {
        final android.widget.EditText pw = new android.widget.EditText(a);
        pw.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        new KxDialog(a)
                .setTitle(wasWrong ? "Password salah" : "Zip terkunci")
                .setMessage("Masukkan password zip mod ini.")
                .setView(pw)
                .setPositiveButton("Buka", (d, w) -> openModZip(uri, pw.getText().toString()))
                .setNegativeButton("Batal", null).show();
    }

    /** Tampilkan rencana satu per satu (patch lengkap → konfirmasi; pilihan → pilih 1). */
    private void choosePlans(final PesModInstaller.Opened z, final int idx) {
        if (idx >= z.plans.size()) {
            z.close();
            if (z.plans.isEmpty()) toast("Tidak ada file CPK di zip ini");
            shell.refresh();
            return;
        }
        final PesMods.Plan plan = z.plans.get(idx);
        if (plan.complete) {
            PesMods.Option o = plan.options.get(0);
            new KxDialog(a)
                    .setTitle(plan.title)
                    .setMessage("Patch lengkap: " + o.files.size() + " file, " + PesMods.human(o.bytes) + ".\nDipasang ke patch/" + plan.folder + "/")
                    .setPositiveButton("Pasang", (d, w) -> installOption(z, plan, o, idx))
                    .setNegativeButton("Lewati", (d, w) -> choosePlans(z, idx + 1))
                    .setCancelable(false).show();
        } else {
            String[] items = new String[plan.options.size()];
            for (int i = 0; i < items.length; i++) items[i] = plan.options.get(i).label + "  ·  " + PesMods.human(plan.options.get(i).bytes);
            new KxDialog(a)
                    .setTitle(plan.title + " — pilih 1")
                    .setItems(items, (d, w) -> installOption(z, plan, plan.options.get(w), idx))
                    .setNegativeButton("Lewati", (d, w) -> choosePlans(z, idx + 1))
                    .setCancelable(false).show();
        }
    }

    private void installOption(final PesModInstaller.Opened z, final PesMods.Plan plan, final PesMods.Option opt, final int idx) {
        final android.widget.ProgressBar bar = new android.widget.ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        final android.widget.TextView label = new android.widget.TextView(a);
        LinearLayout col = ui.vbox();
        col.setPadding(ui.dp(20), ui.dp(8), ui.dp(20), ui.dp(8));
        col.addView(label);
        col.addView(bar);
        final AlertDialog d = new KxDialog(a).setTitle("Memasang " + opt.label).setView(col).setCancelable(false).show();
        new Thread(() -> {
            try {
                PesModInstaller.install(a, z, plan, opt, (done, total, file) -> a.runOnUiThread(() -> {
                    bar.setProgress(total <= 0 ? 0 : (int) (done * 1000 / total));
                    label.setText(file + "  ·  " + PesMods.human(done) + " / " + PesMods.human(total));
                }));
                android.content.SharedPreferences categoryPrefs =
                        a.getSharedPreferences(PesModInstaller.PREFS, Context.MODE_PRIVATE);
                String pickedCategory = categoryPrefs.getString("asset_category_filter", "Semua");
                final String installedCategory = "Semua".equals(pickedCategory) ? "Lainnya" : pickedCategory;
                categoryPrefs.edit().putString("asset_category:" + plan.folder, installedCategory).apply();
                a.runOnUiThread(() -> { d.dismiss(); toast("Terpasang: " + opt.label + " · " + installedCategory); choosePlans(z, idx + 1); });
            } catch (Exception e) {
                a.runOnUiThread(() -> { d.dismiss(); toast("Gagal: " + GameLabels.msg(e)); z.close(); shell.refresh(); });
            }
        }, "keeyx-mod-install").start();
    }

    interface Work { void run() throws Exception; }

    private void runBusy(String title, Work w, Runnable after) {
        final AlertDialog d = new KxDialog(a).setTitle(title).setCancelable(false).show();
        new Thread(() -> {
            try {
                w.run();
                a.runOnUiThread(() -> { d.dismiss(); after.run(); });
            } catch (Exception e) {
                a.runOnUiThread(() -> { d.dismiss(); toast("Gagal: " + GameLabels.msg(e)); });
            }
        }).start();
    }

    // ------------------------------------------------------------------ tema warna bebas
    /** Aksen dari warna klub di save (dulu layar tema lama). Memilih di sini melepas aksen bebas. */
    private View clubColors() {
        long team = sd == null ? -1 : sd.myTeam();
        if (team < 0) return null;
        final String picked = host.clubColor();
        boolean free = KxTheme.get(a, "ac") != 0;
        LinearLayout box = ui.vbox();
        box.addView(subHead("Warna klub", free ? "Aksen bebas aktif" : picked.isEmpty() ? "Otomatis" : picked.toUpperCase(java.util.Locale.ROOT)),
                ui.margins(0, 0, 0, 8));
        LinearLayout row = ui.hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView auto = ui.text("Otomatis", 12, !free && picked.isEmpty() ? ui.ON_ACCENT : ui.TEXT, true);
        auto.setGravity(Gravity.CENTER);
        auto.setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(10));
        auto.setBackground(ui.rect(!free && picked.isEmpty() ? ui.ACCENT : ui.PANEL2, 18, !free && picked.isEmpty() ? 0 : ui.LINE));
        auto.setOnClickListener(v -> useClubColor(""));
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-2, -2);
        al.rightMargin = ui.dp(10);
        row.addView(auto, al);
        java.util.List<String> sw = VipStatus.active(a) ? ThemeManager.clubSwatches(team) : java.util.Collections.emptyList();
        for (String c : sw) {
            View dot = new View(a);
            boolean on = !free && c.equalsIgnoreCase(picked);
            android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
            d.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            d.setColor(ThemeManager.hex(c));
            d.setStroke(ui.dp(on ? 3 : 1), on ? ui.TEXT : ui.LINE);
            dot.setBackground(d);
            dot.setContentDescription(c);
            dot.setOnClickListener(v -> useClubColor(c));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ui.dp(40), ui.dp(40));
            lp.rightMargin = ui.dp(10);
            row.addView(dot, lp);
        }
        box.addView(ui.hscroll(row));
        if (!VipStatus.active(a)) {
            box.addView(ui.text("Tema standar gratis · satu warna otomatis mengikuti klub.", 12, ui.MUTED, false),
                    ui.margins(0, 8, 0, 0));
        } else if (sw.isEmpty()) {
            box.addView(ui.text("Klub ini belum punya tabel warna.", 12, ui.MUTED, false), ui.margins(0, 8, 0, 0));
        }
        return box;
    }

    private void useClubColor(String hex) {
        // Otomatis mengikuti warna klub aktif tersedia untuk semua pemain.
        // Memilih swatch warna alternatif tetap mengikuti batasan kustomisasi VIP.
        if (hex != null && !hex.isEmpty()
                && !VipStatus.require(a, NativeVipAccessPolicy.Feature.THEME_CUSTOMIZATION)) return;
        KxTheme.reset(a);
        host.setClubColor(hex == null ? "" : hex);
        shell.refresh();
    }

    /** Judul kecil di dalam kartu (label kiri + keterangan kanan). */
    private View subHead(String title, String hint) {
        LinearLayout h = ui.hbox();
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.addView(ui.text(Lang.t(title), 13, ui.TEXT, true), ui.weight(1, 0));
        if (hint != null && !hint.isEmpty()) h.addView(ui.text(Lang.t(hint), 11.5f, ui.MUTED, false));
        return h;
    }

    /** Satu kartu TEMA: warna klub, warna bebas, preset. */
    private View themeCard() {
        boolean vip = VipStatus.active(a);
        LinearLayout box = ui.section("TEMA", vip ? null : "Satu tema standar · kustomisasi khusus VIP");
        View clubBox = clubColors();
        if (clubBox != null) box.addView(clubBox);
        if (!vip) return box;

        if (clubBox != null) box.addView(ui.divider(), ui.margins(0, 14, 0, 10));
        box.addView(subHead("Warna bebas", "Ketuk Ubah"), ui.margins(0, 0, 0, 4));
        for (int i = 0; i < KxTheme.KEYS.length; i++) {
            final String key = KxTheme.KEYS[i], label = KxTheme.LABELS[i];
            int cur = KxTheme.get(a, key);
            int shown = cur != 0 ? cur : key.equals("ac") ? ui.ACCENT : key.equals("bg") ? ui.BG : key.equals("panel") ? ui.PANEL : ui.TEXT;
            LinearLayout row = ui.hbox();
            View sw = new View(a);
            android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
            d.setColor(shown);
            d.setCornerRadius(ui.dp(4));
            d.setStroke(ui.dp(1), 0x55FFFFFF);
            sw.setBackground(d);
            row.addView(sw, new LinearLayout.LayoutParams(ui.dp(36), ui.dp(36)));
            LinearLayout col = ui.vbox();
            col.setPadding(ui.dp(12), 0, 0, 0);
            col.addView(ui.text(label, 14, ui.TEXT, true));
            col.addView(ui.text(cur == 0 ? Lang.t("Bawaan") + " · " + KxTheme.hex(shown) : KxTheme.hex(cur), 12, ui.MUTED, false));
            row.addView(col, ui.weight(1, 0));
            android.widget.Button edit = ui.button("Ubah", false);
            edit.setOnClickListener(v -> pickColor(label, key, shown));
            row.addView(edit);
            box.addView(row, ui.margins(0, 6, 0, 6));
        }
        double cr = KxTheme.contrast(ui.TEXT, ui.BG);
        if (cr < 4.5) {
            box.addView(ui.text(Lang.t("Teks sulit dibaca di latar ini") + String.format(java.util.Locale.ROOT, " (%.1f:1)", cr), 12, KxUi.RED, true), ui.margins(0, 8, 0, 0));
            android.widget.Button fix = ui.button("Perbaiki warna teks", false);
            fix.setOnClickListener(v -> {
                if (!VipStatus.require(a, NativeVipAccessPolicy.Feature.THEME_CUSTOMIZATION)) return;
                KxTheme.set(a, "text", KxUi.luminance(ui.BG) > 0.4 ? 0xFF0B1220 : 0xFFEFF3F9);
                shell.refresh();
            });
            box.addView(fix, ui.margins(0, 6, 0, 0));
        }
        LinearLayout btns = ui.hbox();
        android.widget.Button save = ui.button("Simpan preset", true);
        save.setOnClickListener(v -> {
            if (!VipStatus.require(a, NativeVipAccessPolicy.Feature.THEME_CUSTOMIZATION)) return;
            final android.widget.EditText name = new android.widget.EditText(a);
            name.setHint("mis. Barca, Malam, Emas");
            new KxDialog(a).setTitle("Nama preset").setView(name)
                    .setPositiveButton("Simpan", (dd, w) -> {
                        String n = name.getText().toString().trim();
                        if (n.isEmpty()) return;
                        KxTheme.savePreset(a, n);
                        toast("Preset disimpan");
                        shell.refresh();
                    }).setNegativeButton("Batal", null).show();
        });
        btns.addView(save, ui.weight(1, 0));
        android.widget.Button reset = ui.button("Reset", false);
        reset.setOnClickListener(v -> {
            if (!VipStatus.require(a, NativeVipAccessPolicy.Feature.THEME_CUSTOMIZATION)) return;
            KxTheme.reset(a); shell.refresh();
        });
        btns.addView(reset, ui.weight(1, 8));
        box.addView(btns, ui.margins(0, 12, 0, 0));

        org.json.JSONArray pre = KxTheme.presets(a);
        if (pre.length() > 0) {
            box.addView(ui.divider(), ui.margins(0, 14, 0, 10));
            box.addView(subHead("Preset", "Ketuk Pakai"), ui.margins(0, 0, 0, 4));
        }
        for (int i = 0; i < pre.length(); i++) {
            final org.json.JSONObject o = pre.optJSONObject(i);
            if (o == null) continue;
            LinearLayout row = ui.hbox();
            for (String k : KxTheme.KEYS) {
                int color = o.optInt(k, 0);
                if (color == 0) continue;
                View dot = new View(a);
                android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
                g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                g.setColor(color);
                g.setStroke(ui.dp(1), 0x55FFFFFF);
                dot.setBackground(g);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ui.dp(18), ui.dp(18));
                lp.setMargins(0, 0, ui.dp(4), 0);
                row.addView(dot, lp);
            }
            android.widget.TextView nm = ui.text(o.optString("name"), 14, ui.TEXT, true);
            nm.setPadding(ui.dp(8), 0, 0, 0);
            row.addView(nm, ui.weight(1, 0));
            android.widget.Button use = ui.button("Pakai", false);
            use.setOnClickListener(v -> {
                if (!VipStatus.require(a, NativeVipAccessPolicy.Feature.THEME_CUSTOMIZATION)) return;
                KxTheme.applyPreset(a, o); shell.refresh();
            });
            row.addView(use);
            android.widget.Button del = ui.button("Hapus", false);
            del.setOnClickListener(v -> { if (VipStatus.require(a, NativeVipAccessPolicy.Feature.THEME_CUSTOMIZATION)) { KxTheme.deletePreset(a, o.optString("name")); shell.refresh(); } });
            row.addView(del);
            box.addView(row, ui.margins(0, 6, 0, 6));
        }
        return box;
    }

    private void pickColor(String label, final String key, int start) {
        if (!VipStatus.require(a, NativeVipAccessPolicy.Feature.THEME_CUSTOMIZATION)) return;
        LinearLayout col = ui.vbox();
        col.setPadding(ui.dp(18), ui.dp(8), ui.dp(18), ui.dp(8));
        final ColorWheelView wheel = new ColorWheelView(a);
        wheel.setColor(start);
        col.addView(wheel);
        final android.widget.SeekBar bright = new android.widget.SeekBar(a);
        bright.setMax(100);
        bright.setProgress(Math.round(wheel.brightness() * 100));
        col.addView(ui.text("Kecerahan", 12, ui.MUTED, false), ui.margins(0, 8, 0, 0));
        col.addView(bright);
        final View preview = new View(a);
        final android.widget.EditText hex = new android.widget.EditText(a);
        hex.setSingleLine(true);
        hex.setText(KxTheme.hex(start));
        LinearLayout pr = ui.hbox();
        pr.addView(preview, new LinearLayout.LayoutParams(ui.dp(44), ui.dp(32)));
        pr.addView(hex, ui.weight(1, 10));
        col.addView(pr, ui.margins(0, 8, 0, 8));
        final int[] cur = {start};
        final boolean[] typing = {false};
        final Runnable show = () -> {
            preview.setBackgroundColor(cur[0]);
            if (!typing[0]) hex.setText(KxTheme.hex(cur[0]));
        };
        show.run();
        wheel.setListener(c -> { cur[0] = c; show.run(); });
        bright.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar s, int v, boolean user) { if (user) wheel.setBrightness(v / 100f); }
            @Override public void onStartTrackingTouch(android.widget.SeekBar s) { }
            @Override public void onStopTrackingTouch(android.widget.SeekBar s) { }
        });
        hex.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a1, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a1, int b, int c) { }
            @Override public void afterTextChanged(android.text.Editable s) {
                if (!hex.hasFocus()) return;
                try {
                    int c = KxTheme.parse(s.toString());
                    cur[0] = c;
                    typing[0] = true;
                    wheel.setColor(c);
                    bright.setProgress(Math.round(wheel.brightness() * 100));
                    show.run();
                    typing[0] = false;
                } catch (RuntimeException ignored) { }
            }
        });
        // 12 warna cepat
        LinearLayout quick = ui.hbox(), quick2 = ui.hbox();
        for (int i = 0; i < KxTheme.QUICK.length; i++) {
            final int c = KxTheme.QUICK[i];
            View dot = new View(a);
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            g.setColor(c);
            g.setStroke(ui.dp(1), 0x66FFFFFF);
            dot.setBackground(g);
            dot.setOnClickListener(v -> { cur[0] = c; wheel.setColor(c); bright.setProgress(Math.round(wheel.brightness() * 100)); show.run(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ui.dp(30), 1f);
            lp.setMargins(ui.dp(3), ui.dp(3), ui.dp(3), ui.dp(3));
            (i < 6 ? quick : quick2).addView(dot, lp);
        }
        col.addView(quick);
        col.addView(quick2);
        android.widget.ScrollView sv = new android.widget.ScrollView(a);
        sv.addView(col);
        new KxDialog(a).setTitle(Lang.t("Warna") + " · " + Lang.t(label)).setView(sv)
                .setPositiveButton("Pakai", (d, w) -> { KxTheme.set(a, key, cur[0]); shell.refresh(); })
                .setNeutralButton("Bawaan", (d, w) -> { KxTheme.set(a, key, 0); shell.refresh(); })
                .setNegativeButton("Batal", null).show();
    }
}
