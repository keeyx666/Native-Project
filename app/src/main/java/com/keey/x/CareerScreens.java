package com.keey.x;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Layar karier native penuh: Beranda (dashboard + aksi cepat), Pemain (cari/urut),
 * Editor pemain penuh, Lapangan XI, Dana, Pelatih, Sejarah & Trofi (+ bersihkan riwayat).
 * Menggantikan tab home/players/game/money/coach/hist dari KeeyX lama tanpa kontainer web.
 */
public final class CareerScreens {
    /** Jembatan ke MainActivity. */
    public interface Host {
        Activity activity();
        SaveFileCodec.SaveDocument save();
        /** {BG, PANEL, TEXT, MUTED, ACCENT, ACCENT2, LINE} */
        int[] colors();
        void goHome();
        void openModule(String module);
        void loadDocument(SaveFileCodec.SaveDocument document);
        /** Gambar ulang layar aktif setelah data berubah (default: kembali ke Beranda). */
        default void refreshCurrent() { goHome(); }
        /** true bila layar ini tampil di dalam kerangka tab (tombol kembali tidak perlu). */
        default boolean embedded() { return false; }
        /** False while the shell is displaying an Online League / Global Rank surface. */
        default boolean offlineCareerActive() { return save() != null; }
    }

    public static final String TAG = "kx-career";
    private static final String[] SORT_KEYS = {"squad", "name", "pos", "age", "ca", "pa", "goal", "assist", "games", "contract", "wage", "num"};
    private static final String[] SORT_LABELS = {"Urutan skuad", "Nama", "Posisi", "Umur", "CA", "PA", "Gol", "Assist", "Main", "Kontrak", "Gaji", "Nomor"};

    private final Host host;
    private final Activity a;
    private int BG, PANEL, TEXT, MUTED, ACCENT, ACCENT2, LINE;
    private Runnable back;
    private String query = "";
    private int sortIndex = 0;
    private String pitchSelected;
    /** Ukuran foto pemain cadangan pada layar formasi (dp), dapat diatur lewat slider. */
    private int benchPhotoWidthDp = 44;
    /** 0 = ganti pemain (pilih cadangan lalu slot), 1 = atur posisi (drag di lapangan). */
    private int pitchEditMode = 0;

    public CareerScreens(Host host) {
        this.host = host;
        this.a = host.activity();
    }

    /** Dipanggil MainActivity saat tombol kembali Android ditekan. */
    public boolean handleBack() {
        if (back == null) return false;
        Runnable r = back;
        back = null;
        r.run();
        return true;
    }

    public void clearBack() { back = null; editorOrientationRefresh = null; }

    private KxUi kx;

    /** Warna sama dengan layar utama: token index.html, aksen klub, dan tema bebas pilihan pemain. */
    private void palette() {
        kx = new KxUi(a, host.colors());
        BG = kx.BG; PANEL = kx.PANEL; TEXT = kx.TEXT; MUTED = kx.MUTED; ACCENT = kx.ACCENT; ACCENT2 = kx.ACCENT2; LINE = kx.LINE;
    }

    private NativeCareerRepository repo() throws JSONException {
        SaveFileCodec.SaveDocument d = host.save();
        if (d == null) throw new IllegalStateException("Impor save terlebih dahulu.");
        return NativeCareerRepository.of(d);
    }

    private boolean requireSave() {
        if (host.save() != null) return true;
        toast("Impor save terlebih dahulu.");
        return false;
    }

    /** Mutating career editors must never attach to an Online League surface. */
    private boolean requireOfflineCareer() {
        if (!requireSave()) return false;
        if (!host.offlineCareerActive()) {
            toast("Editor hanya tersedia pada karier Offline.");
            return false;
        }
        return true;
    }

    private boolean requireVipOffline(NativeVipAccessPolicy.Feature feature) {
        return requireOfflineCareer() && VipStatus.require(a, feature);
    }

    // =================================================================== BERANDA

    /** Bagian dashboard yang ditempel di beranda MainActivity (dipanggil saat save aktif). */
    public void addDashboard(LinearLayout page) {
        palette();
        try {
            NativeCareerRepository r = repo();
            JSONObject s = r.summary();
            LinearLayout hero = card();
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{mix(ACCENT, PANEL, 0.28f), PANEL});
            g.setCornerRadius(dp(6));
            g.setStroke(dp(1), LINE);
            hero.setBackground(g);
            TextView league = text(s.optString("league_name", "Liga").toUpperCase(Locale.ROOT), 11, ACCENT, true);
            league.setLetterSpacing(0.18f);
            hero.addView(league);
            hero.addView(text(s.optString("team_name", "Klub saya"), 22, TEXT, true), lp(0, 6, 0, 10));
            LinearLayout grid = new LinearLayout(a);
            grid.setOrientation(LinearLayout.VERTICAL);
            List<Map.Entry<String, String>> items = new ArrayList<>(r.dashboard().entrySet());
            for (int i = 0; i < items.size(); i += 2) {
                LinearLayout row = new LinearLayout(a);
                for (int j = i; j < Math.min(i + 2, items.size()); j++)
                    row.addView(stat(items.get(j).getKey(), items.get(j).getValue()), weight(j > i ? 8 : 0));
                if (i + 1 >= items.size()) row.addView(new View(a), weight(8));
                grid.addView(row, lp(0, 0, 0, 8));
            }
            hero.addView(grid);
            page.addView(hero, lp(0, 0, 0, 14));

            LinearLayout quick = card();
            quick.addView(header("TINDAKAN CEPAT"));
            int viewportWidth = a.getResources().getDisplayMetrics().widthPixels;
            float viewportDensity = a.getResources().getDisplayMetrics().density;
            boolean moneyColumns = UiLayoutPolicy.useColumns(viewportWidth, viewportDensity, 2);
            LinearLayout moneyRow = new LinearLayout(a);
            moneyRow.setOrientation(moneyColumns ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
            View budgetStat = moneyStat("Dana klub", "€" + nf(r.budget()), new String[]{"+€1 M", "+€10 M"},
                    new Runnable[]{() -> addBudget(1e9), () -> addBudget(1e10)});
            View walletStat = moneyStat("Saldo pelatih", "€" + nf(r.walletBalance()), new String[]{"+€1 M"},
                    new Runnable[]{() -> addWallet(1e9)});
            if (moneyColumns) {
                moneyRow.addView(budgetStat, weight(0));
                moneyRow.addView(walletStat, weight(8));
            } else {
                moneyRow.addView(budgetStat, new LinearLayout.LayoutParams(-1, -2));
                LinearLayout.LayoutParams walletLp = new LinearLayout.LayoutParams(-1, -2);
                walletLp.topMargin = dp(8);
                moneyRow.addView(walletStat, walletLp);
            }
            quick.addView(moneyRow, lp(0, 8, 0, 10));
            quick.addView(wideButton("Pulihkan semua pemain", false, this::healAll));
            quick.addView(wideButton("Naikkan kemampuan semua…", false, this::boostAll), lp(0, 8, 0, 0));
            quick.addView(wideButton("Set CA/PA semua pemain…", false, this::caPaAll), lp(0, 8, 0, 0));
            quick.addView(wideButton("Perpanjang semua kontrak…", false, this::contractAll), lp(0, 8, 0, 0));
            quick.addView(wideButton("Ubah umur semua pemain…", false, this::ageAll), lp(0, 8, 0, 0));
            quick.addView(text("Perubahan masuk ke file saat Anda menekan Ekspor Save. File asli tidak diubah.", 11, MUTED, false), lp(0, 10, 0, 0));
            quick.addView(wideButton("Ganti klub", false, this::showClubSwitch), lp(0, 8, 0, 0));
            page.addView(quick, lp(0, 0, 0, 14));
        } catch (Exception e) {
            page.addView(text("Ringkasan karier tidak bisa dibaca: " + msg(e), 12, MUTED, false), lp(0, 0, 0, 12));
        }
    }

    public void showClubSwitch() {
        if (!requireSave()) return;
        try {
            SaveFileCodec.SaveDocument document = host.save();
            JSONObject summary = document.getData().optJSONObject("summary");
            long current = summary == null ? -1 : summary.optLong("team", -1);
            List<NativeClubSwitchService.ClubOption> options = NativeClubSwitchService.availableClubs(document);
            List<NativeClubSwitchService.ClubOption> choices = new ArrayList<>();
            List<String> labels = new ArrayList<>();
            for (NativeClubSwitchService.ClubOption option : options) {
                if (option.id == current) continue;
                choices.add(option);
                labels.add(option.name + " · " + option.league);
            }
            if (choices.isEmpty()) { toast("Tidak ada klub tujuan yang tersedia di save ini."); return; }
            new KxDialog(a).setTitle("Pilih klub tujuan")
                    .setItems(labels.toArray(new String[0]), (dialog, which) -> {
                        if (which < 0 || which >= choices.size()) return;
                        NativeClubSwitchService.ClubOption selected = choices.get(which);
                        CheckBox useTargetBudget = new CheckBox(a);
                        useTargetBudget.setText("Gunakan anggaran klub tujuan (default: pertahankan anggaran aktif)");
                        useTargetBudget.setTextColor(TEXT);
                        useTargetBudget.setButtonTintList(ColorStateList.valueOf(ACCENT));
                        new KxDialog(a).setTitle("Konfirmasi ganti klub")
                                .setMessage("Pindah ke " + selected.name + " (" + selected.league + ")?\n\nSkuad kedua klub, data pemain, jadwal, klasemen, dan identitas karier akan disinkronkan. Proses ini tidak bisa dibatalkan tanpa memulihkan backup.")
                                .setView(useTargetBudget)
                                .setNegativeButton("Batal", null)
                                .setPositiveButton("Buat backup & pindah", (confirm, button) -> {
                                    try {
                                        backup("sebelum-ganti-klub");
                                        NativeClubSwitchService.Result result =
                                                NativeClubSwitchService.switchClub(host.save(), selected.id, useTargetBudget.isChecked());
                                        toast("Berhasil pindah ke " + result.clubName + " · skuad ditukar "
                                                + result.movedPlayers + "/" + result.receivedPlayers);
                                        host.refreshCurrent();
                                    } catch (Exception e) {
                                        toast("Ganti klub gagal: " + msg(e));
                                    }
                                }).show();
                    }).setNegativeButton("Tutup", null).show();
        } catch (Exception e) {
            toast("Daftar klub tidak bisa dibaca: " + msg(e));
        }
    }

    private void refreshHome() { host.refreshCurrent(); }

    /** Aksi cepat untuk layar lain: heal, boost, capa, contract, age, budget1, budget10, wallet1. */
    public void quickAction(String key) {
        if (!requireOfflineCareer()) return;
        final NativeVipAccessPolicy.Feature required;
        switch (key) {
            case "heal": case "boost": case "capa": case "contract": case "age":
                required = NativeVipAccessPolicy.Feature.ADVANCED_PLAYER_EDITOR;
                break;
            case "budget100": case "budgetMinus100": case "budget1": case "budget10": case "wallet1":
                required = NativeVipAccessPolicy.Feature.ADVANCED_CLUB_EDITOR;
                break;
            default:
                return;
        }
        if (!VipStatus.require(a, required)) return;
        palette();
        switch (key) {
            case "heal": healAll(); break;
            case "boost": boostAll(); break;
            case "capa": caPaAll(); break;
            case "contract": contractAll(); break;
            case "age": ageAll(); break;
            case "budget100": addBudget(1e8); break;
            case "budgetMinus100": addBudget(-1e8); break;
            case "budget1": addBudget(1e9); break;
            case "budget10": addBudget(1e10); break;
            case "wallet1": addWallet(1e9); break;
            default: break;
        }
    }

    private void addBudget(double v) {
        if (!VipStatus.require(host.activity(), NativeVipAccessPolicy.Feature.ADVANCED_CLUB_EDITOR)) return;
        try { repo().addBudget(v); toast("Budget: €" + nf(repo().budget())); refreshHome(); }
        catch (Exception e) { toast("Gagal: " + msg(e)); }
    }

    private void addWallet(double v) {
        if (!VipStatus.require(host.activity(), NativeVipAccessPolicy.Feature.ADVANCED_CLUB_EDITOR)) return;
        try { NativeCareerRepository r = repo(); r.setWalletBalance(r.walletBalance() + v); toast("Saldo pelatih: €" + nf(r.walletBalance())); refreshHome(); }
        catch (Exception e) { toast("Gagal: " + msg(e)); }
    }

    private void healAll() {
        if (!VipStatus.require(host.activity(), NativeVipAccessPolicy.Feature.ADVANCED_PLAYER_EDITOR)) return;
        try { toast(repo().healAll() + " pemain dipulihkan"); host.refreshCurrent(); } catch (Exception e) { toast("Gagal: " + msg(e)); }
    }

    private void boostAll() {
        if (!VipStatus.require(host.activity(), NativeVipAccessPolicy.Feature.ADVANCED_PLAYER_EDITOR)) return;
        askNumber("Naikkan semua atribut kemampuan (#14–40) semua pemain ke minimal:", 99, v -> {
            try { toast(repo().boostAll(v) + " atribut dinaikkan"); host.refreshCurrent(); } catch (Exception e) { toast("Gagal: " + msg(e)); }
        });
    }

    private void caPaAll() {
        if (!VipStatus.require(host.activity(), NativeVipAccessPolicy.Feature.ADVANCED_PLAYER_EDITOR)) return;
        askNumber("Set CA semua pemain (" + NativeCareerRepository.CAPA_MIN + "–" + NativeCareerRepository.CAPA_MAX + "):", 180, ca ->
            askNumber("Set PA semua pemain (" + NativeCareerRepository.CAPA_MIN + "–" + NativeCareerRepository.CAPA_MAX + "):", 300, pa -> {
                try {
                    int[] res = repo().caPaAll(ca, pa);
                    toast(res[0] + " pemain diubah" + (res[1] > 0 ? " (" + res[1] + " tanpa data CA dilewati)" : ""));
                    host.refreshCurrent();
                } catch (Exception e) { toast("Gagal: " + msg(e)); }
            }));
    }

    private void contractAll() {
        if (!VipStatus.require(host.activity(), NativeVipAccessPolicy.Feature.ADVANCED_PLAYER_EDITOR)) return;
        askNumber("Set kontrak semua pemain berakhir pada nilai (mis. 60):", 60, v -> {
            try { toast(repo().contractAll(v) + " kontrak diperpanjang"); host.refreshCurrent(); } catch (Exception e) { toast("Gagal: " + msg(e)); }
        });
    }

    private void ageAll() {
        if (!VipStatus.require(host.activity(), NativeVipAccessPolicy.Feature.ADVANCED_PLAYER_EDITOR)) return;
        askNumber("Set umur semua pemain menjadi (16–40):", 16, v -> {
            try {
                int t = Math.max(16, v);
                repo().ageAll(t);
                toast("Semua pemain diubah ke umur " + t + (t > GameData.AGE_MAX_OK ? " (di luar 16–40)" : ""));
                host.refreshCurrent();
            } catch (Exception e) { toast("Gagal: " + msg(e)); }
        });
    }

    // =================================================================== DAFTAR PEMAIN

    private String posFilter = "Semua";
    private static final String[] POS_FILTERS = {"Semua", "GK", "Bek", "Gelandang", "Penyerang"};

    private int duplicatePlayerCount(NativeCareerRepository r) throws JSONException {
        java.util.Set<String> seen = new java.util.HashSet<>();
        int duplicates = 0;
        for (int i = 0; i < r.playerCount(); i++) {
            String name = java.text.Normalizer.normalize(r.resolvedName(i), java.text.Normalizer.Form.NFD)
                    .replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
            if (!name.isEmpty() && !seen.add(name)) duplicates++;
        }
        return duplicates;
    }

    private void deletePlayerFromList(String card, String name) {
        if (!requireVipOffline(NativeVipAccessPolicy.Feature.ADVANCED_PLAYER_EDITOR)) return;
        new KxDialog(a).setTitle("Hapus pemain")
                .setMessage("Hapus " + name + " dari karier Offline? Semua referensi skuad, World, kontrak, keuangan, dan kesehatan terkait ikut dibersihkan.")
                .setNegativeButton("Batal", null)
                .setPositiveButton("Hapus", (d, w) -> {
                    try {
                        backup("sebelum-hapus-pemain");
                        repo().removePlayersByCard(Collections.singletonList(card));
                        toast(name + " dihapus.");
                        showPlayers();
                    } catch (Exception e) { toast("Gagal menghapus pemain: " + msg(e)); }
                }).show();
    }

