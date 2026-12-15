package com.keey.x;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.FrameLayout;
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
 * Menggantikan tab home/players/game/money/coach/hist dari KeeyX lama tanpa WebView.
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

    public void clearBack() { back = null; }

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
            g.setCornerRadius(dp(14));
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
            LinearLayout moneyRow = new LinearLayout(a);
            moneyRow.addView(moneyStat("Dana klub", "€" + nf(r.budget()), new String[]{"+€1 M", "+€10 M"},
                    new Runnable[]{() -> addBudget(1e9), () -> addBudget(1e10)}), weight(0));
            moneyRow.addView(moneyStat("Saldo pelatih", "€" + nf(r.walletBalance()), new String[]{"+€1 M"},
                    new Runnable[]{() -> addWallet(1e9)}), weight(8));
            quick.addView(moneyRow, lp(0, 8, 0, 10));
            quick.addView(wideButton("Pulihkan semua pemain", false, this::healAll));
            quick.addView(wideButton("Naikkan kemampuan semua…", false, this::boostAll), lp(0, 8, 0, 0));
            quick.addView(wideButton("Set CA/PA semua pemain…", false, this::caPaAll), lp(0, 8, 0, 0));
            quick.addView(wideButton("Perpanjang semua kontrak…", false, this::contractAll), lp(0, 8, 0, 0));
            quick.addView(wideButton("Ubah umur semua pemain…", false, this::ageAll), lp(0, 8, 0, 0));
            quick.addView(text("Perubahan masuk ke file saat Anda menekan Ekspor Save. File asli tidak diubah.", 11, MUTED, false), lp(0, 10, 0, 0));
            page.addView(quick, lp(0, 0, 0, 14));
        } catch (Exception e) {
            page.addView(text("Ringkasan karier tidak bisa dibaca: " + msg(e), 12, MUTED, false), lp(0, 0, 0, 12));
        }
    }

    private void refreshHome() { host.refreshCurrent(); }

    /** Aksi cepat untuk layar lain: heal, boost, capa, contract, age, budget1, budget10, wallet1. */
    public void quickAction(String key) {
        palette();
        switch (key) {
            case "heal": healAll(); break;
            case "boost": boostAll(); break;
            case "capa": caPaAll(); break;
            case "contract": contractAll(); break;
            case "age": ageAll(); break;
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

    public void showPlayers() {
        if (!requireSave()) return;
        editorClose = null;
        palette();
        try {
            NativeCareerRepository r = repo();
            LinearLayout page = page("PEMAIN", r.playerCount() + " pemain di save");
            back = null;

            EditText search = new EditText(a);
            search.setSingleLine(true);
            search.setHint("Cari nama, posisi, negara, skill, ID…");
            search.setText(query);
            styleInput(search);
            page.addView(search, lp(0, 0, 0, 10));

            Spinner sort = new Spinner(a);
            sort.setAdapter(adapter(SORT_LABELS));
            sort.setSelection(sortIndex);
            page.addView(labeled("Urutkan", sort), lp(0, 0, 0, 10));

            LinearLayout list = new LinearLayout(a);
            list.setOrientation(LinearLayout.VERTICAL);
            page.addView(list);
            Runnable fill = () -> fillPlayers(list);
            fill.run();
            search.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
                @Override public void onTextChanged(CharSequence s, int st, int b, int c) { }
                @Override public void afterTextChanged(Editable s) { query = s.toString(); fill.run(); }
            });
            sort.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    if (position != sortIndex) { sortIndex = position; fill.run(); }
                }
                @Override public void onNothingSelected(AdapterView<?> parent) { }
            });
        } catch (Exception e) {
            toast("Gagal membaca pemain: " + msg(e));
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
                x.pos = GameData.positionName(NativeCareerRepository.param(x.p, 0));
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
                        x.squad = slot >= 0 && slot < 23 ? slot * 100 + k : 100000 + k;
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
            for (Row x : rows) list.addView(playerRow(x), lp(0, 0, 0, 8));
            if (rows.isEmpty()) list.addView(text("Tidak ada pemain yang cocok.", 13, MUTED, false));
        } catch (Exception e) {
            list.addView(text("Gagal: " + msg(e), 12, MUTED, false));
        }
    }

    private View playerRow(Row x) {
        LinearLayout row = card();
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        int role = GameData.roleColor(x.pos);
        TextView badge = text(x.num > 0 && x.num < 100 ? String.valueOf(x.num) : "–", 15, TEXT, true);
        badge.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(mix(role, PANEL, 0.45f));
        bg.setStroke(dp(2), role);
        badge.setBackground(bg);
        row.addView(badge, new LinearLayout.LayoutParams(dp(42), dp(42)));
        LinearLayout mid = new LinearLayout(a);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.setPadding(dp(12), 0, dp(8), 0);
        TextView nm = text(x.name + (x.injured ? "  \u26A0" : ""), 15, x.injured ? KxUi.RED : TEXT, true);
        nm.setSingleLine(true);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        mid.addView(nm);
        mid.addView(chipRow(x.pos, x.age + " th", GameData.nationName(x.p.optInt("_nation_id", 0))), lp(0, 5, 0, 0));
        String ps = psName(true, playStyle(x.p, 0));
        TextView stats = text("CA " + x.ca + " · PA " + x.pa + " · " + x.games + " main · " + x.goal + " gol · " + x.assist + " assist"
                + (playStyle(x.p, 0) > 0 ? " · " + ps : ""), 11, MUTED, false);
        stats.setSingleLine(true);
        stats.setEllipsize(android.text.TextUtils.TruncateAt.END);
        mid.addView(stats, lp(0, 5, 0, 0));
        row.addView(mid, new LinearLayout.LayoutParams(0, -2, 1f));
        int ovr = x.p.optInt("_overall", 0);
        if (ovr > 0) {
            TextView ob = text(String.valueOf(ovr), 14, 0xFF0B1320, true);
            ob.setGravity(Gravity.CENTER);
            GradientDrawable og = new GradientDrawable();
            og.setShape(GradientDrawable.OVAL);
            og.setColor(KxUi.tierColor(ovr));
            ob.setBackground(og);
            row.addView(ob, new LinearLayout.LayoutParams(dp(38), dp(38)));
        } else {
            row.addView(text("\u203A", 22, MUTED, true));
        }
        row.setOnClickListener(v -> showPlayerEditor(x.i));
        return row;
    }

    private View chipRow(String pos, String age, String nat) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView chip = text(pos, 11, 0xFF0B1320, true);
        GradientDrawable g = new GradientDrawable();
        g.setColor(GameData.roleColor(pos));
        g.setCornerRadius(dp(10));
        chip.setBackground(g);
        chip.setPadding(dp(8), dp(2), dp(8), dp(2));
        r.addView(chip);
        int ageInt = 0;
        try { ageInt = Integer.parseInt(age.split(" ")[0]); } catch (Exception ignored) { }
        r.addView(text("  " + age, 12, ageInt > GameData.AGE_MAX_OK ? KxUi.RED : TEXT, false));
        TextView natTx = text("  ·  " + nat, 12, MUTED, false);
        natTx.setSingleLine(true);
        natTx.setEllipsize(android.text.TextUtils.TruncateAt.END);
        r.addView(natTx, new LinearLayout.LayoutParams(0, -2, 1f));
        return r;
    }

    // =================================================================== EDITOR PEMAIN

    private Runnable editorClose;

    /** Editor pemain yang kembali ke layar pemanggil (mis. tabel Pemain di kerangka baru). */
    public void showPlayerEditor(int index, Runnable onClose) {
        editorClose = onClose;
        showPlayerEditor(index);
    }

    private void closeEditor() {
        Runnable r = editorClose;
        if (r != null) r.run(); else showPlayers();
    }

    public void showPlayerEditor(int index) {
        if (!requireSave()) return;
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

            // Tombol simpan/kembali di atas
            LinearLayout bar = new LinearLayout(a);
            Button cancel = wideButton("‹ Kembali", true, null);
            Button save = wideButton("Simpan", false, null);
            bar.addView(cancel, weight(0));
            LinearLayout.LayoutParams saveLp = weight(10);
            saveLp.weight = 1.4f;
            bar.addView(save, saveLp);

            // ---------- Hero: kartu pemain
            LinearLayout hero = card();
            GradientDrawable heroBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{mix(ACCENT, PANEL, 0.22f), PANEL});
            heroBg.setCornerRadius(dp(14));
            heroBg.setStroke(dp(1), mix(ACCENT, LINE, 0.35f));
            hero.setBackground(heroBg);
            String pos0 = GameData.positionName(NativeCareerRepository.param(p, 0));
            LinearLayout heroTop = new LinearLayout(a);
            heroTop.setGravity(Gravity.CENTER_VERTICAL);
            PlayerPhotoView photo = new PlayerPhotoView(a);
            photo.setPlayer(originalName, pos0);
            photo.setCard(card);
            heroTop.addView(photo, new LinearLayout.LayoutParams(dp(68), dp(68)));
            LinearLayout heroMid = new LinearLayout(a);
            heroMid.setOrientation(LinearLayout.VERTICAL);
            heroMid.setPadding(dp(14), 0, dp(8), 0);
            TextView heroName = text(originalName, 18, TEXT, true);
            heroName.setSingleLine(true);
            heroName.setEllipsize(android.text.TextUtils.TruncateAt.END);
            heroMid.addView(heroName);
            heroMid.addView(chipRow(pos0, NativeCareerRepository.age(p) + " th", GameData.nationName(p.optInt("_nation_id", 0))), lp(0, 6, 0, 0));
            heroTop.addView(heroMid, new LinearLayout.LayoutParams(0, -2, 1f));
            int heroOvr = p.optInt("_overall", 0);
            TextView ovrBadge = text(String.valueOf(heroOvr), 18, 0xFF0B1320, true);
            ovrBadge.setGravity(Gravity.CENTER);
            GradientDrawable ovrBg = new GradientDrawable();
            ovrBg.setShape(GradientDrawable.OVAL);
            ovrBg.setColor(KxUi.tierColor(heroOvr));
            ovrBadge.setBackground(ovrBg);
            heroTop.addView(ovrBadge, new LinearLayout.LayoutParams(dp(46), dp(46)));
            hero.addView(heroTop);
            LinearLayout heroStats = new LinearLayout(a);
            heroStats.addView(stat("Main", String.valueOf(p.optInt("games", 0))), weight(0));
            heroStats.addView(stat("Gol", String.valueOf(p.optInt("goal", 0))), weight(8));
            heroStats.addView(stat("Assist", String.valueOf(p.optInt("assist", 0))), weight(8));
            heroStats.addView(stat("Merah", String.valueOf(p.optInt("red_card", 0))), weight(8));
            hero.addView(heroStats, lp(0, 14, 0, 0));
            JSONObject lvl = p.optJSONObject("level_info");
            String meta = "ID kartu " + card + " · Serial " + r.serialAt(index);
            if (lvl != null) meta += "\nLevel " + lvl.optInt("level") + " / " + lvl.optInt("level_limit") + " · tipe " + p.optString("type", "-");
            TextView metaTx = text(meta, 10.5f, MUTED, false);
            metaTx.setLineSpacing(dp(2), 1f);
            hero.addView(metaTx, lp(0, 12, 0, 0));
            page.addView(hero, lp(0, 0, 0, 14));

            // ---------- Impor pesdb (kolom link; tombolnya dibuat di bawah setelah semua kolom form ada)
            LinearLayout imp = section(page, "IMPOR DARI PESDB");
            EditText impIn = input(imp, "Tempel link pesdb.net (atau teks halaman)", "", false);

            // ---------- Identitas
            LinearLayout id = section(page, "IDENTITAS");
            EditText name = input(id, "Nama pemain", originalName, false);
            EditText number = input(id, "Nomor punggung (1–99)", originalNumber > 0 ? String.valueOf(originalNumber) : "", true);
            CheckBox lock = new CheckBox(a);
            lock.setText("Kunci pemain");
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
            lockBg.setCornerRadius(dp(12));
            lock.setBackground(lockBg);
            id.addView(lock, lp(0, 14, 0, 0));

            // ---------- Profil
            LinearLayout prof = section(page, "PROFIL");
            EditText age = makeInput(String.valueOf(NativeCareerRepository.age(p)), true);
            EditText height = makeInput(String.valueOf(NativeCareerRepository.param(p, 47)), true);
            EditText weightIn = makeInput(String.valueOf(NativeCareerRepository.param(p, 48)), true);
            prof.addView(fieldRow(fieldCell("Umur (16–40)", age), fieldCell("Tinggi (cm)", height), fieldCell("Berat (kg)", weightIn)));
            List<Integer> natIds = new ArrayList<>(GameData.NATIONS.keySet());
            int curNat = p.optInt("_nation_id", 0);
            if (!natIds.contains(curNat)) natIds.add(0, curNat);
            String[] natLabels = new String[natIds.size()];
            for (int k = 0; k < natIds.size(); k++) natLabels[k] = GameData.nationName(natIds.get(k));
            Spinner nat = new Spinner(a);
            nat.setAdapter(adapter(natLabels));
            nat.setSelection(Math.max(0, natIds.indexOf(curNat)));
            Spinner foot = new Spinner(a);
            foot.setAdapter(adapter(new String[]{"Kanan", "Kiri"}));
            foot.setSelection(NativeCareerRepository.param(p, 43) == 1 ? 1 : 0);
            LinearLayout natFoot = new LinearLayout(a);
            natFoot.addView(labeled("Negara", nat), weight(0));
            LinearLayout.LayoutParams footLp = weight(10);
            footLp.weight = 0.7f;
            natFoot.addView(labeled("Kaki dominan", foot), footLp);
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

            // ---------- Posisi
            LinearLayout posBox = section(page, "POSISI");
            Spinner main = new Spinner(a);
            main.setAdapter(adapter(GameData.POS_LABEL));
            main.setSelection(Math.max(0, Math.min(12, NativeCareerRepository.param(p, 0))));
            posBox.addView(labeled("Posisi utama", main), lp(0, 0, 0, 8));
            posBox.addView(text("Ketuk posisi untuk mengganti kecakapan: Buruk → Bisa dimainkan → Alami", 11, MUTED, false), lp(0, 0, 0, 6));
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
                    Button b = new Button(a);
                    b.setAllCaps(false);
                    b.setText(ps + "\n" + (isMain ? "Utama" : lv == 2 ? "Alami" : lv == 1 ? "Bisa" : "Buruk"));
                    b.setTextSize(11);
                    int col = lv == 2 ? 0xFF2EB872 : lv == 1 ? 0xFF1F6B3A : mix(LINE, PANEL, 0.4f);
                    GradientDrawable gd = new GradientDrawable();
                    gd.setColor(col);
                    gd.setCornerRadius(dp(12));
                    if (isMain) gd.setStroke(dp(2), ACCENT);
                    b.setBackground(gd);
                    b.setTextColor(lv > 0 ? 0xFFFFFFFF : MUTED);
                    b.setOnClickListener(v -> {
                        if (GameData.positionName(NativeCareerRepository.param(p, 0)).equals(ps)) { toast("Posisi utama selalu Alami"); return; }
                        try { NativeCareerRepository.applyPositionFit(p, ps, (NativeCareerRepository.positionFit(p, ps) + 1) % 3); paintFits[0].run(); }
                        catch (Exception e) { toast(msg(e)); }
                    });
                    line.addView(b, weight(k % 4 == 0 ? 0 : 6));
                }
                if (line != null) for (int k = order.length % 4; k > 0 && k < 4; k++) line.addView(new View(a), weight(6));
            };
            paintFits[0].run();
            main.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long rowId) {
                    if (position == NativeCareerRepository.param(p, 0)) return;
                    try { NativeCareerRepository.applyMainPosition(p, position); paintFits[0].run(); } catch (Exception e) { toast(msg(e)); }
                }
                @Override public void onNothingSelected(AdapterView<?> parent) { }
            });
            Button allPos = wideButton("Semua posisi lapangan sepenuhnya mahir", true, () -> {
                try { NativeCareerRepository.applyAllOutfieldFull(p); paintFits[0].run(); toast("Semua posisi lapangan Alami"); }
                catch (Exception e) { toast(msg(e)); }
            });
            posBox.addView(allPos, lp(0, 6, 0, 0));

            // ---------- Gaya bermain
            LinearLayout psBox = section(page, "GAYA BERMAIN");
            List<Integer> ps1 = new ArrayList<>(GameData.PLAY_STYLE_ATTACK.keySet());
            List<Integer> ps2 = new ArrayList<>(GameData.PLAY_STYLE_DEFENCE.keySet());
            int cur1 = playStyle(p, 0), cur2 = playStyle(p, 1);
            if (!ps1.contains(cur1)) ps1.add(cur1);
            if (!ps2.contains(cur2)) ps2.add(cur2);
            Spinner style1 = new Spinner(a);
            style1.setAdapter(adapter(names(ps1, true)));
            style1.setSelection(ps1.indexOf(cur1));
            psBox.addView(labeled("Gaya menyerang", style1));
            Spinner style2 = new Spinner(a);
            style2.setAdapter(adapter(names(ps2, false)));
            style2.setSelection(ps2.indexOf(cur2));
            psBox.addView(labeled("Gaya bertahan", style2), lp(0, 8, 0, 0));

            // ---------- Skill
            LinearLayout skBox = section(page, "SKILL");
            final List<String> skills = new ArrayList<>(NativeCareerRepository.skills(p));
            TextView skillText = text("", 13, TEXT, false);
            Runnable paintSkills = () -> {
                StringBuilder sb = new StringBuilder();
                for (String k : skills) { if (sb.length() > 0) sb.append(" · "); sb.append(GameData.skillName(k)); }
                skillText.setText(sb.length() == 0 ? "Belum ada skill" : sb.toString());
            };
            paintSkills.run();
            skBox.addView(skillText);
            skBox.addView(wideButton("Pilih skill…", true, () -> pickSkills(skills, paintSkills)), lp(0, 8, 0, 0));
            JSONArray extra = p.optJSONArray("additional_skill_id");
            if (extra != null && extra.length() > 0)
                skBox.addView(text("ID skill tambahan kartu: " + extra.toString(), 11, MUTED, false), lp(0, 8, 0, 0));

            // ---------- Kemampuan
            LinearLayout abBox = section(page, "KEMAMPUAN (#14–40)");
            JSONArray base = p.optJSONArray("_careerplan_base_parameters");
            final List<int[]> attrIdx = new ArrayList<>();
            final List<EditText> attrIn = new ArrayList<>();
            for (int k = 14; k <= 40; k++) {
                if (k == 33) continue;
                final int idx = k;
                int val = NativeCareerRepository.param(p, k);
                boolean mod = base != null && idx < base.length() && base.optInt(idx, val) != val;
                attrIdx.add(new int[]{idx});
                attrIn.add(attributeRow(abBox, GameData.abilityName(idx) + (GameData.isGoalkeeperAttribute(idx) ? " (GK)" : ""), val, mod));
            }
            LinearLayout abActions = new LinearLayout(a);
            abActions.addView(wideButton("Semua 99", true, () -> { for (EditText e : attrIn) e.setText("99"); }), weight(0));
            abActions.addView(wideButton("Semua lapangan 99", true, () -> {
                for (int k = 0; k < attrIn.size(); k++) if (!GameData.isGoalkeeperAttribute(attrIdx.get(k)[0])) attrIn.get(k).setText("99");
            }), weight(8));
            abBox.addView(abActions, lp(0, 10, 0, 0));
            abBox.addView(text("Form (#33) tidak diubah, sama seperti editor lama.", 11, MUTED, false), lp(0, 8, 0, 0));

            // ---------- Impor pesdb: tombol + logika (butuh semua kolom form di atas)
            Button impBtn = wideButton("Baca & isi dari pesdb", false, null);
            imp.addView(impBtn, lp(0, 10, 0, 0));
            imp.addView(text("Mengisi form (ukuran, posisi, gaya bermain, skill, kemampuan), lalu tekan Simpan. "
                    + "Nama dan ID kartu di save tidak diubah. Foto kartu diambil dari pesdb.", 11, MUTED, false), lp(0, 8, 0, 0));
            impBtn.setOnClickListener(v -> {
                final String raw = impIn.getText().toString().trim();
                if (raw.isEmpty()) { toast("Tempel link pesdb.net dulu"); return; }
                impBtn.setEnabled(false);
                toast("Membaca pesdb…");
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
                        if (fErr != null) { toast(fErr); return; }
                        final PesdbPlan pl = PesdbPlan.build(PesdbParser.parse(fHtml),
                                GameData.SKILL_NAMES.keySet(), GameData.PLAY_STYLE_ATTACK.keySet(),
                                GameData.PLAY_STYLE_DEFENCE.keySet(), GameData.NATIONS.keySet());
                        if (!pl.hasData()) { toast("Tidak ada data pemain di sana. Pastikan itu link halaman pemain pesdb."); return; }
                        new KxDialog(a)
                                .setTitle("Isi dari pesdb?")
                                .setMessage(pl.summary())
                                .setNegativeButton("Batal", null)
                                .setPositiveButton("Terapkan", (d, w) -> {
                                    try {
                                        applyPesdb(pl, p, main, paintFits[0], height, weightIn, ovr, nat, natIds, foot,
                                                style1, style2, ps1, ps2, skills, paintSkills, attrIn, attrIdx);
                                    } catch (Exception e) { toast(msg(e)); return; }
                                    toast("Form terisi. Periksa lalu tekan Simpan.");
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
                                            if (done) { photo.reload(); toast("Foto kartu dipasang"); }
                                            else toast("Foto tidak ditemukan; siluet tetap dipakai");
                                        });
                                    }).start();
                                }).show();
                    });
                }).start();
            });

            // ---------- Kesehatan
            LinearLayout hBox = section(page, "KESEHATAN");
            boolean injured = r.isInjured(card);
            hBox.addView(text((injured ? "Cedera" : "Fit") + " · kelelahan " + r.fatigue(card), 13, injured ? KxUi.RED : TEXT, true));
            hBox.addView(wideButton("Pulihkan pemain ini", true, () -> {
                try { repo().healOne(card); toast("Dipulihkan"); } catch (Exception e) { toast(msg(e)); }
            }), lp(0, 8, 0, 0));

            page.addView(text("Simpan menulis perubahan ke save aktif. Ekspor save dari Beranda untuk membuat file .Xsave.", 11, MUTED, false), lp(0, 4, 0, 0));

            Runnable doSave = () -> {
                try {
                    String nm = name.getText().toString().trim();
                    int ageV = num(age, "Umur");
                    if (ageV < 16) throw new IllegalArgumentException("Umur minimal 16");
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
                    boolean nameChanged = !nm.isEmpty() && !nm.equals(originalName);
                    if (nameChanged) {
                        if (nm.length() > 64) throw new IllegalArgumentException("Nama maksimal 64 karakter");
                        JSONObject rec = r.worldRecord(card);
                        if (rec != null && rec.has("name")) { rec.put("name", nm); r.commitMeta(r.worldKeyOf(card)); }
                        else p.put("name", nm);
                    }
                    String numRaw = number.getText().toString().trim();
                    NativeCareerRepository rr = repo();
                    if (!p.toString().equals(originalJson)) rr.writePlayer(index, p);
                    String swapped = null;
                    if (!numRaw.isEmpty()) {
                        int n = Integer.parseInt(numRaw);
                        if (n != originalNumber) swapped = rr.setUniformNumber(index, n);
                    }
                    rr.syncWorld(index);
                    toast(swapped == null ? "Pemain disimpan" : "Pemain disimpan · nomor ditukar dengan " + swapped);
                    closeEditor();
                } catch (Exception e) {
                    toast("Gagal menyimpan: " + msg(e));
                }
            };
            save.setOnClickListener(v -> doSave.run());
            cancel.setOnClickListener(v -> closeEditor());
            attachStickyBar(page, bar);
        } catch (Exception e) {
            toast("Editor pemain tidak dapat dibuka: " + msg(e));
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
        wrap.setPadding(dp(16), dp(18), dp(16), dp(12));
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
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView l = text(label + (modified ? " •" : ""), 12, modified ? ACCENT : TEXT, false);
        row.addView(l, new LinearLayout.LayoutParams(0, -2, 1.3f));
        SeekBar bar = new SeekBar(a);
        bar.setMax(NativeCareerRepository.ATTR_MAX);
        bar.setProgress(Math.max(0, Math.min(NativeCareerRepository.ATTR_MAX, value)));
        bar.setProgressTintList(ColorStateList.valueOf(ACCENT));
        bar.setThumbTintList(ColorStateList.valueOf(ACCENT));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(mix(TEXT, BG, 0.18f)));
        row.addView(bar, new LinearLayout.LayoutParams(0, -2, 1.6f));
        EditText in = new EditText(a);
        in.setInputType(InputType.TYPE_CLASS_NUMBER);
        in.setSingleLine(true);
        in.setText(String.valueOf(value));
        styleInput(in);
        in.setMinHeight(dp(44));
        in.setMinimumHeight(dp(44));
        in.setPadding(dp(4), dp(6), dp(4), dp(6));
        in.setGravity(Gravity.CENTER);
        in.setTextSize(14);
        in.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        row.addView(in, new LinearLayout.LayoutParams(dp(56), -2));
        final boolean[] sync = {false};
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (fromUser && !sync[0]) { sync[0] = true; in.setText(String.valueOf(progress)); sync[0] = false; }
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        in.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                if (sync[0]) return;
                try { sync[0] = true; bar.setProgress(Math.max(0, Math.min(NativeCareerRepository.ATTR_MAX, Integer.parseInt(s.toString().trim())))); }
                catch (NumberFormatException ignored) { }
                finally { sync[0] = false; }
            }
        });
        parent.addView(row, lp(0, 3, 0, 3));
        return in;
    }

    /** Terapkan hasil pesdb ke data pemain dan kolom form. ID kartu & nama di save tidak disentuh. */
    private void applyPesdb(PesdbPlan pl, JSONObject p, Spinner main, Runnable repaintFits,
                            EditText height, EditText weightIn, EditText ovr, Spinner nat, List<Integer> natIds,
                            Spinner foot, Spinner style1, Spinner style2, List<Integer> ps1, List<Integer> ps2,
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
        List<String> keys = new ArrayList<>(GameData.SKILL_NAMES.keySet());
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
                    String nm = r.displayName(i);
                    String[] parts = nm.trim().split("\\s+");
                    t.name = parts[parts.length - 1];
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
            pitch.setTokens(tokens);
            pitch.setListener(new PitchView.Listener() {
                @Override public void onSlotTapped(int slot) {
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
            page.addView(pitch, lp(0, 0, 0, 8));
            page.addView(text("Tahan pemain di lapangan untuk menjadikannya kapten. Ketuk pemain cadangan di bawah lalu pemain di lapangan untuk menukar.", 11, MUTED, false), lp(0, 0, 0, 12));

            LinearLayout bench = section(page, "CADANGAN & RESERVE");
            List<Integer> others = new ArrayList<>();
            java.util.HashSet<String> starters = new java.util.HashSet<>();
            for (int s = 0; s < 11; s++) { int k = sv.listIndexOfSlot(s); if (k >= 0) starters.add(sv.cardOf(k)); }
            for (int i = 0; i < r.playerCount(); i++) if (!starters.contains(r.cardAt(i))) others.add(i);
            Collections.sort(others, (x, y) -> {
                try { return Integer.compare(slotRank(sv, r.cardAt(x)), slotRank(sv, r.cardAt(y))); }
                catch (JSONException e) { return 0; }
            });
            for (int i : others) {
                String c = r.cardAt(i);
                JSONObject p = r.player(i);
                int slot = slotRank(sv, c);
                String where = slot >= 11 && slot < 23 ? "Cadangan " + (slot - 10) : "Reserve";
                LinearLayout row = card();
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                String pos = GameData.positionName(NativeCareerRepository.param(p, 0));
                TextView chip = text(pos, 11, 0xFF0B1320, true);
                GradientDrawable g = new GradientDrawable();
                g.setColor(GameData.roleColor(pos));
                g.setCornerRadius(dp(10));
                chip.setBackground(g);
                chip.setPadding(dp(6), dp(2), dp(6), dp(2));
                row.addView(chip);
                TextView nm = text("  " + r.displayName(i) + (r.isInjured(c) ? " ⚠" : ""), 14, c.equals(pitchSelected) ? ACCENT : TEXT, true);
                row.addView(nm, new LinearLayout.LayoutParams(0, -2, 1f));
                row.addView(text(where, 11, MUTED, false));
                GradientDrawable sel = new GradientDrawable();
                sel.setColor(c.equals(pitchSelected) ? mix(ACCENT, PANEL, 0.22f) : PANEL);
                sel.setStroke(dp(1), c.equals(pitchSelected) ? ACCENT : LINE);
                sel.setCornerRadius(dp(12));
                row.setBackground(sel);
                row.setOnClickListener(v -> { pitchSelected = c.equals(pitchSelected) ? null : c; showPitch(); });
                bench.addView(row, lp(0, 0, 0, 6));
            }
            page.addView(wideButton("Skuad & formasi lengkap (slot, titik formasi)", true, () -> host.openModule("squad")), lp(0, 4, 0, 0));
        } catch (Exception e) {
            toast("Lapangan tidak bisa dibuka: " + msg(e));
        }
    }

    private static int slotRank(NativeCareerRepository.SquadView sv, String card) throws JSONException {
        for (int k = 0; k < sv.list.length(); k++) if (card.equals(sv.cardOf(k))) return sv.slotOf(k);
        return 9999;
    }

    // =================================================================== DANA

    public void showMoney() {
        if (!requireSave()) return;
        if (!VipStatus.require(host.activity(), NativeVipAccessPolicy.Feature.ADVANCED_CLUB_EDITOR)) return;
        palette();
        try {
            NativeCareerRepository r = repo();
            LinearLayout page = page("DANA", "Dana klub dan saldo pelatih");
            back = null;
            LinearLayout b = section(page, "DANA KLUB");
            b.addView(stat("Budget saat ini", "€" + nf(r.budget())));
            EditText bNew = input(b, "Nilai baru (€)", plain(r.budget()), true);
            b.addView(wideButton("Terapkan", false, () -> {
                try { repo().setBudget(Double.parseDouble(bNew.getText().toString().trim())); toast("Budget diubah"); showMoney(); }
                catch (Exception e) { toast("Gagal: " + msg(e)); }
            }), lp(0, 8, 0, 8));
            LinearLayout quick = new LinearLayout(a);
            String[] lbl = {"+100 jt", "+1 M", "+10 M", "−100 jt"};
            double[] val = {1e8, 1e9, 1e10, -1e8};
            for (int k = 0; k < lbl.length; k++) {
                final double v = val[k];
                quick.addView(smallButton(lbl[k], () -> {
                    try { repo().addBudget(v); showMoney(); } catch (Exception e) { toast(msg(e)); }
                }), weight(k == 0 ? 0 : 6));
            }
            b.addView(quick);

            LinearLayout w = section(page, "SALDO PELATIH");
            w.addView(stat("Saldo saat ini", "€" + nf(r.walletBalance())));
            EditText wNew = input(w, "Saldo (€)", plain(r.walletBalance()), true);
            w.addView(wideButton("Terapkan", false, () -> {
                try { repo().setWalletBalance(Double.parseDouble(wNew.getText().toString().trim())); toast("Saldo pelatih diubah"); showMoney(); }
                catch (Exception e) { toast("Gagal: " + msg(e)); }
            }), lp(0, 8, 0, 0));
            page.addView(wideButton("Keuangan & riwayat transaksi", true, () -> host.openModule("finance")), lp(0, 4, 0, 0));
        } catch (Exception e) {
            toast("Dana tidak bisa dibaca: " + msg(e));
        }
    }

    // =================================================================== PELATIH

    public void showCoach() {
        if (!requireSave()) return;
        palette();
        try {
            NativeCareerRepository r = repo();
            JSONObject c = r.coach();
            LinearLayout page = page("PELATIH", c.optString("name", "Pelatih"));
            back = null;
            LinearLayout box = section(page, "DATA PELATIH");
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
                try {
                    NativeCareerRepository rr = repo();
                    if (!name.getText().toString().trim().equals(c.optString("name", ""))) rr.setCoachName(name.getText().toString());
                    for (int k = 0; k < keys.size(); k++) rr.setCoachAttribute(keys.get(k), bars.get(k).getProgress());
                    toast("Pelatih disimpan");
                    showCoach();
                } catch (Exception e) { toast("Gagal: " + msg(e)); }
            }), lp(0, 14, 0, 0));
            box.addView(wideButton("Maksimalkan semua (90)", true, () -> {
                try { repo().maxCoach(); toast("Semua atribut pelatih 90"); showCoach(); } catch (Exception e) { toast(msg(e)); }
            }), lp(0, 8, 0, 0));
            LinearLayout w = section(page, "DOMPET");
            w.addView(stat("Saldo pelatih", "€" + nf(r.walletBalance())));
            JSONObject emp = c.optJSONObject("employment");
            if (emp != null) w.addView(text("Kontrak kerja: " + shortJson(emp), 11, MUTED, false), lp(0, 8, 0, 0));
        } catch (Exception e) {
            toast("Data pelatih tidak bisa dibaca: " + msg(e));
        }
    }

    private static String coachLabel(String k) {
        switch (k) {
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
                        + (sc == null ? "" : " · Top skor " + sc.optString("name") + " (" + sc.optInt("n") + ")"), 11, MUTED, false), lp(0, 4, 0, 8));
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
                    g.setCornerRadius(dp(12));
                    chip.setBackground(g);
                    chip.setPadding(dp(10), dp(5), dp(10), dp(5));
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

    /** Cadangan otomatis privat (gzip). Menyimpan 3 cadangan terbaru. */
    public void backup(String reason) throws Exception {
        byte[] bytes = SaveFileCodec.toGzipBytes(host.save());
        File f = new File(backupDir(), "KeeyX-" + reason + "-" + System.currentTimeMillis() + ".json.gz");
        try (FileOutputStream out = new FileOutputStream(f)) { out.write(bytes); }
        File[] all = backupDir().listFiles();
        if (all != null && all.length > 3) {
            Arrays.sort(all, (x, y) -> Long.compare(y.lastModified(), x.lastModified()));
            for (int k = 3; k < all.length; k++) //noinspection ResultOfMethodCallIgnored
                all[k].delete();
        }
    }

    public void restoreBackup() {
        File[] all = backupDir().listFiles();
        if (all == null || all.length == 0) { toast("Belum ada cadangan"); return; }
        Arrays.sort(all, (x, y) -> Long.compare(y.lastModified(), x.lastModified()));
        File latest = all[0];
        new KxDialog(a)
                .setTitle("Pulihkan cadangan?")
                .setMessage(latest.getName() + "\n\nSave aktif diganti dengan isi cadangan ini (belum ditulis ke file sampai Anda ekspor).")
                .setNegativeButton("Batal", null)
                .setPositiveButton("Pulihkan", (d, w) -> {
                    try (FileInputStream in = new FileInputStream(latest)) {
                        SaveFileCodec.SaveDocument doc = SaveFileCodec.read(in);
                        doc.markDirty();
                        host.loadDocument(doc);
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
        box.setPadding(dp(16), dp(16), dp(16), dp(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(PANEL);
        bg.setStroke(dp(1), LINE);
        bg.setCornerRadius(dp(14));
        box.setBackground(bg);
        return box;
    }

    private View stat(String label, String value) {
        LinearLayout s = new LinearLayout(a);
        s.setOrientation(LinearLayout.VERTICAL);
        s.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(mix(BG, PANEL, 0.5f));
        bg.setCornerRadius(dp(12));
        s.setBackground(bg);
        TextView lb = text(label.toUpperCase(Locale.ROOT), 9.5f, MUTED, true);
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
        TextView t = text(label.toUpperCase(Locale.ROOT), 10, MUTED, true);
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
        LinearLayout row = new LinearLayout(a);
        for (int k = 0; k < cells.length; k++) row.addView(cells[k], weight(k == 0 ? 0 : 10));
        return row;
    }

    private void styleInput(EditText in) {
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
        idle.setCornerRadius(dp(12));
        GradientDrawable focus = new GradientDrawable();
        focus.setColor(mix(ACCENT, fill, 0.06f));
        focus.setStroke(dp(2), ACCENT);
        focus.setCornerRadius(dp(12));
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
        bg.setCornerRadius(dp(12));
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

    private int dp(float v) { return (int) (v * a.getResources().getDisplayMetrics().density + 0.5f); }

    private void toast(String m) { Toast.makeText(a, m, Toast.LENGTH_SHORT).show(); }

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