    private void deduplicatePlayerList() {
        if (!requireVipOffline(NativeVipAccessPolicy.Feature.ADVANCED_PLAYER_EDITOR)) return;
        new KxDialog(a).setTitle("Bersihkan kartu ganda")
                .setMessage("Kartu dengan nama sama akan disatukan dengan mempertahankan overall tertinggi. Jika overall sama, kartu yang lebih dulu tersimpan dipertahankan. Semua referensi kartu yang dihapus dibersihkan.")
                .setNegativeButton("Batal", null)
                .setPositiveButton("Bersihkan", (d, w) -> {
                    try {
                        backup("sebelum-deduplikasi-pemain");
                        int removed = repo().deduplicatePlayersByName();
                        toast(removed == 0 ? "Tidak ada kartu ganda." : removed + " kartu ganda dibersihkan.");
                        showPlayers();
                    } catch (Exception e) { toast("Gagal membersihkan kartu: " + msg(e)); }
                }).show();
    }

    public void showPlayers() {
        if (!requireSave()) return;
        editorClose = null;
        editorOrientationRefresh = null;
        palette();
        try {
            NativeCareerRepository r = repo();
            LinearLayout page = page("PEMAIN", r.playerCount() + " pemain di save");
            back = null;
            if (requireOfflineCareer() && VipStatus.active(a)) {
                int duplicates = duplicatePlayerCount(r);
                if (duplicates > 0)
                    page.addView(wideButton("Bersihkan " + duplicates + " kartu ganda", false,
                            this::deduplicatePlayerList), lp(0, 0, 0, 10));
            }

            EditText search = new EditText(a);
            search.setSingleLine(true);
            search.setHint(Lang.t("Cari nama, posisi, negara, skill, ID…"));
            search.setText(query);
            styleInput(search);
            page.addView(search, lp(0, 0, 0, 10));
            if (r.freshCareer()) {
                Button sync = wideButton("Sinkron pemain asli dari pesdb", false, this::pesdbSyncDialog);
                page.addView(sync, lp(0, 0, 0, 10));
            }

            LinearLayout filters = new LinearLayout(a);
            LinearLayout sorts = new LinearLayout(a);
            page.addView(kx.hscroll(filters), lp(0, 0, 0, 8));
            page.addView(kx.hscroll(sorts), lp(0, 0, 0, 12));
            LinearLayout list = card();
            list.setPadding(dp(10), dp(4), dp(10), dp(4));
            page.addView(list, lp(0, 0, 0, 0));
            final Runnable[] paint = new Runnable[1];
            paint[0] = () -> {
                filters.removeAllViews();
                for (String f : POS_FILTERS) filters.addView(pill(f, f.equals(posFilter), () -> { posFilter = f; paint[0].run(); }));
                sorts.removeAllViews();
                for (int k = 0; k < SORT_LABELS.length; k++) {
                    final int idx = k;
                    sorts.addView(pill(SORT_LABELS[k], k == sortIndex, () -> { sortIndex = idx; paint[0].run(); }));
                }
                fillPlayers(list);
            };
            paint[0].run();
            search.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
                @Override public void onTextChanged(CharSequence s, int st, int b, int c) { }
                @Override public void afterTextChanged(Editable s) { query = s.toString(); fillPlayers(list); }
            });
        } catch (Exception e) {
            toast(Lang.t("Gagal membaca pemain: ") + msg(e));
        }
    }

    /** Chip pilihan (filter, urutan, tab) sama dengan layar utama. */
    private View pill(String label, boolean on, Runnable action) {
        TextView c = text(label, 12, on ? kx.ON_ACCENT : TEXT, true);
        c.setGravity(Gravity.CENTER);
        c.setPadding(dp(14), dp(8), dp(14), dp(8));
        c.setBackground(kx.rect(on ? kx.ACCENT : kx.PANEL2, 4, on ? 0 : LINE));
        c.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2);
        l.rightMargin = dp(6);
        c.setLayoutParams(l);
        return c;
    }

    private boolean matchesFilter(String pos) {
        switch (posFilter) {
            case "GK": return "GK".equals(pos);
            case "Bek": return "CB".equals(pos) || "LB".equals(pos) || "RB".equals(pos);
            case "Gelandang": return "DMF".equals(pos) || "CMF".equals(pos) || "LMF".equals(pos) || "RMF".equals(pos) || "AMF".equals(pos);
            case "Penyerang": return "LWF".equals(pos) || "RWF".equals(pos) || "SS".equals(pos) || "CF".equals(pos);
            default: return true;
        }
    }

    private static final class Row {
        int i; String card, name, pos; int age, ca, pa, goal, assist, games, until, wage, num, squad; boolean injured;
        JSONObject p;
    }

    private void fillPlayers(LinearLayout list) {
        list.removeAllViews();
        try {
            NativeCareerRepository r = repo();
            NativeCareerRepository.SquadView sv = null;
            try { sv = r.squad(); } catch (JSONException ignored) { }
            List<Row> rows = new ArrayList<>();
            String q = query.trim().toLowerCase(Locale.ROOT);
            for (int i = 0; i < r.playerCount(); i++) {
                Row x = new Row();
                x.i = i; x.card = r.cardAt(i); x.p = r.player(i); x.name = r.displayName(i);
                // Catalog/squad snapshots can contain an empty player slot during cloud refresh.
                // Skip the incomplete row instead of dereferencing a null JSONObject on the UI thread.
                if (x.p == null) continue;
                x.pos = GameData.positionName(NativeCareerRepository.param(x.p, 0));
                if (!matchesFilter(x.pos)) continue;
                x.age = NativeCareerRepository.age(x.p);
                int[] cp = NativeCareerRepository.caPa(x.p);
                x.ca = cp == null ? 0 : cp[0]; x.pa = cp == null ? 0 : cp[1];
                x.goal = x.p.optInt("goal", 0); x.assist = x.p.optInt("assist", 0); x.games = x.p.optInt("games", 0);
                JSONObject ct = x.p.optJSONObject("_iml_contract");
                x.until = ct == null ? 9999 : ct.optInt("until", 9999);
                x.wage = ct == null ? 0 : ct.optInt("wage", 0);
                x.injured = r.isInjured(x.card);
                x.num = 999; x.squad = 200000 + i;
                if (sv != null) for (int k = 0; k < sv.list.length(); k++) {
                    if (x.card.equals(sv.cardOf(k))) {
                        JSONObject e = sv.list.optJSONObject(k);
                        x.num = e == null ? 999 : e.optInt("uniform_number", 999);
                        int slot = sv.slotOf(k);
                        x.squad = slot >= 0 && slot < 24 ? slot * 100 + k : 100000 + k;
                    }
                }
                if (!q.isEmpty()) {
                    StringBuilder hay = new StringBuilder(x.name).append(' ').append(x.pos).append(' ')
                            .append(GameData.nationName(x.p.optInt("_nation_id", 0))).append(' ').append(x.card);
                    for (String sk : NativeCareerRepository.skills(x.p)) hay.append(' ').append(GameData.skillName(sk));
                    hay.append(' ').append(psName(true, playStyle(x.p, 0))).append(' ').append(psName(false, playStyle(x.p, 1)));
                    if (!hay.toString().toLowerCase(Locale.ROOT).contains(q)) continue;
                }
                rows.add(x);
            }
            final String key = SORT_KEYS[sortIndex];
            Comparator<Row> cmp;
            switch (key) {
                case "name": cmp = Comparator.comparing(x -> x.name.toLowerCase(Locale.ROOT)); break;
                case "pos": cmp = Comparator.comparingInt(x -> GameData.positionId(x.pos)); break;
                case "age": cmp = Comparator.comparingInt(x -> -x.age); break;
                case "ca": cmp = Comparator.comparingInt(x -> -x.ca); break;
                case "pa": cmp = Comparator.comparingInt(x -> -x.pa); break;
                case "goal": cmp = Comparator.comparingInt(x -> -x.goal); break;
                case "assist": cmp = Comparator.comparingInt(x -> -x.assist); break;
                case "games": cmp = Comparator.comparingInt(x -> -x.games); break;
                case "contract": cmp = Comparator.comparingInt(x -> x.until); break;
                case "wage": cmp = Comparator.comparingInt(x -> -x.wage); break;
                case "num": cmp = Comparator.comparingInt(x -> x.num); break;
                default: cmp = Comparator.comparingInt(x -> x.squad); break;
            }
            Collections.sort(rows, cmp.thenComparingInt(x -> x.i));
            for (int k = 0; k < rows.size(); k++) {
                if (k > 0) list.addView(kx.divider());
                list.addView(playerRow(rows.get(k)));
            }
            if (rows.isEmpty()) {
                TextView none = text("Tidak ada pemain yang cocok.", 13, MUTED, false);
                none.setPadding(dp(4), dp(14), dp(4), dp(14));
                list.addView(none);
            }
        } catch (Exception e) {
            list.addView(text(Lang.t("Gagal: ") + msg(e), 12, MUTED, false));
        }
    }

    private View playerRow(Row x) {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(10), dp(2), dp(10));
        row.setBackground(kx.ripple(new android.graphics.drawable.ColorDrawable(0), 10));
        TextView no = text(x.num > 0 && x.num < 100 ? String.valueOf(x.num) : "–", 13, MUTED, true);
        no.setGravity(Gravity.CENTER);
        row.addView(no, new LinearLayout.LayoutParams(dp(26), -2));
        PlayerPhotoView ph = new PlayerPhotoView(a);
        ph.setPlayer(x.name, x.pos);
        ph.setCard(x.card);
        ph.setPesdbCard(x.p.optString("_pesdb_card_id", ""));
        row.addView(ph, new LinearLayout.LayoutParams(dp(42), dp(42)));
        LinearLayout mid = new LinearLayout(a);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.setPadding(dp(12), 0, dp(8), 0);
        TextView nm = text(PlayerNames.formatDisplayName(x.name) + (x.injured ? "  ✚" : ""), 15, x.injured ? KxUi.RED : TEXT, true);
        nm.setSingleLine(true);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        mid.addView(nm);
        mid.addView(chipRow(x.pos, x.age, GameData.nationName(x.p.optInt("_nation_id", 0))), lp(0, 4, 0, 0));
        String ps = playStyle(x.p, 0) > 0 ? " · " + psName(true, playStyle(x.p, 0)) : "";
        TextView stats = text("CA " + x.ca + " · PA " + x.pa + " · " + x.games + " " + Lang.t("main") + " · "
                + x.goal + " " + Lang.t("gol") + ps, 11, MUTED, false);
        stats.setSingleLine(true);
        stats.setEllipsize(android.text.TextUtils.TruncateAt.END);
        mid.addView(stats, lp(0, 4, 0, 0));
        row.addView(mid, new LinearLayout.LayoutParams(0, -2, 1f));
        int ovr = x.p.optInt("_overall", 0);
        if (ovr > 0) row.addView(kx.rating(ovr, 14));
        if (requireOfflineCareer() && VipStatus.active(a)) {
            row.addView(smallButton("Hapus", () -> deletePlayerFromList(x.card, x.name)),
                    new LinearLayout.LayoutParams(-2, dp(40)));
        }
        TextView chev = text("›", 20, MUTED, true);
        chev.setPadding(dp(8), 0, 0, 0);
        row.addView(chev);
        row.setOnClickListener(v -> showPlayerEditor(x.i));
        return row;
    }

    private View chipRow(String pos, int age, String nat) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(kx.posChip(pos));
        r.addView(text("  " + age + " " + Lang.t("th"), 12, age > GameData.AGE_MAX_OK ? KxUi.RED : TEXT, false));
        TextView natTx = text("  ·  " + nat, 12, MUTED, false);
        natTx.setSingleLine(true);
        natTx.setEllipsize(android.text.TextUtils.TruncateAt.END);
        r.addView(natTx, new LinearLayout.LayoutParams(0, -2, 1f));
        return r;
    }

    // =================================================================== EDITOR PEMAIN

    private Runnable editorClose;
    private Runnable editorOrientationRefresh;

    /** Editor pemain yang kembali ke layar pemanggil (mis. tabel Pemain di kerangka baru). */
    public void showPlayerEditor(int index, Runnable onClose) {
        editorClose = onClose;
        showPlayerEditor(index);
    }

    private void closeEditor() {
        editorOrientationRefresh = null;
        Runnable r = editorClose;
        if (r != null) r.run(); else showPlayers();
    }

    /** Reflow the active player editor after MainActivity receives an orientation change. */
    public void onConfigurationChanged() {
        Runnable refresh = editorOrientationRefresh;
        if (refresh != null) refresh.run();
    }

    private int editorTab;
    private static final String[] EDITOR_TABS = {"Profil", "Posisi", "Kemampuan", "Skill", "Penampilan", "PESDB"};

    /** Pilihan bergaya kolom isian: ketuk lalu pilih dari daftar (pengganti Spinner). */
    private final class Pick {
        final String title;
        final String[] labels;
        final TextView view;
        int sel;
        IntCallback onChange;

        Pick(String title, String[] labels, int sel) {
            this.title = title;
            this.labels = labels;
            this.sel = Math.max(0, Math.min(labels.length - 1, sel));
            view = text(labels.length == 0 ? "" : labels[this.sel], 15, TEXT, false);
            view.setSingleLine(true);
            view.setEllipsize(android.text.TextUtils.TruncateAt.END);
            view.setGravity(Gravity.CENTER_VERTICAL);
            view.setPadding(dp(14), 0, dp(36), 0);
            view.setOnClickListener(v -> open());
        }

        void open() {
            if (!KxDialog.alive(a)) return;
            final android.app.Dialog dialog = new android.app.Dialog(a);
            LinearLayout sheet = new LinearLayout(a);
            sheet.setOrientation(LinearLayout.VERTICAL);
            sheet.setPadding(dp(18), dp(10), dp(18), dp(14));
            GradientDrawable surface = new GradientDrawable();
            surface.setColor(PANEL);
            surface.setCornerRadii(new float[]{dp(6), dp(6), dp(6), dp(6), 0, 0, 0, 0});
            surface.setStroke(Math.max(1, dp(1)), LINE);
            sheet.setBackground(surface);

            View handle = new View(a);
            GradientDrawable handleBg = new GradientDrawable();
            handleBg.setColor(KxUi.alpha(MUTED, 0.55f));
            handleBg.setCornerRadius(dp(3));
            handle.setBackground(handleBg);
            LinearLayout.LayoutParams handleLp = new LinearLayout.LayoutParams(dp(38), dp(5));
            handleLp.gravity = Gravity.CENTER_HORIZONTAL;
            handleLp.bottomMargin = dp(14);
            sheet.addView(handle, handleLp);

            TextView heading = text(Lang.t(title), 16, TEXT, true);
            heading.setPadding(dp(2), dp(2), dp(2), dp(12));
            sheet.addView(heading);

            ScrollView scroll = new ScrollView(a);
            scroll.setFillViewport(false);
            LinearLayout choices = new LinearLayout(a);
            choices.setOrientation(LinearLayout.VERTICAL);
            for (int k = 0; k < labels.length; k++) {
                final int choice = k;
                LinearLayout row = new LinearLayout(a);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(14), dp(13), dp(14), dp(13));
                GradientDrawable rowBg = new GradientDrawable();
                rowBg.setColor(k == sel ? KxUi.alpha(ACCENT, 0.16f) : KxUi.alpha(PANEL, 0.01f));
                rowBg.setCornerRadius(dp(4));
                if (k == sel) rowBg.setStroke(Math.max(1, dp(1)), KxUi.alpha(ACCENT, 0.65f));
                row.setBackground(rowBg);
                TextView name = text(Lang.t(labels[k]), 14, k == sel ? TEXT : MUTED, k == sel);
                row.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
                if (k == sel) {
                    TextView mark = text("✓", 16, ACCENT, true);
                    row.addView(mark);
                }
                row.setMinimumHeight(dp(48));
                row.setOnClickListener(v -> {
                    dialog.dismiss();
                    if (choice == sel) return;
                    setSelection(choice);
                    if (onChange != null) onChange.run(choice);
                });
                LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
                rowLp.bottomMargin = dp(5);
                choices.addView(row, rowLp);
            }
            scroll.addView(choices, new ScrollView.LayoutParams(-1, -2));
            int maxHeight = (int) (a.getResources().getDisplayMetrics().heightPixels * 0.68f);
            sheet.addView(scroll, new LinearLayout.LayoutParams(-1, Math.min(maxHeight, dp(Math.max(180, labels.length * 54)))));
            dialog.setContentView(sheet);
            Window window = dialog.getWindow();
            if (window != null) {
                window.setBackgroundDrawableResource(android.R.color.transparent);
                window.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                android.view.WindowManager.LayoutParams attrs = window.getAttributes();
                attrs.width = android.view.WindowManager.LayoutParams.MATCH_PARENT;
                attrs.height = android.view.WindowManager.LayoutParams.WRAP_CONTENT;
                attrs.gravity = Gravity.BOTTOM;
                attrs.dimAmount = 0.48f;
                window.setAttributes(attrs);
                window.setWindowAnimations(android.R.style.Animation_InputMethod);
            }
            dialog.show();
            if (window != null) {
                window.setLayout(-1, -2);
                window.setBackgroundDrawableResource(android.R.color.transparent);
            }
        }

        int getSelectedItemPosition() { return sel; }

        void setSelection(int k) {
            if (k < 0 || k >= labels.length) return;
            sel = k;
            view.setText(Lang.t(labels[k]));
        }
    }

    private View pickField(String label, Pick pk) {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        l.addView(fieldLabel(label), lp(2, 0, 0, 6));
        FrameLayout box = new FrameLayout(a);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(mix(BG, PANEL, 0.55f));
        bg.setStroke(dp(1), LINE);
        bg.setCornerRadius(dp(5));
        box.setBackground(bg);
        box.addView(pk.view, new FrameLayout.LayoutParams(-1, dp(48)));
        TextView chev = text("▾", 16, MUTED, true);
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(-2, -2);
        cl.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        cl.rightMargin = dp(14);
        box.addView(chev, cl);
        l.addView(box, lp(0, 0, 0, 0));
        return l;
    }

    public void showPlayerEditor(int index) {
        if (!requireVipOffline(NativeVipAccessPolicy.Feature.ADVANCED_PLAYER_EDITOR)) return;
        palette();
        try {
            NativeCareerRepository r = repo();
            final String card = r.cardAt(index);
            final JSONObject p = r.player(index);
            final String originalJson = p.toString();
            final String originalName = r.resolvedName(index);
            final int originalNumber = currentSquadNumber(r, card, p);

            LinearLayout page = page("EDIT PEMAIN", r.displayName(index));
            back = this::closeEditor;

            LinearLayout bar = new LinearLayout(a);
            Button cancel = wideButton("‹ Kembali", true, null);
            Button save = wideButton("Simpan", false, null);
            bar.addView(cancel, weight(0));
            LinearLayout.LayoutParams saveLp = weight(10);
            saveLp.weight = 1.4f;
            bar.addView(save, saveLp);

            // ---------- Kartu pemain
            String pos0 = GameData.positionName(NativeCareerRepository.param(p, 0));
            LinearLayout hero = card();
            GradientDrawable heroBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{mix(ACCENT, PANEL, 0.16f), PANEL});
            heroBg.setCornerRadius(dp(6));
            heroBg.setStroke(dp(1), LINE);
            hero.setBackground(heroBg);
            LinearLayout heroTop = new LinearLayout(a);
            heroTop.setGravity(Gravity.CENTER_VERTICAL);
            PlayerPhotoView photo = new PlayerPhotoView(a);
            photo.setPlayer(originalName, pos0);
            photo.setCard(card);
            photo.setPesdbCard(p.optString("_pesdb_card_id", ""));
            heroTop.addView(photo, new LinearLayout.LayoutParams(dp(72), dp(72)));
            LinearLayout heroMid = new LinearLayout(a);
            heroMid.setOrientation(LinearLayout.VERTICAL);
            heroMid.setPadding(dp(14), 0, dp(8), 0);
            TextView heroName = text(originalName, 19, TEXT, true);
            heroName.setSingleLine(true);
            heroName.setEllipsize(android.text.TextUtils.TruncateAt.END);
            heroMid.addView(heroName);
            heroMid.addView(chipRow(pos0, NativeCareerRepository.age(p), GameData.nationName(p.optInt("_nation_id", 0))), lp(0, 6, 0, 0));
            int[] cpHero = NativeCareerRepository.caPa(p);
            if (cpHero != null) heroMid.addView(text("CA " + cpHero[0] + " · PA " + cpHero[1], 12, MUTED, true), lp(0, 6, 0, 0));
            heroTop.addView(heroMid, new LinearLayout.LayoutParams(0, -2, 1f));
            heroTop.addView(kx.rating(p.optInt("_overall", 0), 20));
            hero.addView(heroTop);
            // Statistik profil dibuat 2x2 agar label dan angka tetap terbaca di layar HP sempit.
            LinearLayout heroStats = new LinearLayout(a);
            heroStats.setOrientation(LinearLayout.VERTICAL);
            LinearLayout heroStatsTop = new LinearLayout(a);
            heroStatsTop.addView(stat("Main", String.valueOf(p.optInt("games", 0))), weight(0));
            heroStatsTop.addView(stat("Gol", String.valueOf(p.optInt("goal", 0))), weight(8));
            LinearLayout heroStatsBottom = new LinearLayout(a);
            heroStatsBottom.addView(stat("Assist", String.valueOf(p.optInt("assist", 0))), weight(0));
            heroStatsBottom.addView(stat("Merah", String.valueOf(p.optInt("red_card", 0))), weight(8));
            heroStats.addView(heroStatsTop);
            heroStats.addView(heroStatsBottom, lp(0, 8, 0, 0));
            hero.addView(heroStats, lp(0, 14, 0, 0));
            JSONObject lvl = p.optJSONObject("level_info");
            String meta = Lang.t("ID kartu") + " " + card + " · Serial " + r.serialAt(index);
            if (lvl != null) meta += " · Level " + lvl.optInt("level") + "/" + lvl.optInt("level_limit");
            hero.addView(text(meta, 10.5f, MUTED, false), lp(0, 12, 0, 0));
            page.addView(hero, lp(0, 0, 0, 12));

            // ---------- Tab: Profil · Posisi · Kemampuan · Skill · Penampilan · PESDB
            // Semua pane tetap hidup untuk Simpan; grid berubah dari 3×2 portrait menjadi satu baris landscape.
            LinearLayout tabs = new LinearLayout(a);
            tabs.setOrientation(LinearLayout.VERTICAL);
            page.addView(tabs, lp(0, 0, 0, 12));
            final LinearLayout[] panes = new LinearLayout[EDITOR_TABS.length];
            for (int k = 0; k < panes.length; k++) {
                panes[k] = new LinearLayout(a);
                panes[k].setOrientation(LinearLayout.VERTICAL);
                page.addView(panes[k], lp(0, 0, 0, 0));
            }
            if (editorTab < 0 || editorTab >= EDITOR_TABS.length) editorTab = 0;
            final boolean[] editorLandscape = {isLandscape()};
            final Runnable[] paintTabs = new Runnable[1];
            paintTabs[0] = () -> {
                tabs.removeAllViews();
                // Landscape uses one full-width row; portrait keeps the readable 3×2 grid.
                int columns = editorLandscape[0] ? EDITOR_TABS.length : 3;
                int rowCount = (EDITOR_TABS.length + columns - 1) / columns;
                for (int rowIndex = 0; rowIndex < rowCount; rowIndex++) {
                    LinearLayout tabRow = new LinearLayout(a);
                    tabRow.setOrientation(LinearLayout.HORIZONTAL);
                    tabs.addView(tabRow, lp(0, rowIndex == 0 ? 0 : 6, 0, 0));
                    for (int col = 0; col < columns; col++) {
                        final int idx = rowIndex * columns + col;
                        if (idx >= EDITOR_TABS.length) break;
                        TextView tab = (TextView) pill(EDITOR_TABS[idx], idx == editorTab,
                                () -> { editorTab = idx; paintTabs[0].run(); });
                        tab.setSingleLine(true);
                        tab.setTextSize(editorLandscape[0] ? 12f : 11.5f);
                        tab.setPadding(dp(4), dp(10), dp(4), dp(10));
                        LinearLayout.LayoutParams tabLp = new LinearLayout.LayoutParams(0, -2, 1f);
                        if (col > 0) tabLp.leftMargin = dp(5);
                        tabLp.rightMargin = 0;
                        tabRow.addView(tab, tabLp);
                        panes[idx].setVisibility(idx == editorTab ? View.VISIBLE : View.GONE);
                    }
                }
            };
            paintTabs[0].run();
            final LinearLayout tProf = panes[0], tPos = panes[1], tAbil = panes[2], tSkill = panes[3], tAppearance = panes[4], tPes = panes[5];

            // ---------- Penampilan pemain: pilihan disimpan sebagai metadata profil
            final String[] appearance = new String[]{"home_red", "classic_black", "default", "none", "short", "none", "middle", "natural"};
            JSONObject savedAppearance = p.optJSONObject("_kx_appearance");
            if (savedAppearance != null) {
                appearance[0] = savedAppearance.optString("kit", savedAppearance.optString("kit_id", appearance[0]));
                appearance[1] = savedAppearance.optString("boots", savedAppearance.optString("boot_id", appearance[1]));
                appearance[2] = savedAppearance.optString("hair", savedAppearance.optString("hair_id", appearance[2]));
                appearance[3] = savedAppearance.optString("tattoo", savedAppearance.optString("tattoo_id", appearance[3]));
                appearance[4] = savedAppearance.optString("sleeve", appearance[4]);
                org.json.JSONArray savedAccessories = savedAppearance.optJSONArray("accessories");
                if (savedAccessories != null && savedAccessories.length() > 0) appearance[5] = savedAccessories.optString(0, "none");
                else appearance[5] = savedAppearance.optString("accessory", appearance[5]);
                appearance[6] = savedAppearance.optString("socks", savedAppearance.optString("socks_id", appearance[6]));
                appearance[7] = savedAppearance.optString("movement_style", appearance[7]);
            }
            int[] appearanceColors = new int[]{ACCENT, TEXT};
            KxPlayerAppearancePreview appearancePreview = new KxPlayerAppearancePreview(
                    a, kx, p.optString("player_id", card), originalName, originalNumber, "GK".equalsIgnoreCase(pos0), card,
                    NativeCareerRepository.param(p, 47), NativeCareerRepository.param(p, 48), appearanceColors,
                    (kitId, bootsId, hairId, tattooId, sleeveId, accessoriesId, socksId, movementStyleId) -> {
                        appearance[0] = kitId; appearance[1] = bootsId;
                        appearance[2] = hairId; appearance[3] = tattooId; appearance[4] = sleeveId;
                        appearance[5] = accessoriesId; appearance[6] = socksId; appearance[7] = movementStyleId;
                    });
            appearancePreview.setInitialAppearance(appearance[0], appearance[1], appearance[2], appearance[3],
                    appearance[4], appearance[5], appearance[6], appearance[7]);
            // Model 3D stays in the editor header while the user switches between all six tabs.
            // Use a shorter viewport in landscape so the full-width editor keeps more working area.
            appearancePreview.setPreviewHeightDp(editorLandscape[0] ? 210 : 270);
            page.addView(appearancePreview.takePreviewView(), 2, lp(0, 0, 0, 12));
            tAppearance.addView(appearancePreview, lp(0, 0, 0, 12));
            tAppearance.addView(text("Penyesuaian penampilan tersimpan di .Xsave. Preview 3D tetap terlihat saat berpindah tab.", 11, MUTED, false), lp(0, 0, 0, 8));
            editorOrientationRefresh = () -> {
                if (!page.isAttachedToWindow()) return;
                boolean nowLandscape = isLandscape();
                if (nowLandscape == editorLandscape[0]) return;
                editorLandscape[0] = nowLandscape;
                appearancePreview.setPreviewHeightDp(nowLandscape ? 210 : 270);
                paintTabs[0].run();
            };

            // ---------- Profil: identitas, data diri, kesehatan
            LinearLayout id = section(tProf, "IDENTITAS");
            EditText name = input(id, "Nama pemain", originalName, false);
            EditText number = input(id, "Nomor punggung (1–99)", originalNumber > 0 ? String.valueOf(originalNumber) : "", true);
            CheckBox lock = new CheckBox(a);
            lock.setText(Lang.t("Kunci pemain"));
            lock.setTextColor(TEXT);
            lock.setTextSize(15);
            lock.setChecked("YES".equalsIgnoreCase(p.optString("is_lock", "NO")));
            lock.setButtonTintList(new ColorStateList(
                    new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
                    new int[]{ACCENT, MUTED}));
            lock.setPadding(dp(10), dp(6), dp(6), dp(6));
            GradientDrawable lockBg = new GradientDrawable();
            lockBg.setColor(mix(BG, PANEL, 0.55f));
            lockBg.setStroke(dp(1), LINE);
            lockBg.setCornerRadius(dp(4));
            lock.setBackground(lockBg);
            id.addView(lock, lp(0, 14, 0, 0));

            LinearLayout prof = section(tProf, "PROFIL");
            EditText age = makeInput(String.valueOf(NativeCareerRepository.age(p)), true);
            EditText height = makeInput(String.valueOf(NativeCareerRepository.param(p, 47)), true);
            EditText weightIn = makeInput(String.valueOf(NativeCareerRepository.param(p, 48)), true);
            prof.addView(fieldRow(fieldCell("Umur (16–40)", age), fieldCell("Tinggi (cm)", height), fieldCell("Berat (kg)", weightIn)));
            List<Integer> natIds = new ArrayList<>(GameData.NATIONS.keySet());
            int curNat = p.optInt("_nation_id", 0);
            if (!natIds.contains(curNat)) natIds.add(0, curNat);
            String[] natLabels = new String[natIds.size()];
            for (int k = 0; k < natIds.size(); k++) natLabels[k] = GameData.nationName(natIds.get(k));
            Pick nat = new Pick("Negara", natLabels, Math.max(0, natIds.indexOf(curNat)));
            Pick foot = new Pick("Kaki dominan", new String[]{"Kanan", "Kiri"}, NativeCareerRepository.param(p, 43) == 1 ? 1 : 0);
            LinearLayout natFoot = new LinearLayout(a);
            natFoot.addView(pickField("Negara", nat), weight(0));
            LinearLayout.LayoutParams footLp = weight(10);
            footLp.weight = 0.7f;
            natFoot.addView(pickField("Kaki dominan", foot), footLp);
            prof.addView(natFoot, lp(0, 14, 0, 0));
            EditText ovr = makeInput(String.valueOf(p.optInt("_overall", 0)), true);
            int[] cp = NativeCareerRepository.caPa(p);
            EditText ca = cp == null ? null : makeInput(String.valueOf(cp[0]), true);
            EditText pa = cp == null ? null : makeInput(String.valueOf(cp[1]), true);
            if (ca != null && pa != null)
                prof.addView(fieldRow(fieldCell("Overall (0–150)", ovr),
                        fieldCell("CA (" + NativeCareerRepository.CAPA_MIN + "–" + NativeCareerRepository.CAPA_MAX + ")", ca),
                        fieldCell("PA (" + NativeCareerRepository.CAPA_MIN + "–" + NativeCareerRepository.CAPA_MAX + ")", pa)), lp(0, 14, 0, 0));
            else prof.addView(fieldCell("Overall kartu (0–150)", ovr), lp(0, 14, 0, 0));
            JSONObject ct = p.optJSONObject("_iml_contract");
            EditText wage = makeInput(ct == null ? "0" : ct.optString("wage", "0"), true);
            EditText until = makeInput(ct == null ? "0" : ct.optString("until", "0"), true);
            prof.addView(fieldRow(fieldCell("Gaji kontrak", wage), fieldCell("Kontrak berakhir", until)), lp(0, 14, 0, 0));

            LinearLayout hBox = section(tProf, "KESEHATAN");
            boolean injured = r.isInjured(card);
            hBox.addView(text(Lang.t(injured ? "Cedera" : "Fit") + " · " + Lang.t("kelelahan") + " " + r.fatigue(card), 13, injured ? KxUi.RED : TEXT, true));
            hBox.addView(wideButton("Pulihkan pemain ini", true, () -> {
                try { repo().healOne(card); toast(Lang.t("Dipulihkan")); } catch (Exception e) { toast(msg(e)); }
            }), lp(0, 8, 0, 0));

            // ---------- Posisi & gaya bermain
            LinearLayout posBox = section(tPos, "POSISI");
            Pick main = new Pick("Posisi utama", GameData.POS_LABEL, Math.max(0, Math.min(12, NativeCareerRepository.param(p, 0))));
            posBox.addView(pickField("Posisi utama", main), lp(0, 0, 0, 10));
            posBox.addView(text("Ketuk posisi: Buruk → Bisa → Alami", 11, MUTED, false), lp(0, 0, 0, 8));
            LinearLayout fitGrid = new LinearLayout(a);
            fitGrid.setOrientation(LinearLayout.VERTICAL);
            posBox.addView(fitGrid);
            Runnable[] paintFits = new Runnable[1];
            paintFits[0] = () -> {
                fitGrid.removeAllViews();
                String[] order = {"LWF", "CF", "RWF", "SS", "LMF", "AMF", "RMF", "CMF", "DMF", "LB", "CB", "RB", "GK"};
                LinearLayout line = null;
                for (int k = 0; k < order.length; k++) {
                    if (k % 4 == 0) { line = new LinearLayout(a); fitGrid.addView(line, lp(0, 0, 0, 6)); }
                    final String ps = order[k];
                    int lv = NativeCareerRepository.positionFit(p, ps);
                    boolean isMain = GameData.positionName(NativeCareerRepository.param(p, 0)).equals(ps);
                    TextView b = text(ps + "\n" + Lang.t(isMain ? "Utama" : lv == 2 ? "Alami" : lv == 1 ? "Bisa" : "Buruk"),
                            12, lv > 0 ? 0xFFFFFFFF : MUTED, true);
                    b.setGravity(Gravity.CENTER);
                    b.setPadding(dp(4), dp(8), dp(4), dp(8));
                    int col = lv == 2 ? 0xFF1E9E63 : lv == 1 ? 0xFF1F5E3E : kx.PANEL2;
                    GradientDrawable gd = new GradientDrawable();
                    gd.setColor(col);
                    gd.setCornerRadius(dp(4));
                    gd.setStroke(dp(isMain ? 2 : 1), isMain ? ACCENT : lv > 0 ? col : LINE);
                    b.setBackground(gd);
                    b.setOnClickListener(v -> {
                        if (GameData.positionName(NativeCareerRepository.param(p, 0)).equals(ps)) { toast(Lang.t("Posisi utama selalu Alami")); return; }
                        try { NativeCareerRepository.applyPositionFit(p, ps, (NativeCareerRepository.positionFit(p, ps) + 1) % 3); paintFits[0].run(); }
                        catch (Exception e) { toast(msg(e)); }
                    });
                    line.addView(b, weight(k % 4 == 0 ? 0 : 6));
                }
                if (line != null) for (int k = order.length % 4; k > 0 && k < 4; k++) line.addView(new View(a), weight(6));
            };
            paintFits[0].run();
            main.onChange = w -> {
                if (w == NativeCareerRepository.param(p, 0)) return;
                try { NativeCareerRepository.applyMainPosition(p, w); paintFits[0].run(); } catch (Exception e) { toast(msg(e)); }
            };
            posBox.addView(wideButton("Semua posisi lapangan: Alami", true, () -> {
                try { NativeCareerRepository.applyAllOutfieldFull(p); paintFits[0].run(); toast(Lang.t("Semua posisi lapangan Alami")); }
                catch (Exception e) { toast(msg(e)); }
            }), lp(0, 6, 0, 0));

            LinearLayout psBox = section(tPos, "GAYA BERMAIN");
            List<Integer> ps1 = new ArrayList<>(GameData.PLAY_STYLE_ATTACK.keySet());
            List<Integer> ps2 = new ArrayList<>(GameData.PLAY_STYLE_DEFENCE.keySet());
            int cur1 = playStyle(p, 0), cur2 = playStyle(p, 1);
            if (!ps1.contains(cur1)) ps1.add(cur1);
            if (!ps2.contains(cur2)) ps2.add(cur2);
            Pick style1 = new Pick("Gaya menyerang", names(ps1, true), ps1.indexOf(cur1));
            Pick style2 = new Pick("Gaya bertahan", names(ps2, false), ps2.indexOf(cur2));
            LinearLayout styleGrid = new LinearLayout(a);
            int availableWidthPx = a.getResources().getDisplayMetrics().widthPixels;
            float density = a.getResources().getDisplayMetrics().density;
            boolean styleColumns = UiLayoutPolicy.useColumns(availableWidthPx, density, 2);
            styleGrid.setOrientation(styleColumns ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
            styleGrid.setGravity(Gravity.TOP);
            psBox.addView(styleGrid);
            LinearLayout attackTile = new LinearLayout(a);
            attackTile.setOrientation(LinearLayout.VERTICAL);
            attackTile.setPadding(dp(10), dp(10), dp(10), dp(10));
            GradientDrawable attackBg = new GradientDrawable();
            attackBg.setColor(mix(PANEL, ACCENT, 0.10f));
            attackBg.setCornerRadius(dp(5));
            attackBg.setStroke(dp(1), mix(LINE, ACCENT, 0.45f));
            attackTile.setBackground(attackBg);
            attackTile.addView(pickField("⚔ Gaya menyerang", style1));
            attackTile.addView(text("Pola pergerakan saat menyerang", 10, MUTED, false), lp(0, 6, 0, 0));
            LinearLayout defenceTile = new LinearLayout(a);
            defenceTile.setOrientation(LinearLayout.VERTICAL);
            defenceTile.setPadding(dp(10), dp(10), dp(10), dp(10));
            GradientDrawable defenceBg = new GradientDrawable();
            defenceBg.setColor(mix(PANEL, ACCENT, 0.06f));
            defenceBg.setCornerRadius(dp(5));
            defenceBg.setStroke(dp(1), LINE);
            defenceTile.setBackground(defenceBg);
            defenceTile.addView(pickField("🛡 Gaya bertahan", style2));
            defenceTile.addView(text("Peran saat tim bertahan", 10, MUTED, false), lp(0, 6, 0, 0));
            if (styleColumns) {
                styleGrid.addView(attackTile, weight(0));
                styleGrid.addView(defenceTile, weight(6));
            } else {
                styleGrid.addView(attackTile, new LinearLayout.LayoutParams(-1, -2));
                LinearLayout.LayoutParams defenceLp = new LinearLayout.LayoutParams(-1, -2);
                defenceLp.topMargin = dp(8);
                styleGrid.addView(defenceTile, defenceLp);
            }

            // ---------- Skill
            LinearLayout skBox = section(tSkill, "SKILL");
            final List<String> skills = new ArrayList<>(NativeCareerRepository.skills(p));
            GridLayout skList = new GridLayout(a);
            skList.setColumnCount(2);
            skList.setUseDefaultMargins(false);
            skBox.addView(skList);
            final Runnable[] paintSkillList = new Runnable[1];
            paintSkillList[0] = () -> {
                skList.removeAllViews();
                if (skills.isEmpty()) {
                    TextView empty = text("Belum ada skill", 13, MUTED, false);
                    skList.addView(empty, new GridLayout.LayoutParams(
                            GridLayout.spec(0, 1f), GridLayout.spec(0)));
                }
                for (int k = 0; k < skills.size(); k++) {
                    final String sk = skills.get(k);
                    LinearLayout chip = new LinearLayout(a);
                    chip.setOrientation(LinearLayout.HORIZONTAL);
                    chip.setGravity(Gravity.CENTER_VERTICAL);
                    chip.setPadding(dp(10), dp(9), dp(6), dp(9));
                    GradientDrawable chipBg = new GradientDrawable();
                    chipBg.setColor(mix(PANEL, ACCENT, 0.10f));
                    chipBg.setStroke(dp(1), mix(LINE, ACCENT, 0.32f));
                    chipBg.setCornerRadius(dp(4));
                    chip.setBackground(chipBg);
                    TextView sn = text(GameData.skillName(sk), 12.5f, TEXT, true);
                    sn.setMaxLines(2);
                    sn.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    chip.addView(sn, new LinearLayout.LayoutParams(0, -2, 1f));
                    TextView rm = text("×", 17, MUTED, true);
                    rm.setGravity(Gravity.CENTER);
                    rm.setPadding(dp(7), 0, dp(4), 0);
                    rm.setContentDescription(Lang.t("Hapus") + " " + GameData.skillName(sk));
                    rm.setOnClickListener(v -> { skills.remove(sk); paintSkillList[0].run(); });
                    chip.addView(rm);
                    GridLayout.LayoutParams cell = new GridLayout.LayoutParams(
                            GridLayout.spec(k / 2, 1f), GridLayout.spec(k % 2, 1f));
                    cell.width = 0;
                    cell.setMargins(0, 0, dp(7), dp(7));
                    skList.addView(chip, cell);
                }
            };
            Runnable paintSkills = () -> paintSkillList[0].run();
            paintSkills.run();
            skBox.addView(wideButton("Pilih skill…", true, () -> pickSkills(skills, paintSkills)), lp(0, 10, 0, 0));
            JSONArray extra = p.optJSONArray("additional_skill_id");
            if (extra != null && extra.length() > 0)
                skBox.addView(text(Lang.t("ID skill tambahan kartu:") + " " + extra.toString(), 11, MUTED, false), lp(0, 8, 0, 0));

            // ---------- Kemampuan
            LinearLayout abBox = section(tAbil, "KEMAMPUAN");
            JSONArray base = p.optJSONArray("_careerplan_base_parameters");
            final List<int[]> attrIdx = new ArrayList<>();
            final List<EditText> attrIn = new ArrayList<>();
            // Responsive attribute matrix: 2 columns on compact portrait phones,
            // 3 on medium screens and 4 on wide layouts. The same EditText/SeekBar pair
            // remains the source of truth for saving and PESDB integration.
            int attrColumns = UiLayoutPolicy.attributeGridColumns(
                    a.getResources().getDisplayMetrics().widthPixels,
                    a.getResources().getDisplayMetrics().density);
            LinearLayout attrGrid = new LinearLayout(a);
            attrGrid.setOrientation(LinearLayout.VERTICAL);
            abBox.addView(attrGrid);
            LinearLayout attrRow = null;
            int attrColumn = 0;
            for (int k = 14; k <= 40; k++) {
                if (k == 33) continue;
                if (attrColumn == 0) {
                    attrRow = new LinearLayout(a);
                    attrRow.setOrientation(LinearLayout.HORIZONTAL);
                    attrGrid.addView(attrRow, lp(0, 0, 0, 8));
                }
                final int idx = k;
                int val = NativeCareerRepository.param(p, k);
                boolean mod = base != null && idx < base.length() && base.optInt(idx, val) != val;
                attrIdx.add(new int[]{idx});
                attrIn.add(attributeRow(attrRow, GameData.abilityName(idx)
                        + (GameData.isGoalkeeperAttribute(idx) ? " (GK)" : ""), val, mod));
                attrColumn = (attrColumn + 1) % attrColumns;
            }
            LinearLayout abActions = new LinearLayout(a);
            abActions.addView(wideButton("Semua 99", true, () -> { for (EditText e : attrIn) e.setText("99"); }), weight(0));
            abActions.addView(wideButton("Lapangan 99", true, () -> {
                for (int k = 0; k < attrIn.size(); k++) if (!GameData.isGoalkeeperAttribute(attrIdx.get(k)[0])) attrIn.get(k).setText("99");
            }), weight(8));
            abBox.addView(abActions, lp(0, 10, 0, 0));

            // ---------- PESDB
            LinearLayout imp = section(tPes, "IMPOR DARI PESDB");
            EditText impIn = input(imp, "Link pesdb.net (atau teks halaman)", "", false);
            Button impBtn = wideButton("Baca & isi dari pesdb", false, null);
            imp.addView(impBtn, lp(0, 10, 0, 0));
            imp.addView(text("Nama dan ID kartu tidak diubah.", 11, MUTED, false), lp(0, 8, 0, 0));
            impBtn.setOnClickListener(v -> {
                final String raw = impIn.getText().toString().trim();
                if (raw.isEmpty()) { toast(Lang.t("Tempel link pesdb.net dulu")); return; }
                impBtn.setEnabled(false);
                toast(Lang.t("Membaca pesdb…"));
                new Thread(() -> {
                    String html = null, err = null;
                    try {
                        html = PesdbFetcher.looksLikeUrl(raw) ? PesdbFetcher.fetch(raw) : raw;
                    } catch (Exception e) {
                        err = e.getMessage() == null ? "Gagal membaca pesdb (periksa internet)" : e.getMessage();
                    }
                    final String fHtml = html, fErr = err;
                    a.runOnUiThread(() -> {
                        impBtn.setEnabled(true);
                        if (!page.isAttachedToWindow()) return;
                        if (fErr != null) { toast(Lang.t(fErr)); return; }
                        final PesdbPlan pl = PesdbPlan.build(PesdbParser.parse(fHtml),
                                GameData.SKILL_NAMES.keySet(), GameData.PLAY_STYLE_ATTACK.keySet(),
                                GameData.PLAY_STYLE_DEFENCE.keySet(), GameData.NATIONS.keySet());
                        if (!pl.hasData()) { toast(Lang.t("Tidak ada data pemain di sana. Pastikan itu link halaman pemain pesdb.")); return; }
                        new KxDialog(a)
                                .setTitle(Lang.t("Isi dari pesdb?"))
                                .setMessage(pl.summary())
                                .setNegativeButton(Lang.t("Batal"), null)
                                .setPositiveButton(Lang.t("Terapkan"), (d, w) -> {
                                    try {
                                        applyPesdb(pl, p, main, paintFits[0], height, weightIn, ovr, nat, natIds, foot,
                                                style1, style2, ps1, ps2, skills, paintSkills, attrIn, attrIdx);
                                    } catch (Exception e) { toast(msg(e)); return; }
                                    toast(Lang.t("Form terisi. Periksa lalu tekan Simpan."));
                                    final File dir = new File(a.getApplicationContext().getFilesDir(), "photos");
                                    final String pageUrl = fHtml.startsWith("https://") && fHtml.indexOf('\n') > 0
                                            ? fHtml.substring(0, fHtml.indexOf('\n')) : null;
                                    new Thread(() -> {
                                        boolean ok = false;
                                        try { ok = PlayerPhotoFetcher.fetchTo(dir, card, fHtml, pl.r.card, pageUrl); }
                                        catch (Exception ignored) { }
                                        final boolean done = ok;
                                        a.runOnUiThread(() -> {
                                            if (!page.isAttachedToWindow()) return;
                                            if (done) { photo.reload(); toast(Lang.t("Foto kartu dipasang")); }
                                            else toast(Lang.t("Foto tidak ditemukan; siluet tetap dipakai"));
                                        });
                                    }).start();
                                }).show();
                    });
                }).start();
            });

            Runnable doSave = () -> {
                if (!requireVipOffline(NativeVipAccessPolicy.Feature.ADVANCED_PLAYER_EDITOR)) return;
                try {
                    String nm = name.getText().toString().trim();
                    int ageV = num(age, "Umur");
                    if (ageV < GameData.AGE_MIN || ageV > GameData.AGE_MAX_OK)
                        throw new IllegalArgumentException("Umur harus " + GameData.AGE_MIN + "–" + GameData.AGE_MAX_OK);
                    String numRaw = number.getText().toString().trim();
                    Integer requestedNumber = null;
                    if (!numRaw.isEmpty()) {
                        try { requestedNumber = Integer.valueOf(numRaw); }
                        catch (NumberFormatException invalidNumber) {
                            throw new IllegalArgumentException("Nomor punggung harus angka 1–99");
                        }
                        if (requestedNumber < 1 || requestedNumber > 99)
                            throw new IllegalArgumentException("Nomor punggung harus 1–99");
                    }
                    int h = num(height, "Tinggi"), w = num(weightIn, "Berat");
                    if (h < 100 || h > 230) throw new IllegalArgumentException("Tinggi harus 100–230");
                    if (w < 40 || w > 150) throw new IllegalArgumentException("Berat harus 40–150");
                    int ov = num(ovr, "Overall");
                    if (ov < 0 || ov > 150) throw new IllegalArgumentException("Overall harus 0–150");
                    NativeCareerRepository.applyAge(p, ageV);
                    p.put("_nation_id", natIds.get(nat.getSelectedItemPosition()));
                    NativeCareerRepository.setParam(p, 47, h);
                    NativeCareerRepository.setParam(p, 48, w);
                    NativeCareerRepository.setParam(p, 43, foot.getSelectedItemPosition() == 1 ? 1 : 0);
                    p.put("_overall", ov);
                    if (ca != null && pa != null) NativeCareerRepository.applyCaPa(p, num(ca, "CA"), num(pa, "PA"));
                    NativeCareerRepository.applyContract(p, num(wage, "Gaji"), num(until, "Kontrak"));
                    NativeCareerRepository.applyPlayStyles(p, ps1.get(style1.getSelectedItemPosition()), ps2.get(style2.getSelectedItemPosition()));
                    NativeCareerRepository.applySkills(p, skills);
                    for (int k = 0; k < attrIn.size(); k++) {
                        int v = num(attrIn.get(k), GameData.abilityName(attrIdx.get(k)[0]));
                        if (v < NativeCareerRepository.ATTR_MIN || v > NativeCareerRepository.ATTR_MAX)
                            throw new IllegalArgumentException(GameData.abilityName(attrIdx.get(k)[0]) + " harus 0–120");
                        NativeCareerRepository.applyAttribute(p, attrIdx.get(k)[0], v);
                    }
                    p.put("is_lock", lock.isChecked() ? "YES" : "NO");
                    JSONObject appearanceData = p.optJSONObject("_kx_appearance");
                    if (appearanceData == null) appearanceData = new JSONObject();
                    appearanceData.put("kit", appearance[0]);
                    appearanceData.put("boots", appearance[1]);
                    appearanceData.put("hair", appearance[2]);
                    appearanceData.put("tattoo", appearance[3]);
                    appearanceData.put("sleeve", appearance[4]);
                    appearanceData.put("socks", appearance[6]);
                    appearanceData.put("socks_id", appearance[6]);
                    appearanceData.put("movement_style", appearance[7]);
                    // Keep aliases used by the repository API so either reader can restore the same profile.
                    appearanceData.put("kit_id", appearance[0]);
                    appearanceData.put("boot_id", appearance[1]);
                    appearanceData.put("hair_id", appearance[2]);
                    appearanceData.put("has_tattoos", !"none".equals(appearance[3]));
                    appearanceData.put("tattoo_id", appearance[3]);
                    org.json.JSONArray accessoryIds = new org.json.JSONArray();
                    if (!"none".equals(appearance[5])) accessoryIds.put(appearance[5]);
                    appearanceData.put("accessories", accessoryIds);
                    appearanceData.put("accessory", appearance[5]);
                    appearanceData.put("schema", Math.max(3, appearanceData.optInt("schema", 1)));
                    p.put("_kx_appearance", appearanceData);
                    boolean nameChanged = !nm.isEmpty() && !nm.equals(originalName);
                    if (nameChanged) {
                        if (nm.length() > 64) throw new IllegalArgumentException("Nama maksimal 64 karakter");
                        JSONObject rec = r.worldRecord(card);
                        if (rec != null && rec.has("name")) { rec.put("name", nm); r.commitMeta(r.worldKeyOf(card)); }
                        else p.put("name", nm);
                    }
                    NativeCareerRepository rr = repo();
                    if (!p.toString().equals(originalJson)) rr.writePlayer(index, p);
                    String swapped = null;
                    if (requestedNumber != null && requestedNumber != originalNumber)
                        swapped = rr.setUniformNumber(index, requestedNumber);
                    rr.syncWorld(index);
                    toast(swapped == null ? Lang.t("Pemain disimpan")
                            : Lang.t("Pemain disimpan") + " · " + Lang.t("nomor ditukar dengan") + " " + swapped);
                    closeEditor();
                } catch (Exception e) {
                    toast(Lang.t("Gagal menyimpan: ") + msg(e));
                }
            };
            save.setOnClickListener(v -> doSave.run());
            cancel.setOnClickListener(v -> closeEditor());
            attachStickyBar(page, bar);
        } catch (Exception e) {
            toast(Lang.t("Editor pemain tidak dapat dibuka: ") + msg(e));
        }
    }

    /** Bilah aksi menempel di dasar layar (di atas konten yang bisa digulir). Bila induk bukan FrameLayout, ditaruh di akhir halaman. */
    private void attachStickyBar(LinearLayout page, LinearLayout bar) {
        View scroll = page.getParent() instanceof View ? (View) page.getParent() : null;
        if (scroll == null || !(scroll.getParent() instanceof FrameLayout)) {
            page.addView(bar, lp(0, 12, 0, 0));
            return;
        }
        FrameLayout host = (FrameLayout) scroll.getParent();
        LinearLayout wrap = new LinearLayout(a);
        wrap.setOrientation(LinearLayout.VERTICAL);
        // Kanan diberi ruang untuk tombol musik melayang (54dp) supaya tidak menutupi Simpan.
        wrap.setPadding(dp(16), dp(18), dp(80), dp(12));
        page.setPadding(page.getPaddingLeft(), page.getPaddingTop(), page.getPaddingRight(), Math.max(page.getPaddingBottom(), dp(104)));
        int clear = BG & 0x00FFFFFF;
        wrap.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{clear, BG, BG}));
        wrap.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        FrameLayout.LayoutParams fl = new FrameLayout.LayoutParams(-1, -2);
        fl.gravity = Gravity.BOTTOM;
        host.addView(wrap, fl);
    }

    private int currentSquadNumber(NativeCareerRepository r, String card, JSONObject p) {
        try {
            NativeCareerRepository.SquadView sv = r.squad();
            for (int k = 0; k < sv.list.length(); k++)
                if (card.equals(sv.cardOf(k))) return sv.list.getJSONObject(k).optInt("uniform_number", 0);
        } catch (Exception ignored) { }
        return p.optInt("uniform_number", 0);
    }

    private EditText attributeRow(LinearLayout parent, String label, int value, boolean modified) {
        // Compact two-level attribute tile: identity/value above, full-width slider below.
        // The EditText remains the source consumed by the existing save/PESDB flow.
        LinearLayout tile = new LinearLayout(a);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setPadding(dp(7), dp(7), dp(7), dp(5));
        GradientDrawable tileBg = new GradientDrawable();
        tileBg.setColor(mix(mix(PANEL, BG, 0.43f), BG, 0.22f));
        tileBg.setCornerRadius(dp(4));
        tileBg.setStroke(dp(1), mix(TEXT, BG, 0.84f));
        tile.setBackground(tileBg);

        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView l = text(label + (modified ? " •" : ""), 11,
                modified ? ACCENT : TEXT, true);
        head.addView(l, new LinearLayout.LayoutParams(0, -2, 1f));

        EditText in = new EditText(a);
        in.setInputType(InputType.TYPE_CLASS_NUMBER);
        in.setSingleLine(true);
        in.setText(String.valueOf(value));
        styleInput(in);
        in.setMinHeight(dp(36));
        in.setMinimumHeight(dp(36));
        in.setPadding(dp(3), dp(2), dp(3), dp(2));
        in.setGravity(Gravity.CENTER);
        in.setTextSize(14);
        in.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        GradientDrawable valueBg = new GradientDrawable();
        valueBg.setColor(mix(ACCENT, BG, 0.82f));
        valueBg.setCornerRadius(dp(4));
        valueBg.setStroke(dp(1), mix(ACCENT, BG, 0.35f));
        in.setBackground(valueBg);
        head.addView(in, new LinearLayout.LayoutParams(dp(48), dp(36)));
        tile.addView(head, new LinearLayout.LayoutParams(-1, -2));

        SeekBar bar = new SeekBar(a);
        bar.setMax(NativeCareerRepository.ATTR_MAX);
        bar.setProgress(Math.max(0, Math.min(NativeCareerRepository.ATTR_MAX, value)));
        bar.setProgressTintList(ColorStateList.valueOf(ACCENT));
        bar.setThumbTintList(ColorStateList.valueOf(ACCENT));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(mix(TEXT, BG, 0.18f)));
        tile.addView(bar, new LinearLayout.LayoutParams(-1, dp(30)));

        final boolean[] sync = {false};
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (fromUser && !sync[0]) {
                    sync[0] = true;
                    in.setText(String.valueOf(progress));
                    sync[0] = false;
                }
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        in.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                if (sync[0]) return;
                try {
                    int parsed = Integer.parseInt(s.toString().trim());
                    sync[0] = true;
                    bar.setProgress(Math.max(0, Math.min(NativeCareerRepository.ATTR_MAX, parsed)));
                } catch (NumberFormatException ignored) { }
                finally { sync[0] = false; }
            }
        });
        LinearLayout.LayoutParams tileLp = weight(0);
        tileLp.width = 0;
        tileLp.height = -2;
        tileLp.leftMargin = dp(4);
        tileLp.rightMargin = dp(4);
        parent.addView(tile, tileLp);
        return in;
    }

    /** Entry point untuk halaman database pemain pada kerangka utama KeeyX. */
    public void showPesdbSyncDialog() {
        if (!requireOfflineCareer()) return;
        try {
            if (!repo().freshCareer()) {
                toast("Sinkron PESDB hanya tersedia sebelum karier dimainkan atau diedit.");
                return;
            }
            pesdbSyncDialog();
        } catch (Exception e) {
            toast("Sinkron PESDB tidak dapat dibuka: " + msg(e));
        }
    }

    /** Sinkron skuad klubmu dengan pemain asli dari pesdb.net (hanya karier yang belum main / belum diedit). */
    private void pesdbSyncDialog() {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(4), dp(20), 0);
        box.addView(text(Lang.t("1. Buka pesdb, isi filter Club dengan klubmu, lalu salin link halamannya.\n2. Tempel di sini, tekan Sinkron."), 12, MUTED, false));
        Button open = wideButton("Buka pesdb.net", true, () -> {
            try { a.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse("https://pesdb.net/efootball/players/"))); }
            catch (RuntimeException e) { toast(Lang.t("Browser tidak tersedia")); }
        });
        box.addView(open, lp(0, 10, 0, 6));
        final EditText link = new EditText(a);
        link.setSingleLine(true);
        link.setHint("https://pesdb.net/efootball/players/?…");
        styleInput(link);
        box.addView(link, lp(0, 4, 0, 0));
        new KxDialog(a).setTitle(Lang.t("Sinkron pemain asli")).setView(box)
                .setNegativeButton(Lang.t("Batal"), null)
                .setPositiveButton(Lang.t("Sinkron"), (d, w) -> runPesdbSync(link.getText().toString().trim()))
                .show();
    }

    private void runPesdbSync(String raw) {
        if (!PesdbFetcher.looksLikeUrl(raw)) { toast(Lang.t("Tempel link daftar pemain pesdb.net dulu")); return; }
        final NativeCareerRepository r;
        try { r = repo(); } catch (Exception e) { toast(msg(e)); return; }
        final int n = r.playerCount();
        final TextView status = text(Lang.t("Membaca pesdb…"), 13, TEXT, false);
        status.setPadding(dp(20), dp(8), dp(20), dp(8));
        final android.app.AlertDialog prog = new KxDialog(a).setTitle(Lang.t("Sinkron pemain asli")).setView(status)
                .setCancelable(false).show();
        new Thread(() -> {
            List<KxPesdbSync.Pick> picks = null;
            String err = null;
            try {
                picks = KxPesdbSync.collect(raw, n, u -> { Thread.sleep(250); return PesdbFetcher.fetch(u); },
                        (done, total, name) -> a.runOnUiThread(() -> status.setText(Lang.t("Membaca pemain") + " " + done + "/" + total + "\n" + PlayerNames.formatDisplayName(name))),
                        GameData.SKILL_NAMES.keySet(), GameData.PLAY_STYLE_ATTACK.keySet(),
                        GameData.PLAY_STYLE_DEFENCE.keySet(), GameData.NATIONS.keySet());
            } catch (Exception e) { err = e.getMessage() == null ? "Gagal membaca pesdb (periksa internet)" : e.getMessage(); }
            final List<KxPesdbSync.Pick> fp = picks;
            final String fe = err;
            a.runOnUiThread(() -> {
                try { prog.dismiss(); } catch (RuntimeException ignored) { }
                if (fe != null) { toast(Lang.t(fe)); return; }
                if (fp == null || fp.isEmpty()) { toast(Lang.t("Tidak ada pemain yang terbaca dari link itu.")); return; }
                try { confirmPesdbSync(r, fp); } catch (Exception e) { toast(msg(e)); }
            });
        }, "keeyx-pesdb-sync").start();
    }

    private void confirmPesdbSync(NativeCareerRepository r, List<KxPesdbSync.Pick> picks) throws JSONException {
        new KxDialog(a).setTitle(Lang.t("Pembaruan pemain"))
                .setMessage(Lang.t("Pilih Update ID yang sama agar data pemain yang sudah terhubung diperbarui pada record dan ID internal yang sama. Opsi penggantian skuad tetap tersedia terpisah."))
                .setNegativeButton(Lang.t("Batal"), null)
                .setNeutralButton(Lang.t("Ganti skuad"), (d, w) -> {
                    try { confirmPesdbSquadReplace(r, picks); } catch (Exception e) { toast(msg(e)); }
                })
                .setPositiveButton(Lang.t("Update ID sama"), (d, w) -> {
                    try { confirmPesdbExistingIds(r, picks); } catch (Exception e) { toast(msg(e)); }
                }).show();
    }

    /** Update hanya record yang sudah memiliki _pesdb_card_id sama; ID internal gameplayer tidak berubah. */
    private void confirmPesdbExistingIds(NativeCareerRepository r, List<KxPesdbSync.Pick> picks) throws JSONException {
        int n = r.playerCount();
        List<String> existingIds = new ArrayList<>();
        List<String> incomingIds = new ArrayList<>();
        for (int i = 0; i < n; i++) existingIds.add(r.pesdbCardId(i));
        for (KxPesdbSync.Pick pick : picks) incomingIds.add(pick.plan.r.card);
        final int[] matched = KxPesdbSync.matchExistingIds(existingIds, incomingIds);
        List<Integer> indexes = new ArrayList<>();
        List<JSONObject> staged = new ArrayList<>();
        List<String> preview = new ArrayList<>();
        for (int i = 0; i < matched.length; i++) {
            if (matched[i] < 0) continue;
            JSONObject player = r.player(i);
            JSONObject next = new JSONObject(player.toString());
            KxPesdbSync.apply(next, r.cardAt(i), picks.get(matched[i]), true);
            indexes.add(i);
            staged.add(next);
            preview.add(PlayerNames.formatDisplayName(player.optString("name", "?")) + " → " + PlayerNames.formatDisplayName(picks.get(matched[i]).plan.r.name)
                    + " · ID " + existingIds.get(i));
        }
        final int count = indexes.size();
        if (count == 0) {
            toast(Lang.t("Tidak ada ID PESDB yang sama. Tidak ada pemain yang diubah; gunakan Ganti skuad hanya jika memang ingin mengganti pemain."));
            return;
        }
        new KxDialog(a).setTitle(Lang.t("Update") + " " + count + " " + Lang.t("pemain"))
                .setMessage(KxPesdbSync.preview(preview) + "\n\n" + Lang.t("Record pemain dan ID internal dipertahankan. Data PESDB terbaru menimpa data yang bersesuaian."))
                .setNegativeButton(Lang.t("Batal"), null)
                .setPositiveButton(Lang.t("Update"), (d, w) -> {
                    try {
                        java.util.Map<Integer, JSONObject> transaction = new java.util.LinkedHashMap<>();
                        java.util.Map<Integer, String> expectedPesdbIds = new java.util.LinkedHashMap<>();
                        for (int k = 0; k < indexes.size(); k++) {
                            int index = indexes.get(k);
                            transaction.put(index, staged.get(k));
                            expectedPesdbIds.put(index, existingIds.get(index));
                        }
                        r.writePlayersSyncedAtomically(transaction, expectedPesdbIds);
                        toast(count + " " + Lang.t("pemain diperbarui berdasarkan ID yang sama"));
                        showPlayers();
                    } catch (Exception e) { toast(Lang.t("Gagal update: ") + msg(e)); }
                }).show();
    }

    private void confirmPesdbSquadReplace(NativeCareerRepository r, List<KxPesdbSync.Pick> picks) throws JSONException {
        int n = r.playerCount();
        // slot skuad urut dari yang terkuat, supaya pemain asli terbaik menggantikan pemain terkuat
        Integer[] idx = new Integer[n];
        for (int i = 0; i < n; i++) idx[i] = i;
        final JSONObject[] views = new JSONObject[n];
        for (int i = 0; i < n; i++) views[i] = r.playerView(i);
        java.util.Arrays.sort(idx, (x, y) -> views[y].optInt("_overall", 0) - views[x].optInt("_overall", 0));
        int[] slots = new int[n];
        for (int k = 0; k < n; k++) slots[k] = NativeCareerRepository.param(views[idx[k]], 0);
        final int[] m = KxPesdbSync.match(slots, picks);
        List<String> lines = new ArrayList<>();
        int count = 0;
        for (int k = 0; k < n; k++) {
            if (m[k] < 0) continue;
            count++;
            lines.add(PlayerNames.formatDisplayName(views[idx[k]].optString("name", "?")) + " → " + PlayerNames.formatDisplayName(picks.get(m[k]).plan.r.name));
        }
        final int total = count;
        if (total == 0) {
            toast(Lang.t("Tidak ada pemain dengan posisi yang cocok untuk disinkronkan."));
            return;
        }
        new KxDialog(a).setTitle(Lang.t("Ganti") + " " + total + " " + Lang.t("pemain?"))
                .setMessage(KxPesdbSync.preview(lines) + "\n\n" + Lang.t("Umur dan nomor punggung tetap. Pemain yang tidak ada padanannya dibiarkan."))
                .setNegativeButton(Lang.t("Batal"), null)
                .setPositiveButton(Lang.t("Terapkan"), (d, w) -> {
                    try {
                        // Siapkan seluruh hasil terlebih dahulu. Jika satu record PESDB tidak valid,
                        // tidak ada pemain yang telanjur ditulis sebagian ke save.
                        List<Integer> stagedIndexes = new ArrayList<>();
                        List<JSONObject> stagedPlayers = new ArrayList<>();
                        for (int k = 0; k < n; k++) {
                            if (m[k] < 0) continue;
                            int i = idx[k];
                            JSONObject staged = r.player(i);
                            KxPesdbSync.apply(staged, r.cardAt(i), picks.get(m[k]));
                            stagedIndexes.add(i);
                            stagedPlayers.add(staged);
                        }
                        // Commit dilakukan setelah semua data sumber lolos proses apply.
                        for (int k = 0; k < stagedIndexes.size(); k++) {
                            int i = stagedIndexes.get(k);
                            r.writePlayerSynced(i, stagedPlayers.get(k));
                            r.syncWorld(i);
                        }
                        toast(total + " " + Lang.t("pemain disinkronkan"));
                        showPlayers();
                    } catch (Exception e) { toast(Lang.t("Gagal sinkron: ") + msg(e)); }
                }).show();
    }

    /** Terapkan hasil pesdb ke data pemain dan kolom form. ID kartu & nama di save tidak disentuh. */
    private void applyPesdb(PesdbPlan pl, JSONObject p, Pick main, Runnable repaintFits,
                            EditText height, EditText weightIn, EditText ovr, Pick nat, List<Integer> natIds,
                            Pick foot, Pick style1, Pick style2, List<Integer> ps1, List<Integer> ps2,
                            List<String> skills, Runnable paintSkills, List<EditText> attrIn, List<int[]> attrIdx)
            throws JSONException {
        PesdbParser.Result r = pl.r;
        if (r.pos != null) {
            NativeCareerRepository.applyMainPosition(p, r.pos);
            main.setSelection(r.pos);
        }
        if (pl.fits != null) {
            for (Map.Entry<String, Integer> e : pl.fits.entrySet()) {
                try { NativeCareerRepository.applyPositionFit(p, e.getKey(), e.getValue()); } catch (Exception ignored) { }
            }
        }
        repaintFits.run();
        if (pl.height != null) height.setText(String.valueOf(pl.height));
        if (pl.weight != null) weightIn.setText(String.valueOf(pl.weight));
        if (r.ovr != null) ovr.setText(String.valueOf(r.ovr));
        if (pl.natId != null) { int k = natIds.indexOf(pl.natId); if (k >= 0) nat.setSelection(k); }
        if (r.foot != null) foot.setSelection(r.foot == 1 ? 1 : 0);
        if (pl.attackStyle != null) { int k = ps1.indexOf(pl.attackStyle); if (k >= 0) style1.setSelection(k); }
        if (pl.defenceStyle != null) { int k = ps2.indexOf(pl.defenceStyle); if (k >= 0) style2.setSelection(k); }
        if (!pl.skills.isEmpty()) { skills.clear(); skills.addAll(pl.skills); paintSkills.run(); }
        for (Map.Entry<Integer, Integer> e : r.attrs.entrySet()) {
            for (int k = 0; k < attrIdx.size(); k++) {
                if (attrIdx.get(k)[0] == e.getKey()) { attrIn.get(k).setText(String.valueOf(e.getValue())); break; }
            }
        }
    }

    private void pickSkills(List<String> skills, Runnable after) {
        List<String> keys = new ArrayList<>();
        for (String k : GameData.SKILL_NAMES.keySet()) if (!GameData.SKILL_ALIASES.containsKey(k)) keys.add(k);
        for (String s : skills) if (!keys.contains(s)) keys.add(s);
        String[] labels = new String[keys.size()];
        boolean[] checked = new boolean[keys.size()];
        for (int k = 0; k < keys.size(); k++) { labels[k] = GameData.skillName(keys.get(k)); checked[k] = skills.contains(keys.get(k)); }
        new KxDialog(a)
                .setTitle("Pilih skill")
                .setMultiChoiceItems(labels, checked, (d, which, isChecked) -> checked[which] = isChecked)
                .setNegativeButton("Batal", null)
                .setPositiveButton("Terapkan", (d, w) -> {
                    List<String> keep = new ArrayList<>();
                    for (String s : skills) { int k = keys.indexOf(s); if (k >= 0 && checked[k]) keep.add(s); }
                    for (int k = 0; k < keys.size(); k++) if (checked[k] && !keep.contains(keys.get(k))) keep.add(keys.get(k));
                    skills.clear();
                    skills.addAll(keep);
                    after.run();
                }).show();
    }

    private static int playStyle(JSONObject p, int k) {
        JSONArray a = p.optJSONArray("play_style");
        return a == null ? 0 : a.optInt(k, 0);
    }

    private static String psName(boolean attack, int id) {
        String n = (attack ? GameData.PLAY_STYLE_ATTACK : GameData.PLAY_STYLE_DEFENCE).get(id);
        return n == null ? "ID " + id : n;
    }

    private static String[] names(List<Integer> ids, boolean attack) {
        String[] out = new String[ids.size()];
        for (int k = 0; k < ids.size(); k++) out[k] = psName(attack, ids.get(k));
        return out;
    }

    // =================================================================== LAPANGAN XI

    public void showPitch() {
        if (!requireSave()) return;
        palette();
        try {
            NativeCareerRepository r = repo();
            NativeCareerRepository.SquadView sv = r.squad();
            LinearLayout page = page("LAPANGAN XI", "Ketuk pemain, lalu ketuk pemain lain untuk menukar posisi");
            back = null;
            java.util.HashMap<String, Integer> idxOf = new java.util.HashMap<>();
            for (int i = 0; i < r.playerCount(); i++) idxOf.put(r.cardAt(i), i);
            String captainCard = sv.captain >= 0 ? sv.cardOf(sv.captain) : null;

            PitchView.Token[] tokens = new PitchView.Token[11];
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
                if (i == null) { t.empty = true; }
                else {
                    String nm = PlayerNames.formatDisplayName(r.displayName(i));
                    String[] parts = nm.trim().split("\\s+");
                    t.name = parts[parts.length - 1];
                    t.rating = r.player(i).optInt("_overall", 0);
                    StringBuilder ini = new StringBuilder();
                    for (String w : parts) if (!w.isEmpty() && ini.length() < 2) ini.append(Character.toUpperCase(w.charAt(0)));
                    t.initials = ini.length() == 0 ? "?" : ini.toString();
                    t.captain = c.equals(captainCard);
                    t.injured = r.isInjured(c);
                    t.selected = c.equals(pitchSelected);
                }
                tokens[s] = t;
            }
            PitchView pitch = new PitchView(a);
            pitch.setAccent(ACCENT);
            pitch.setPlayerScale(benchPhotoWidthDp / 44f);
            JSONObject clubSummary = r.summary();
            long pitchClubId = clubSummary.optLong("team", -1L);
            String pitchClubName = clubSummary.optString("team_name", "Klub");
            pitch.setClubCrest(null, pitchClubName);
            if (pitchClubId > 0) {
                ClubCrests.get(a).fetch(pitchClubId, pitchClubName, bitmap -> {
                    pitch.setClubCrest(bitmap, pitchClubName);
                });
            }
            // Reuse the same photo pipeline as the bench cards; updates redraw the pitch only.
            List<PlayerPhotoView> pitchPhotoLoaders = new ArrayList<>();
            for (int slot = 0; slot < 11; slot++) {
                int k = sv.listIndexOfSlot(slot);
                if (k < 0) continue;
                String cardId = sv.cardOf(k);
                Integer playerIndex = idxOf.get(cardId);
                if (playerIndex == null) continue;
                JSONObject playerData = r.player(playerIndex);
                PlayerPhotoView loader = new PlayerPhotoView(a);
                loader.setPlayer(r.displayName(playerIndex), tokens[slot].role);
                loader.setCard(cardId);
                loader.setPesdbCard(playerData.optString("_pesdb_card_id", ""));
                final int photoSlot = slot;
                loader.setPhotoChangedListener(() -> {
                    tokens[photoSlot].portrait = loader.getPhotoBitmap();
                    pitch.invalidate();
                });
                tokens[slot].portrait = loader.getPhotoBitmap();
                pitchPhotoLoaders.add(loader);
            }
            pitch.setTokens(tokens);
            // Geser satu pemain secara individual; slot kiper tetap terkunci.
            pitch.setDraggable(pitchEditMode == 1, true);
            pitch.setListener(new PitchView.Listener() {
                @Override public void onSlotMoved(int slot, float left, float bottom) {
                    if (slot == 0) return;
                    try {
                        JSONObject oldPoint = sv.formation.optJSONObject(slot);
                        if (oldPoint == null) throw new JSONException("Titik formasi tidak tersedia");
                        int oldX = oldPoint.optInt("position_x", 0);
                        int oldY = oldPoint.optInt("position_y", 50);
                        int newX = NativeCareerRepository.clamp(Math.round((bottom - 6.5f) / 1.85f), 0, 50);
                        int newY = NativeCareerRepository.clamp(Math.round((left - 1.1f) / 0.93f), 0, 100);
                        if (newX == oldX && newY == oldY) return;
                        // Halaman lapangan memakai preset aktif standar dan titik ofensif.
                        r.setFormationPoint(0, false, slot, newX, newY);
                        toast("Posisi " + tokens[slot].role + " diperbarui");
                        showPitch();
                    } catch (Exception e) {
                        toast("Posisi gagal disimpan: " + msg(e));
                        showPitch();
                    }
                }
                @Override public void onSlotTapped(int slot) {
                    if (pitchEditMode == 1) {
                        toast("Mode Atur Posisi aktif — geser pemain ke lokasi baru.");
                        return;
                    }
                    try {
                        int k = sv.listIndexOfSlot(slot);
                        String c = k < 0 ? null : sv.cardOf(k);
                        if (pitchSelected == null) {
                            if (c == null) { toast("Pilih pemain dulu, lalu ketuk slot kosong"); return; }
                            pitchSelected = c;
                        } else if (c != null && c.equals(pitchSelected)) {
                            pitchSelected = null;
                        } else {
                            String err = c == null ? r.placePlayer(pitchSelected, slot) : r.swapPlayers(pitchSelected, c);
                            pitchSelected = null;
                            if (err != null) toast(err); else toast("Susunan diperbarui");
                        }
                        showPitch();
                    } catch (Exception e) { toast(msg(e)); }
                }
                @Override public void onSlotLongPressed(int slot) {
                    try {
                        int k = sv.listIndexOfSlot(slot);
                        String c = k < 0 ? null : sv.cardOf(k);
                        if (c == null) return;
                        r.setCaptainCard(c);
                        toast("Kapten: " + r.displayName(idxOf.get(c)));
                        showPitch();
                    } catch (Exception e) { toast(msg(e)); }
                }
            });
            // Tombol mode diletakkan di sudut kanan bawah papan; satu mode aktif pada satu waktu.
            FrameLayout pitchFrame = new FrameLayout(a);
            pitchFrame.addView(pitch, new FrameLayout.LayoutParams(-1, -2));
            LinearLayout modeBar = new LinearLayout(a);
            modeBar.setOrientation(LinearLayout.HORIZONTAL);
            modeBar.setGravity(Gravity.CENTER_VERTICAL);
            modeBar.setPadding(dp(4), dp(4), dp(4), dp(4));
            GradientDrawable modeBg = new GradientDrawable();
            modeBg.setColor(PANEL);
            modeBg.setCornerRadius(dp(4));
            modeBg.setStroke(dp(1), LINE);
            modeBar.setBackground(modeBg);
            TextView swapMode = pitchModeButton("GANTI", pitchEditMode == 0);
            TextView positionMode = pitchModeButton("ATUR POSISI", pitchEditMode == 1);
            swapMode.setOnClickListener(v -> { pitchEditMode = 0; showPitch(); });
            positionMode.setOnClickListener(v -> { pitchEditMode = 1; showPitch(); });
            modeBar.addView(swapMode, new LinearLayout.LayoutParams(-2, dp(34)));
            modeBar.addView(positionMode, new LinearLayout.LayoutParams(-2, dp(34)));
            FrameLayout.LayoutParams modeLp = new FrameLayout.LayoutParams(-2, -2, Gravity.RIGHT | Gravity.BOTTOM);
            modeLp.setMargins(0, 0, dp(12), dp(12));
            pitchFrame.addView(modeBar, modeLp);
            page.addView(pitchFrame, lp(0, 0, 0, 8));
            page.addView(text(pitchEditMode == 1
                    ? "ATUR POSISI aktif · geser pemain di lapangan. Slot kiper terkunci."
                    : "GANTI aktif · pilih pemain cadangan, lalu ketuk pemain di lapangan untuk menukar.", 11, MUTED, false), lp(0, 0, 0, 12));

            LinearLayout bench = section(page, "CADANGAN & RESERVE");
            List<Integer> others = new ArrayList<>();
            java.util.HashSet<String> starters = new java.util.HashSet<>();
            for (int s = 0; s < 11; s++) { int k = sv.listIndexOfSlot(s); if (k >= 0) starters.add(sv.cardOf(k)); }
            for (int i = 0; i < r.playerCount(); i++) if (!starters.contains(r.cardAt(i))) others.add(i);
            Collections.sort(others, (x, y) -> {
                try { return Integer.compare(slotRank(sv, r.cardAt(x)), slotRank(sv, r.cardAt(y))); }
                catch (JSONException e) { return 0; }
            });
            // Pengaturan ukuran foto cadangan: langsung memperbarui seluruh kartu tanpa reload layar.
            LinearLayout photoSizePanel = new LinearLayout(a);
            photoSizePanel.setOrientation(LinearLayout.VERTICAL);
            photoSizePanel.setPadding(dp(10), dp(8), dp(10), dp(8));
            photoSizePanel.setBackground(kx.card(PANEL, 12));
            LinearLayout photoSizeHead = new LinearLayout(a);
            photoSizeHead.setGravity(Gravity.CENTER_VERTICAL);
            photoSizeHead.addView(text("Ukuran foto pemain · lapangan & cadangan", 12, TEXT, true),
                    new LinearLayout.LayoutParams(0, -2, 1f));
            TextView photoSizeValue = text(benchPhotoWidthDp + " dp", 12, ACCENT, true);
            photoSizeHead.addView(photoSizeValue);
            photoSizePanel.addView(photoSizeHead);
            SeekBar photoSize = new SeekBar(a);
            photoSize.setMax(48);
            photoSize.setProgress(Math.max(0, Math.min(48, benchPhotoWidthDp - 32)));
            photoSize.setContentDescription("Atur ukuran semua foto pemain di lapangan dan cadangan");
            photoSizePanel.addView(photoSize, lp(0, 2, 0, 0));
            page.addView(photoSizePanel, lp(0, 0, 0, 8));
            List<PlayerPhotoView> benchPortraits = new ArrayList<>();
            photoSize.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    benchPhotoWidthDp = 32 + progress;
                    int w = dp(benchPhotoWidthDp);
                    int h = dp(Math.round(benchPhotoWidthDp * 56f / 44f));
                    photoSizeValue.setText(benchPhotoWidthDp + " dp");
                    pitch.setPlayerScale(benchPhotoWidthDp / 44f);
                    for (PlayerPhotoView view : benchPortraits) {
                        android.view.ViewGroup.LayoutParams params = view.getLayoutParams();
                        if (params != null) {
                            params.width = w;
                            params.height = h;
                            view.setLayoutParams(params);
                        }
                    }
                }
                @Override public void onStartTrackingTouch(SeekBar seekBar) {}
                @Override public void onStopTrackingTouch(SeekBar seekBar) {}
            });
            for (int i : others) {
                String c = r.cardAt(i);
                JSONObject p = r.player(i);
                int slot = slotRank(sv, c);
                String where = slot >= 11 && slot < 24 ? "Cadangan " + (slot - 10) : "Reserve";
                LinearLayout row = new LinearLayout(a);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(10), dp(8), dp(10), dp(8));
                String pos = GameData.positionName(NativeCareerRepository.param(p, 0));
                PlayerPhotoView portrait = new PlayerPhotoView(a);
                portrait.setPlayer(r.displayName(i), pos);
                portrait.setCard(c);
                portrait.setPesdbCard(p.optString("_pesdb_card_id", ""));
                row.addView(portrait, new LinearLayout.LayoutParams(dp(benchPhotoWidthDp),
                        dp(Math.round(benchPhotoWidthDp * 56f / 44f))));
                benchPortraits.add(portrait);
                LinearLayout info = new LinearLayout(a);
                info.setOrientation(LinearLayout.VERTICAL);
                info.setPadding(dp(10), 0, dp(6), 0);
                TextView nm = text(r.displayName(i) + (r.isInjured(c) ? " ⚠" : ""), 14,
                        c.equals(pitchSelected) ? ACCENT : TEXT, true);
                nm.setMaxLines(1);
                nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
                info.addView(nm);
                LinearLayout meta = new LinearLayout(a);
                meta.setGravity(Gravity.CENTER_VERTICAL);
                TextView chip = text(pos, 10.5f, 0xFF0B1320, true);
                GradientDrawable g = new GradientDrawable();
                g.setColor(GameData.roleColor(pos));
                g.setCornerRadius(dp(8));
                chip.setBackground(g);
                chip.setPadding(dp(6), dp(2), dp(6), dp(2));
                meta.addView(chip);
                meta.addView(text("  " + where + "  ·  OVR " + p.optInt("_overall", 0), 11, MUTED, false));
                info.addView(meta, lp(0, 5, 0, 0));
                row.addView(info, new LinearLayout.LayoutParams(0, -2, 1f));
                TextView action = text(c.equals(pitchSelected) ? "✓" : "PILIH", 11,
                        c.equals(pitchSelected) ? ACCENT : MUTED, true);
                action.setGravity(Gravity.CENTER);
                action.setPadding(dp(8), dp(8), dp(4), dp(8));
                row.addView(action);
                GradientDrawable sel = new GradientDrawable();
                sel.setColor(c.equals(pitchSelected) ? mix(ACCENT, PANEL, 0.16f) : PANEL);
                sel.setStroke(dp(1), c.equals(pitchSelected) ? ACCENT : LINE);
                sel.setCornerRadius(dp(5));
                row.setBackground(sel);
                row.setOnClickListener(v -> {
                    if (pitchEditMode != 0) { toast("Pilih mode GANTI untuk memilih pemain cadangan."); return; }
                    pitchSelected = c.equals(pitchSelected) ? null : c;
                    showPitch();
                });
                bench.addView(row, lp(0, 0, 0, 7));
            }
            page.addView(wideButton("Skuad & formasi lengkap (slot, titik formasi)", true, () -> host.openModule("squad")), lp(0, 4, 0, 0));
        } catch (Exception e) {
            toast("Lapangan tidak bisa dibuka: " + msg(e));
        }
    }

    private TextView pitchModeButton(String label, boolean active) {
        TextView button = text(label, 10.5f, active ? ThemeManager.onColor(ACCENT) : TEXT, true);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(10), 0, dp(10), 0);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(active ? ACCENT : PANEL);
        bg.setCornerRadius(dp(7));
        if (!active) bg.setStroke(dp(1), LINE);
        button.setBackground(bg);
        return button;
    }

    private static int slotRank(NativeCareerRepository.SquadView sv, String card) throws JSONException {
        for (int k = 0; k < sv.list.length(); k++) if (card.equals(sv.cardOf(k))) return sv.slotOf(k);
        return 9999;
    }

    // =================================================================== DANA

    public void showMoney() {
        if (!requireVipOffline(NativeVipAccessPolicy.Feature.ADVANCED_CLUB_EDITOR)) return;
        palette();
        try {
            NativeCareerRepository r = repo();
            LinearLayout page = page("DANA", "Dana klub dan saldo pelatih");
            back = null;
            LinearLayout b = card();
            b.addView(header("DANA KLUB"));
            b.addView(stat("Budget saat ini", "€" + nf(r.budget())));
            EditText bNew = input(b, "Nilai baru (€)", plain(r.budget()), true);
            b.addView(wideButton("Terapkan", false, () -> {
                if (!requireVipOffline(NativeVipAccessPolicy.Feature.ADVANCED_CLUB_EDITOR)) return;
                try { repo().setBudget(Double.parseDouble(bNew.getText().toString().trim())); toast("Budget diubah"); showMoney(); }
                catch (Exception e) { toast("Gagal: " + msg(e)); }
            }), lp(0, 8, 0, 8));
            String[] lbl = {"+100 jt", "+1 M", "+10 M", "−100 jt"};
            double[] val = {1e8, 1e9, 1e10, -1e8};
            android.util.DisplayMetrics quickMetrics = a.getResources().getDisplayMetrics();
            int quickWidthDp = Math.round(quickMetrics.widthPixels / Math.max(0.1f, quickMetrics.density));
            int quickColumns = quickWidthDp >= 420 ? 4 : 2;
            LinearLayout quick = new LinearLayout(a);
            quick.setOrientation(LinearLayout.VERTICAL);
            LinearLayout quickRow = null;
            for (int k = 0; k < lbl.length; k++) {
                if (k % quickColumns == 0) {
                    quickRow = new LinearLayout(a);
                    quickRow.setOrientation(LinearLayout.HORIZONTAL);
                    quick.addView(quickRow, lp(0, 0, 0, k == 0 ? 0 : 6));
                }
                final double v = val[k];
                LinearLayout.LayoutParams actionLp = weight(k % quickColumns == 0 ? 0 : 6);
                actionLp.height = dp(42);
                quickRow.addView(smallButton(lbl[k], () -> {
                    if (!requireVipOffline(NativeVipAccessPolicy.Feature.ADVANCED_CLUB_EDITOR)) return;
                    try { repo().addBudget(v); showMoney(); } catch (Exception e) { toast(msg(e)); }
                }), actionLp);
            }
            b.addView(quick);

            LinearLayout w = card();
            w.addView(header("SALDO PELATIH"));
            w.addView(stat("Saldo saat ini", "€" + nf(r.walletBalance())));
            EditText wNew = input(w, "Saldo (€)", plain(r.walletBalance()), true);
            w.addView(wideButton("Terapkan", false, () -> {
                if (!requireVipOffline(NativeVipAccessPolicy.Feature.ADVANCED_CLUB_EDITOR)) return;
                try { repo().setWalletBalance(Double.parseDouble(wNew.getText().toString().trim())); toast("Saldo pelatih diubah"); showMoney(); }
                catch (Exception e) { toast("Gagal: " + msg(e)); }
            }), lp(0, 8, 0, 0));
            int viewportWidth = a.getResources().getDisplayMetrics().widthPixels;
            float viewportDensity = a.getResources().getDisplayMetrics().density;
            if (UiLayoutPolicy.useColumns(viewportWidth, viewportDensity, 2)) {
                LinearLayout columns = new LinearLayout(a);
                columns.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, -2, 1f);
                LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, -2, 1f);
                right.leftMargin = dp(12);
                columns.addView(b, left);
                columns.addView(w, right);
                page.addView(columns, lp(0, 0, 0, 12));
            } else {
                page.addView(b, lp(0, 0, 0, 12));
                page.addView(w, lp(0, 0, 0, 12));
            }
            page.addView(wideButton("Keuangan & riwayat transaksi", true, () -> host.openModule("finance")), lp(0, 4, 0, 0));
        } catch (Exception e) {
            toast("Dana tidak bisa dibaca: " + msg(e));
        }
    }

    // =================================================================== PELATIH

    public void showCoach() {
        if (!requireVipOffline(NativeVipAccessPolicy.Feature.ADVANCED_CLUB_EDITOR)) return;
        palette();
        try {
            NativeCareerRepository r = repo();
            JSONObject c = r.coach();
            LinearLayout page = page("PELATIH", c.optString("name", "Pelatih"));
            back = null;
            LinearLayout box = card();
            box.addView(header("DATA PELATIH"));
            EditText name = input(box, "Nama", c.optString("name", ""), false);
            JSONObject attrs = c.optJSONObject("attributes");
            final List<String> keys = new ArrayList<>();
            final List<SeekBar> bars = new ArrayList<>();
            if (attrs != null) {
                java.util.Iterator<String> it = attrs.keys();
                while (it.hasNext()) keys.add(it.next());
                for (String k : keys) {
                    TextView label = text(coachLabel(k) + ": " + attrs.optInt(k), 13, TEXT, true);
                    box.addView(label, lp(0, 12, 0, 2));
                    SeekBar bar = new SeekBar(a);
                    bar.setMax(90);
                    bar.setProgress(attrs.optInt(k));
                    bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                        @Override public void onProgressChanged(SeekBar s, int v, boolean u) { label.setText(coachLabel(k) + ": " + v); }
                        @Override public void onStartTrackingTouch(SeekBar s) { }
                        @Override public void onStopTrackingTouch(SeekBar s) { }
                    });
                    bars.add(bar);
                    box.addView(bar);
                }
            }
            box.addView(wideButton("Simpan pelatih", false, () -> {
                if (!requireVipOffline(NativeVipAccessPolicy.Feature.ADVANCED_CLUB_EDITOR)) return;
                try {
                    NativeCareerRepository rr = repo();
                    if (!name.getText().toString().trim().equals(c.optString("name", ""))) rr.setCoachName(name.getText().toString());
                    for (int k = 0; k < keys.size(); k++) rr.setCoachAttribute(keys.get(k), bars.get(k).getProgress());
                    toast("Pelatih disimpan");
                    showCoach();
                } catch (Exception e) { toast("Gagal: " + msg(e)); }
            }), lp(0, 14, 0, 0));
            box.addView(wideButton("Maksimalkan semua (90)", true, () -> {
                if (!requireVipOffline(NativeVipAccessPolicy.Feature.ADVANCED_CLUB_EDITOR)) return;
                try { repo().maxCoach(); toast("Semua atribut pelatih 90"); showCoach(); } catch (Exception e) { toast(msg(e)); }
            }), lp(0, 8, 0, 0));
            LinearLayout w = card();
            w.addView(header("DOMPET"));
            w.addView(stat("Saldo pelatih", "€" + nf(r.walletBalance())));
            JSONObject emp = c.optJSONObject("employment");
            if (emp != null) {
                w.addView(stat("Gaji / minggu", "€" + nf(Math.round(emp.optDouble("weekly_wage_eur", 0)))));
                w.addView(stat("Bekerja sejak", emp.optString("hired_on", "-")));
                w.addView(stat("Dibayar sampai", emp.optString("paid_through", "-")));
            }
            int viewportWidth = a.getResources().getDisplayMetrics().widthPixels;
            float viewportDensity = a.getResources().getDisplayMetrics().density;
            if (UiLayoutPolicy.useColumns(viewportWidth, viewportDensity, 2)) {
                LinearLayout columns = new LinearLayout(a);
                columns.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, -2, 1f);
                LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, -2, 0.78f);
                right.leftMargin = dp(12);
                columns.addView(box, left);
                columns.addView(w, right);
                page.addView(columns, lp(0, 0, 0, 12));
            } else {
                page.addView(box, lp(0, 0, 0, 12));
                page.addView(w, lp(0, 0, 0, 12));
            }
        } catch (Exception e) {
            toast("Data pelatih tidak bisa dibaca: " + msg(e));
        }
    }

    private static String coachLabel(String k) {
        switch (k) {
            case "tactics": return "Taktik";
            case "motivation": return "Motivasi";
            case "fitness": return "Kebugaran";
            case "discipline": return "Disiplin";
            case "coaching": return "Melatih";
            case "negotiation": return "Negosiasi";
            case "youth": return "Pemuda";
            case "management": return "Manajemen";
            default: return k;
        }
    }

    // =================================================================== SEJARAH & TROFI

    public void showHistory() {
        if (!requireSave()) return;
        palette();
        try {
            NativeCareerRepository r = repo();
            JSONArray h = r.honors();
            LinearLayout page = page("SEJARAH & TROFI", h.length() + " musim tercatat");
            back = null;

            int[] totals = new int[NativeCareerRepository.TROPHY_TYPES.length];
            LinearLayout list = section(page, "RIWAYAT MUSIM");
            list.addView(text("Ketuk lencana trofi untuk menambah atau menghapusnya.", 11, MUTED, false), lp(0, 0, 0, 8));
            for (int i = h.length() - 1; i >= 0; i--) {
                JSONObject x = h.optJSONObject(i);
                if (x == null) continue;
                final int honorIndex = i;
                LinearLayout row = card();
                row.addView(text("Musim " + x.optInt("season") + " · Peringkat " + x.optInt("rank") + " · " + x.optInt("points") + " poin", 14, TEXT, true));
                JSONObject sc = x.optJSONObject("my_scorer");
                row.addView(text("M-S-K " + x.optInt("won") + "-" + x.optInt("drawn") + "-" + x.optInt("lost")
                        + " · Gol " + x.optInt("gf") + "-" + x.optInt("ga")
                        + (sc == null ? "" : " · Top skor " + PlayerNames.formatDisplayName(sc.optString("name")) + " (" + sc.optInt("n") + ")"), 11, MUTED, false), lp(0, 4, 0, 8));
                HorizontalScrollView hs = new HorizontalScrollView(a);
                hs.setHorizontalScrollBarEnabled(false);
                LinearLayout chips = new LinearLayout(a);
                hs.addView(chips);
                for (int t = 0; t < NativeCareerRepository.TROPHY_TYPES.length; t++) {
                    final String kind = NativeCareerRepository.TROPHY_TYPES[t][0];
                    boolean on = r.hasTrophy(x, kind);
                    if (on) totals[t]++;
                    TextView chip = text((on ? "🏆 " : "") + NativeCareerRepository.TROPHY_TYPES[t][1], 12, on ? 0xFF0B1320 : MUTED, true);
                    GradientDrawable g = new GradientDrawable();
                    g.setColor(on ? trophyColor(kind) : PANEL);
                    g.setStroke(dp(1), on ? trophyColor(kind) : LINE);
                    g.setCornerRadius(dp(4));
                    chip.setBackground(g);
                    chip.setPadding(dp(10), dp(6), dp(10), dp(6));
                    chip.setOnClickListener(v -> {
                        try {
                            String err = repo().toggleTrophy(honorIndex, kind);
                            if (err != null) toast(err);
                            showHistory();
                        } catch (Exception e) { toast(msg(e)); }
                    });
                    LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
                    cl.rightMargin = dp(6);
                    chips.addView(chip, cl);
                }
                row.addView(hs);
                list.addView(row, lp(0, 0, 0, 8));
            }
            StringBuilder tot = new StringBuilder("Total: ");
            for (int t = 0; t < totals.length; t++) tot.append(NativeCareerRepository.TROPHY_TYPES[t][1]).append(' ').append(totals[t]).append(t < totals.length - 1 ? " · " : "");
            page.addView(text(tot.toString(), 12, TEXT, true), lp(0, 0, 0, 14));

            List<NativeCareerRepository.ArchiveTarget> ar = r.archiveReport();
            LinearLayout clean = section(page, "BERSIHKAN RIWAYAT LAMA");
            int count = 0;
            for (NativeCareerRepository.ArchiveTarget t : ar) count += t.count;
            clean.addView(text(count + " item riwayat terdeteksi", 14, TEXT, true));
            for (NativeCareerRepository.ArchiveTarget t : ar) clean.addView(text("• " + t.label + " — " + t.count + " item", 12, MUTED, false), lp(0, 4, 0, 0));
            clean.addView(text("Trofi, penghargaan, hasil musim, skuad, pemain, kontrak, dan keuangan tidak disentuh. Save dicadangkan otomatis di memori aplikasi sebelum dibersihkan.", 11, MUTED, false), lp(0, 8, 0, 8));
            Button go = wideButton("Bersihkan", false, () -> new KxDialog(a)
                    .setTitle("Bersihkan riwayat lama?")
                    .setMessage("Save dicadangkan dulu. Lanjutkan?")
                    .setNegativeButton("Batal", null)
                    .setPositiveButton("Bersihkan", (d, w) -> {
                        try {
                            backup("sebelum-bersih");
                            int n = repo().cleanArchive();
                            toast(n + " item riwayat dibersihkan. Trofi dan hasil musim tetap ada.");
                            showHistory();
                        } catch (Exception e) { toast("Gagal: " + msg(e)); }
                    }).show());
            go.setEnabled(count > 0);
            clean.addView(go);
            clean.addView(wideButton("Pulihkan cadangan terakhir", true, this::restoreBackup), lp(0, 8, 0, 0));
        } catch (Exception e) {
            toast("Riwayat tidak bisa dibaca: " + msg(e));
        }
    }

    private static int trophyColor(String kind) {
        switch (kind) {
            case "league": return 0xFFF2C14E;
            case "scorer": return 0xFF3ECF8E;
            case "top4": return 0xFFB8C4DC;
            case "ucl": return 0xFF6EA8FF;
            default: return 0xFFFF9F43;
        }
    }

    // =================================================================== CADANGAN

    private File backupDir() {
        File d = new File(a.getFilesDir(), "backups");
        if (!d.exists() && !d.mkdirs()) throw new IllegalStateException("Folder cadangan tidak bisa dibuat");
        return d;
    }

    /** Penulisan backup memakai temp-file; backup lama tetap utuh bila proses gagal. */
    private static void writeBackupAtomically(File target, byte[] bytes) throws Exception {
        File parent = target.getParentFile();
        if (parent == null || (!parent.exists() && !parent.mkdirs()))
            throw new java.io.IOException("Folder cadangan tidak tersedia");
        File temp = new File(parent, target.getName() + ".tmp");
        try {
            try (FileOutputStream out = new FileOutputStream(temp, false)) {
                out.write(bytes);
                out.flush();
                out.getFD().sync();
            }
            if (!temp.renameTo(target))
                throw new java.io.IOException("Tidak dapat memasang file cadangan");
        } finally {
            if (temp.exists()) temp.delete();
        }
    }

    /** Cadangan otomatis privat (gzip). Menyimpan maksimal 3 backup valid. */
    public synchronized void backup(String reason) throws Exception {
        SaveFileCodec.SaveDocument current = host.save();
        if (current == null) throw new IllegalStateException("Tidak ada karier aktif untuk dicadangkan");
        byte[] bytes = SaveFileCodec.toGzipBytes(current);
        File f = new File(backupDir(), "KeeyX-" + reason + "-" + System.currentTimeMillis() + ".json.gz");
        writeBackupAtomically(f, bytes);

        // AUTO adalah salinan slot tambahan. Jangan sembunyikan kegagalannya dari pemanggil.
        KxMlEntry.writeSlot(a, KxMlEntry.AUTO, current);

        File[] all = backupDir().listFiles((dir, name) -> name.endsWith(".json.gz"));
        if (all != null && all.length > 3) {
            Arrays.sort(all, (x, y) -> Long.compare(y.lastModified(), x.lastModified()));
            for (int k = 3; k < all.length; k++) {
                if (!all[k].delete() && all[k].exists())
                    android.util.Log.w("KeeyXBackup", "Tidak dapat menghapus backup lama: " + all[k].getName());
            }
        }
    }

    public void restoreBackup() {
        File[] all = backupDir().listFiles((dir, name) -> name.endsWith(".json.gz"));
        if (all == null || all.length == 0) { toast("Belum ada cadangan"); return; }
        Arrays.sort(all, (x, y) -> Long.compare(y.lastModified(), x.lastModified()));

        // Backup terbaru yang rusak dilewati; cari kandidat valid berikutnya.
        SaveFileCodec.SaveDocument selected = null;
        File selectedFile = null;
        for (File candidate : all) {
            try (FileInputStream in = new FileInputStream(candidate)) {
                selected = SaveFileCodec.readXsave(in);
                selectedFile = candidate;
                break;
            } catch (Exception invalid) {
                android.util.Log.w("KeeyXBackup", "Backup tidak valid, dilewati: " + candidate.getName(), invalid);
            }
        }
        if (selected == null || selectedFile == null) {
            toast("Semua file cadangan rusak atau tidak kompatibel");
            return;
        }
        final SaveFileCodec.SaveDocument restoreDoc = selected;
        final File restoreFile = selectedFile;
        new KxDialog(a)
                .setTitle("Pulihkan cadangan?")
                .setMessage(restoreFile.getName() + "\n\nSave aktif diganti dengan isi cadangan ini (belum ditulis ke file sampai Anda ekspor).")
                .setNegativeButton("Batal", null)
                .setPositiveButton("Pulihkan", (d, w) -> {
                    try {
                        restoreDoc.markDirty();
                        host.loadDocument(restoreDoc);
                        toast("Cadangan dipulihkan");
                    } catch (Exception e) { toast("Gagal memulihkan: " + msg(e)); }
                }).show();
    }

    // =================================================================== UI util

    private LinearLayout page(String eyebrow, String title) {
        ScrollView scroll = new ScrollView(a);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        scroll.setTag(TAG);
        LinearLayout page = new LinearLayout(a);
        page.setOrientation(LinearLayout.VERTICAL);
        boolean emb = host.embedded();
        page.setPadding(dp(emb ? 14 : 18), dp(emb ? 14 : 20), dp(emb ? 14 : 18), dp(emb ? 28 : 110));
        scroll.addView(page);
        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView backBtn = text("‹", 30, ACCENT, true);
        backBtn.setPadding(0, 0, dp(14), 0);
        backBtn.setOnClickListener(v -> { if (!handleBack()) host.goHome(); });
        if (!host.embedded()) top.addView(backBtn);
        LinearLayout titles = new LinearLayout(a);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView eb = text(eyebrow == null ? "" : Lang.t(eyebrow).toUpperCase(Locale.ROOT), 11, MUTED, true);
        eb.setLetterSpacing(0.12f);
        titles.addView(eb);
        titles.addView(text(title, 20, TEXT, true), lp(0, 2, 0, 0));
        top.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));
        page.addView(top, lp(0, 0, 0, 14));
        a.setContentView(scroll);
        return page;
    }

    private LinearLayout section(LinearLayout page, String title) {
        LinearLayout box = card();
        box.addView(header(title));
        page.addView(box, lp(0, 0, 0, 12));
        return box;
    }

    private TextView header(String t) {
        TextView h = text(t == null ? "" : Lang.t(t).toUpperCase(Locale.ROOT), 13, MUTED, true);
        h.setLetterSpacing(0.12f);
        h.setPadding(0, dp(2), 0, dp(12));
        return h;
    }

    private LinearLayout card() {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(10), dp(12), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(PANEL);
        bg.setStroke(dp(1), LINE);
        bg.setCornerRadius(dp(6));
        box.setBackground(bg);
        return box;
    }

    private View stat(String label, String value) {
        LinearLayout s = new LinearLayout(a);
        s.setOrientation(LinearLayout.VERTICAL);
        s.setPadding(dp(10), dp(8), dp(10), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(mix(BG, PANEL, 0.5f));
        bg.setCornerRadius(dp(4));
        s.setBackground(bg);
        TextView lb = text(Lang.t(label).toUpperCase(Locale.ROOT), 9.5f, MUTED, true);
        lb.setLetterSpacing(0.1f);
        s.addView(lb);
        s.addView(text(value, 17, TEXT, true), lp(0, 4, 0, 0));
        return s;
    }

    private View moneyStat(String label, String value, String[] buttons, Runnable[] actions) {
        LinearLayout s = (LinearLayout) stat(label, value);
        LinearLayout row = new LinearLayout(a);
        for (int k = 0; k < buttons.length; k++) row.addView(smallButton(buttons[k], actions[k]), weight(k == 0 ? 0 : 6));
        s.addView(row, lp(0, 8, 0, 0));
        return s;
    }

    private Button wideButton(String label, boolean secondary, Runnable action) {
        // Sama dengan KxUi.button: utama = aksen tua, biasa = panel bergaris tipis.
        Button b = kx != null ? kx.button(label, !secondary) : new Button(a);
        if (kx == null) b.setText(Lang.t(label));
        b.setMinHeight(dp(46));
        b.setMinimumHeight(dp(46));
        if (action != null) b.setOnClickListener(v -> action.run());
        return b;
    }

    private Button smallButton(String label, Runnable action) {
        Button b = wideButton(label, true, action);
        b.setTextSize(12);
        b.setPadding(dp(4), dp(2), dp(4), dp(2));
        b.setMinHeight(dp(44));
        b.setMinimumHeight(dp(44));
        return b;
    }

    private TextView text(String value, float sp, int color, boolean bold) {
        TextView t = new TextView(a);
        t.setText(value == null ? "" : Lang.t(value));
        t.setTextSize(Math.max(sp, (int) KxUi.MIN_SP));
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private TextView fieldLabel(String label) {
        TextView t = text(Lang.t(label).toUpperCase(Locale.ROOT), 10.5f, MUTED, true);
        t.setLetterSpacing(0.08f);
        return t;
    }

    private EditText makeInput(String value, boolean numeric) {
        EditText in = new EditText(a);
        in.setSingleLine(true);
        in.setInputType(numeric ? (InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL) : (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS));
        in.setText(value == null ? "" : value);
        styleInput(in);
        return in;
    }

    private EditText input(LinearLayout parent, String label, String value, boolean numeric) {
        parent.addView(fieldLabel(label), lp(2, 12, 0, 6));
        EditText in = makeInput(value, numeric);
        parent.addView(in, lp(0, 0, 0, 0));
        return in;
    }

    /** Label di atas, kolom isian di bawah; dipakai untuk baris berdampingan. */
    private View fieldCell(String label, View field) {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        l.addView(fieldLabel(label), lp(2, 0, 0, 6));
        l.addView(field, lp(0, 0, 0, 0));
        return l;
    }

    /** Beberapa kolom sama lebar dalam satu baris. */
    private LinearLayout fieldRow(View... cells) {
        int width = a.getResources().getDisplayMetrics().widthPixels;
        float density = a.getResources().getDisplayMetrics().density;
        boolean sideBySide = UiLayoutPolicy.useColumns(width, density, cells.length);
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(sideBySide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        for (int k = 0; k < cells.length; k++) {
            if (sideBySide) {
                row.addView(cells[k], weight(k == 0 ? 0 : 10));
            } else {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                if (k > 0) lp.topMargin = dp(10);
                row.addView(cells[k], lp);
            }
        }
        return row;
    }

    private void styleInput(EditText in) {
        if (kx != null) { kx.styleInput(in); return; }
        in.setTextColor(TEXT);
        in.setHintTextColor(MUTED);
        in.setTextSize(15);
        in.setMinHeight(dp(48));
        in.setMinimumHeight(dp(48));
        in.setHighlightColor(mix(ACCENT, BG, 0.35f));
        int fill = mix(BG, PANEL, 0.55f);
        GradientDrawable idle = new GradientDrawable();
        idle.setColor(fill);
        idle.setStroke(dp(1), LINE);
        idle.setCornerRadius(dp(6));
        GradientDrawable focus = new GradientDrawable();
        focus.setColor(mix(ACCENT, fill, 0.06f));
        focus.setStroke(dp(2), ACCENT);
        focus.setCornerRadius(dp(6));
        android.graphics.drawable.StateListDrawable sl = new android.graphics.drawable.StateListDrawable();
        sl.addState(new int[]{android.R.attr.state_focused}, focus);
        sl.addState(new int[]{}, idle);
        in.setBackground(sl);
        in.setPadding(dp(14), dp(10), dp(14), dp(10));
    }

    private View labeled(String label, View field) {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        l.addView(fieldLabel(label), lp(2, 0, 0, 6));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(mix(BG, PANEL, 0.55f));
        bg.setStroke(dp(1), LINE);
        bg.setCornerRadius(dp(5));
        field.setBackground(bg);
        if (field instanceof Spinner) {
            Spinner sp = (Spinner) field;
            sp.setMinimumHeight(dp(48));
            sp.setPadding(dp(2), 0, dp(34), 0);
            sp.setPopupBackgroundDrawable(new android.graphics.drawable.ColorDrawable(mix(ACCENT, PANEL, 0.06f)));
            FrameLayout box = new FrameLayout(a);
            box.addView(field, new FrameLayout.LayoutParams(-1, dp(48)));
            TextView chev = text("\u25BE", 16, MUTED, true);
            FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(-2, -2);
            cl.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
            cl.rightMargin = dp(14);
            chev.setClickable(false);
            box.addView(chev, cl);
            l.addView(box, lp(0, 0, 0, 0));
        } else {
            l.addView(field, lp(0, 0, 0, 0));
        }
        return l;
    }

    private ArrayAdapter<String> adapter(String[] items) {
        ArrayAdapter<String> ad = new ArrayAdapter<String>(a, android.R.layout.simple_spinner_item, items) {
            @Override public View getView(int position, View convertView, android.view.ViewGroup parent) {
                View v = super.getView(position, convertView, parent);
                if (v instanceof TextView) { ((TextView) v).setTextColor(TEXT); ((TextView) v).setTextSize(15); ((TextView) v).setPadding(dp(14), dp(10), dp(12), dp(10)); }
                return v;
            }
            @Override public View getDropDownView(int position, View convertView, android.view.ViewGroup parent) {
                View v = super.getDropDownView(position, convertView, parent);
                if (v instanceof TextView) { ((TextView) v).setTextColor(TEXT); ((TextView) v).setTextSize(15); ((TextView) v).setPadding(dp(16), dp(14), dp(16), dp(14)); }
                return v;
            }
        };
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        return ad;
    }

    private interface IntCallback { void run(int v); }

    private void askNumber(String message, int def, IntCallback cb) {
        EditText in = new EditText(a);
        styleInput(in);
        in.setInputType(InputType.TYPE_CLASS_NUMBER);
        in.setText(String.valueOf(def));
        in.setSelectAllOnFocus(true);
        LinearLayout wrap = new LinearLayout(a);
        wrap.setPadding(dp(20), dp(8), dp(20), 0);
        wrap.addView(in, lp(0, 0, 0, 0));
        new KxDialog(a)
                .setMessage(message)
                .setView(wrap)
                .setNegativeButton("Batal", null)
                .setPositiveButton("OK", (d, w) -> {
                    try { cb.run(Integer.parseInt(in.getText().toString().trim())); }
                    catch (NumberFormatException e) { toast("Masukkan angka yang valid"); }
                }).show();
    }

    private int num(EditText in, String label) {
        String s = in.getText().toString().trim();
        if (s.isEmpty()) throw new IllegalArgumentException(label + " wajib diisi");
        try { return (int) Math.round(Double.parseDouble(s.replace(',', '.'))); }
        catch (NumberFormatException e) { throw new IllegalArgumentException(label + " harus angka"); }
    }

    private LinearLayout.LayoutParams lp(int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    private LinearLayout.LayoutParams weight(int leftMarginDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1f);
        p.leftMargin = dp(leftMarginDp);
        return p;
    }

    private boolean isLandscape() {
        android.util.DisplayMetrics dm = a.getResources().getDisplayMetrics();
        return dm.widthPixels > dm.heightPixels
                && UiLayoutPolicy.useColumns(dm.widthPixels, dm.density, 2);
    }

    private int dp(float v) { return (int) (v * a.getResources().getDisplayMetrics().density + 0.5f); }

    private void toast(String m) { KxToast.make(a, m, Toast.LENGTH_SHORT).show(); }

    private static String msg(Exception e) {
        String m = e.getMessage();
        return m == null || m.trim().isEmpty() ? e.getClass().getSimpleName() : m;
    }

    private static String nf(double v) {
        NumberFormat f = NumberFormat.getInstance(new Locale("id", "ID"));
        f.setMaximumFractionDigits(2);
        return f.format(v);
    }

    private static String plain(double v) {
        if (v == Math.rint(v) && Math.abs(v) < 1e15) return String.valueOf((long) v);
        return String.valueOf(v);
    }

    private static String shortJson(JSONObject o) {
        String s = o.toString();
        return s.length() > 160 ? s.substring(0, 160) + "…" : s;
    }

    private static int mix(int a, int b, float t) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        int r = (int) (br + (ar - br) * t), g = (int) (bg + (ag - bg) * t), bl = (int) (bb + (ab - bb) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }
}
