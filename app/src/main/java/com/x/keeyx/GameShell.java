package com.keey.x;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

/**
 * Kerangka aplikasi KeeyX "Matchday": dock melayang (vertikal di lanskap, mendatar di potret),
 * tab berbentuk pil, papan status bergaya LED. Orientasi dipilih lewat tombol di aplikasi
 * (tidak bergantung pada rotasi otomatis sistem) dan diingat.
 */
public final class GameShell {
    public interface Host {
        Activity activity();
        SaveFileCodec.SaveDocument save();
        int[] colors();
        /** Pasang root view ke Activity tanpa dialihkan ke area konten. */
        void installRoot(View root);
        void openSave();
        void exportSave();
    }

    /** Pembuat isi tab. Mengembalikan View, atau null bila layar lama memasang dirinya sendiri. */
    public interface Renderer { View render(String section, String tab); }

    public static final String PREFS = "keeyx_prefs";
    public static final String PREF_ORIENTATION = "kx_orientation";
    public static final String[][] SECTIONS = {
            {"home", "Beranda", "home"},
            {"club", "Klub", "club"},
            {"transfer", "Transfer", "transfer"},
            {"dev", "Perkembangan", "dev"},
            {"finance", "Keuangan", "finance"},
            {"coach", "Pelatih", "coach"},
            {"season", "Musim", "season"},
            {"editor", "Editor", "editor"},
            {"settings", "Pengaturan", "settings"}};
    private static final String[] PORTRAIT_NAV = {"home", "club", "season", "editor"};

    private final Host host;
    private final Activity a;
    private Renderer renderer;
    private KxUi ui;
    private String section = "home", tab = null;
    private View root;
    private FrameLayout content;
    private View currentContent;
    private boolean currentRebuildable;
    /** true bila konten aktif adalah isi utama tab (termasuk layar lama yang dibuka oleh tab itu). */
    private boolean currentTabRoot;
    private boolean rendering;
    private boolean landscape;
    private TextView exportTitle;
    private View exportDot;
    private KxIconView exportIcon;

    public GameShell(Host host) {
        this.host = host;
        this.a = host.activity();
    }

    public void setRenderer(Renderer r) { this.renderer = r; }

    public View root() { return root; }

    public boolean isLandscape() { return landscape; }

    public KxUi ui() { return ui; }

    public String section() { return section; }

    public String tab() { return tab; }

    // ------------------------------------------------------------------ orientasi

    /** Terapkan orientasi tersimpan (default potret). Dipanggil sebelum setContentView. */
    public static void applySavedOrientation(Activity a) {
        String o = a.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(PREF_ORIENTATION, "portrait");
        a.setRequestedOrientation("landscape".equals(o)
                ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
    }

    /** Tombol putar: ganti potret ↔ lanskap tanpa perlu rotasi otomatis sistem. */
    public void toggleOrientation() {
        SharedPreferences p = a.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean toLandscape = !landscape;
        p.edit().putString(PREF_ORIENTATION, toLandscape ? "landscape" : "portrait").apply();
        a.setRequestedOrientation(toLandscape
                ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
    }

    /** Dipanggil dari onConfigurationChanged: bangun ulang kerangka, pertahankan isi bila perlu. */
    public void onConfigurationChanged() {
        boolean nowLand = a.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        if (nowLand == landscape && root != null) return;
        View keep = currentRebuildable ? null : currentContent;
        if (keep != null && keep.getParent() instanceof ViewGroup) ((ViewGroup) keep.getParent()).removeView(keep);
        buildChrome();
        if (keep != null) attachContent(keep, false);
        else renderCurrent();
    }

    private void applySystemBars() {
        Window w = a.getWindow();
        w.setStatusBarColor(ui.lite ? ui.BG : KxUi.mix(ui.ACCENT, ui.BG, 0.10f));
        w.setNavigationBarColor(ui.BG);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = w.getInsetsController();
            if (c != null) {
                if (landscape) {
                    c.hide(WindowInsets.Type.systemBars());
                    c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                } else {
                    c.show(WindowInsets.Type.systemBars());
                }
            }
        } else {
            int flags = landscape
                    ? (View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                       | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE)
                    : 0;
            w.getDecorView().setSystemUiVisibility(flags);
        }
    }

    // ------------------------------------------------------------------ navigasi

    public void open(String sectionKey, String tabKey) {
        section = sectionKey == null ? "home" : sectionKey;
        String[] tabs = tabs(section);
        tab = tabKey != null ? tabKey : tabs[0];
        buildChrome();
        renderCurrent();
    }

    public void openTab(String tabKey) { open(section, tabKey); }

    /** Tampilkan ulang tab aktif (setelah data berubah). */
    public void refresh() {
        buildChrome();
        renderCurrent();
    }

    private void renderCurrent() {
        View v;
        rendering = true;
        try {
            v = renderer == null ? null : renderer.render(section, tab);
        } finally {
            rendering = false;
        }
        if (v != null) attachContent(v, true);
    }

    /** Konten dari layar lama/sub-layar (dipanggil lewat setContentView Activity). */
    public void showExternal(View v) { attachContent(v, false); }

    private void attachContent(View v, boolean rebuildable) {
        if (content == null) buildChrome();
        if (v.getParent() instanceof ViewGroup && v.getParent() != content) ((ViewGroup) v.getParent()).removeView(v);
        content.removeAllViews();
        content.addView(v, new FrameLayout.LayoutParams(-1, -1));
        currentContent = v;
        currentRebuildable = rebuildable;
        currentTabRoot = rebuildable || rendering;
        refreshStatus();
    }

    /** Tombol Kembali Android. */
    public boolean handleBack() {
        // Sub-layar (mis. editor pemain dari tabel) kembali ke tabnya; layar utama tab lanjut ke tab pertama/Beranda.
        if (!currentTabRoot) { open(section, tab); return true; }
        String[] tabs = tabs(section);
        if (tab != null && !tab.equals(tabs[0])) { open(section, tabs[0]); return true; }
        if (!"home".equals(section)) { open("home", null); return true; }
        return false;
    }

    public static String[] tabs(String section) {
        switch (section) {
            case "club": return new String[]{"Ikhtisar", "Skuad", "Pemain", "Kontrak", "Penghargaan"};
            case "transfer": return new String[]{"Pasar", "Kontrak"};
            case "dev": return new String[]{"Catatan", "Akademi", "Latihan"};
            case "finance": return new String[]{"Ikhtisar", "Gaji", "Dana", "Riwayat"};
            case "coach": return new String[]{"Profil", "Dompet"};
            case "season": return new String[]{"Klasemen", "Jadwal", "Statistik", "Liga", "Eropa"};
            case "editor": return new String[]{"Pemain", "Aksi cepat", "Formasi", "Bersihkan"};
            case "settings": return new String[]{"Umum", "Save", "VIP", "Tampilan", "Data Pack", "Mod PES", "Tema", "Musik", "Akun", "Wallet"};
            default: return new String[]{"Ikhtisar"};
        }
    }

    public static String sectionLabel(String key) {
        for (String[] s : SECTIONS) if (s[0].equals(key)) return s[1];
        return key;
    }

    private static String sectionIcon(String key) {
        for (String[] s : SECTIONS) if (s[0].equals(key)) return s[2];
        return "home";
    }

    // ------------------------------------------------------------------ kerangka

    private void buildChrome() {
        ui = new KxUi(a, host.colors());
        a.getWindow().setStatusBarColor(ui.BG);
        a.getWindow().setNavigationBarColor(ui.BG);
        landscape = a.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        content = new FrameLayout(a);
        // Potret: sisakan ruang untuk dock melayang supaya layar lama pun tidak tertutup.
        if (!landscape) content.setPadding(0, 0, 0, ui.dp(86));
        root = landscape ? buildLandscape() : buildPortrait();
        root.setBackground(ui.pageBackground());
        host.installRoot(root);
        applySystemBars();
    }

    /** Lanskap: dock vertikal melayang di kiri, bilah atas berisi tab pil, status, putar, ekspor. */
    private View buildLandscape() {
        LinearLayout row = ui.hbox();
        row.setGravity(Gravity.TOP);
        FrameLayout left = new FrameLayout(a);
        left.setPadding(ui.dp(10), ui.dp(10), ui.dp(4), ui.dp(10));
        left.addView(dock(true), new FrameLayout.LayoutParams(-1, -1));
        row.addView(left, new LinearLayout.LayoutParams(ui.dp(94), -1));

        LinearLayout main = ui.vbox();
        LinearLayout top = ui.hbox();
        top.setPadding(ui.dp(6), ui.dp(8), ui.dp(12), ui.dp(4));
        CrestView crest = new CrestView(a);
        bindMyCrest(crest);
        crest.setOnClickListener(v -> open("club", null));
        top.addView(crest, new LinearLayout.LayoutParams(ui.dp(34), ui.dp(36)));
        top.addView(tabStrip(), new LinearLayout.LayoutParams(0, ui.dp(42), 1f));
        top.addView(statusChips());
        LinearLayout.LayoutParams rb = new LinearLayout.LayoutParams(ui.dp(40), ui.dp(40));
        rb.leftMargin = ui.dp(8);
        top.addView(rotateButton(), rb);
        LinearLayout.LayoutParams eb = new LinearLayout.LayoutParams(-2, ui.dp(40));
        eb.leftMargin = ui.dp(8);
        top.addView(exportBlock(true), eb);
        main.addView(top, new LinearLayout.LayoutParams(-1, -2));
        main.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));
        row.addView(main, new LinearLayout.LayoutParams(0, -1, 1f));
        return row;
    }

    /** Potret: kepala papan skor, tab pil, dan dock melayang di bawah. */
    private View buildPortrait() {
        FrameLayout frame = new FrameLayout(a);
        LinearLayout col = ui.vbox();
        col.addView(headerBand(), new LinearLayout.LayoutParams(-1, -2));
        col.addView(tabStrip(), new LinearLayout.LayoutParams(-1, ui.dp(46)));
        col.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));
        frame.addView(col, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout.LayoutParams dl = new FrameLayout.LayoutParams(-1, ui.dp(64));
        dl.gravity = Gravity.BOTTOM;
        dl.setMargins(ui.dp(12), 0, ui.dp(12), ui.dp(12));
        frame.addView(dock(false), dl);
        return frame;
    }

    /** Header premium gaya grafis siaran: lambang di pelat bercincin, kicker musim/liga, nama klub besar. */
    private View headerBand() {
        FrameLayout band = new FrameLayout(a);
        if (!ui.lite) {
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{KxUi.mix(ui.ACCENT, ui.BG, 0.16f), ui.BG, ui.BG});
            band.setBackground(g);
        }
        LinearLayout row = ui.hbox();
        row.setPadding(ui.dp(14), ui.dp(12), ui.dp(10), ui.dp(10));
        // Pelat lambang
        row.addView(crestPlate(46));
        // Kicker + nama klub + chip status
        LinearLayout col = ui.vbox();
        col.setPadding(ui.dp(12), 0, ui.dp(8), 0);
        String[] hi = headerInfo();
        TextView kicker = ui.caps(hi[1], 9.5f, ui.ACCENT);
        kicker.setLetterSpacing(0.18f);
        kicker.setSingleLine(true);
        col.addView(kicker);
        TextView name = ui.num(hi[0], 23, ui.TEXT);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setPadding(0, ui.dp(1), 0, ui.dp(5));
        col.addView(name);
        col.addView(statusChips());
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        // Aksi
        LinearLayout actions = ui.hbox();
        actions.addView(rotateButton(), new LinearLayout.LayoutParams(ui.dp(42), ui.dp(42)));
        LinearLayout.LayoutParams eb = new LinearLayout.LayoutParams(-2, ui.dp(42));
        eb.leftMargin = ui.dp(8);
        actions.addView(exportBlock(false), eb);
        row.addView(actions);
        band.addView(row, new FrameLayout.LayoutParams(-1, -2));
        LinearLayout wrap = ui.vbox();
        wrap.addView(band, new LinearLayout.LayoutParams(-1, -2));
        wrap.addView(accentLine(), new LinearLayout.LayoutParams(-1, ui.dp(2)));
        return wrap;
    }

    private View accentLine() {
        View v = new View(a);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{ui.ACCENT, KxUi.alpha(ui.ACCENT, 0.25f), 0x00000000});
        v.setBackground(g);
        return v;
    }

    /** Lambang klub dalam pelat bersudut bulat dengan cincin aksen. */
    private View crestPlate(int sizeDp) {
        FrameLayout plate = new FrameLayout(a);
        plate.setBackground(ui.rect(KxUi.alpha(0xFFFFFFFF, 0.05f), 13, KxUi.alpha(ui.ACCENT, 0.5f)));
        CrestView crest = new CrestView(a);
        bindMyCrest(crest);
        int inner = Math.round(sizeDp * 0.76f);
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(ui.dp(inner), ui.dp(inner));
        cl.gravity = Gravity.CENTER;
        plate.addView(crest, cl);
        plate.setOnClickListener(v -> open("club", null));
        plate.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(sizeDp), ui.dp(sizeDp)));
        return plate;
    }

    /** {nama klub, "MUSIM N · LIGA"}. */
    private String[] headerInfo() {
        SaveFileCodec.SaveDocument d = host.save();
        if (d == null) return new String[]{"KeeyX", "SAVE EDITOR"};
        try {
            SeasonData sd = SeasonData.of(NativeCareerRepository.of(d));
            return new String[]{sd.clubName(sd.myTeam()), "Musim " + sd.season() + " · " + sd.myLeagueName()};
        } catch (Exception e) {
            return new String[]{"KeeyX", ""};
        }
    }

    /** Dock melayang berbentuk pil (vertikal di lanskap, mendatar di potret). */
    private View dock(boolean vertical) {
        LinearLayout items = vertical ? ui.vbox() : ui.hbox();
        items.setGravity(Gravity.CENTER);
        int pad = ui.dp(6);
        items.setPadding(pad, pad, pad, pad);
        if (vertical) {
            for (String[] s : SECTIONS) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, ui.dp(58));
                lp.bottomMargin = ui.dp(4);
                items.addView(dockItem(s[0], s[1], s[2], false, true), lp);
            }
        } else {
            for (String key : PORTRAIT_NAV) items.addView(dockItem(key, sectionLabel(key), sectionIcon(key), false, false), new LinearLayout.LayoutParams(0, -1, 1f));
            items.addView(dockItem("menu", "Menu", "menu", true, false), new LinearLayout.LayoutParams(0, -1, 1f));
        }
        View holder;
        if (vertical) {
            ScrollView sv = new ScrollView(a);
            sv.setVerticalScrollBarEnabled(false);
            sv.addView(items, new ScrollView.LayoutParams(-1, -2));
            holder = sv;
        } else {
            holder = items;
        }
        holder.setBackground(ui.rect(KxUi.alpha(ui.PANEL2, ui.lite ? 1f : 0.96f), 28, ui.LINE));
        if (!ui.lite) holder.setElevation(ui.dp(10));
        return holder;
    }

    private View dockItem(String key, String label, String icon, boolean menu, boolean vertical) {
        boolean on = menu ? !isPortraitNav(section) : key.equals(section);
        LinearLayout item = ui.vbox();
        item.setGravity(Gravity.CENTER);
        if (on) item.setBackground(ui.rect(KxUi.alpha(ui.ACCENT, 0.22f), 22, 0));
        KxIconView ic = new KxIconView(a, icon, on ? ui.ACCENT : ui.MUTED);
        item.addView(ic, new LinearLayout.LayoutParams(ui.dp(22), ui.dp(22)));
        TextView t = ui.single(menu && on ? sectionLabel(section) : label, vertical ? 9f : 10f, on ? ui.TEXT : ui.MUTED, on);
        t.setGravity(Gravity.CENTER);
        t.setPadding(ui.dp(2), ui.dp(4), ui.dp(2), 0);
        item.addView(t, new LinearLayout.LayoutParams(-1, -2));
        item.setContentDescription(label);
        item.setOnClickListener(v -> { if (menu) showMenu(); else open(key, null); });
        return item;
    }

    private static boolean isPortraitNav(String key) {
        for (String k : PORTRAIT_NAV) if (k.equals(key)) return true;
        return false;
    }

    private void showMenu() {
        LinearLayout grid = ui.vbox();
        grid.setPadding(ui.dp(14), ui.dp(16), ui.dp(14), ui.dp(8));
        grid.setBackground(ui.card(ui.PANEL, 18));
        grid.addView(ui.header("MENU", null));
        LinearLayout row = null;
        int i = 0;
        final AlertDialog[] dialog = new AlertDialog[1];
        for (String[] s : SECTIONS) {
            if (i % 3 == 0) { row = ui.hbox(); grid.addView(row, ui.margins(0, 0, 0, 8)); }
            LinearLayout tile = ui.vbox();
            tile.setGravity(Gravity.CENTER);
            boolean on = s[0].equals(section);
            tile.setBackground(ui.rect(on ? KxUi.alpha(ui.ACCENT, 0.24f) : ui.PANEL2, 16, on ? ui.ACCENT : ui.LINE));
            tile.setPadding(ui.dp(6), ui.dp(14), ui.dp(6), ui.dp(12));
            tile.addView(new KxIconView(a, s[2], on ? ui.ACCENT : ui.TEXT), new LinearLayout.LayoutParams(ui.dp(26), ui.dp(26)));
            TextView t = ui.single(s[1], 11, ui.TEXT, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, ui.dp(7), 0, 0);
            tile.addView(t, new LinearLayout.LayoutParams(-1, -2));
            final String key = s[0];
            tile.setOnClickListener(v -> { if (dialog[0] != null) dialog[0].dismiss(); open(key, null); });
            row.addView(tile, ui.weight(1f, i % 3 == 0 ? 0 : 8));
            i++;
        }
        dialog[0] = new AlertDialog.Builder(a).setView(grid).create();
        dialog[0].show();
        if (dialog[0].getWindow() != null) dialog[0].getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
    }

    /** Tab berbentuk pil; tab aktif terisi warna klub transparan. */
    private View tabStrip() {
        LinearLayout tabsRow = ui.hbox();
        tabsRow.setPadding(ui.dp(10), 0, ui.dp(10), 0);
        for (String t : tabs(section)) {
            boolean on = t.equals(tab);
            TextView tv = ui.single(t, 13, on ? ui.TEXT : ui.MUTED, on);
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(ui.dp(14), ui.dp(7), ui.dp(14), ui.dp(7));
            if (on) tv.setBackground(ui.rect(KxUi.alpha(ui.ACCENT, 0.24f), 16, KxUi.alpha(ui.ACCENT, 0.6f)));
            tv.setOnClickListener(v -> open(section, t));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = ui.dp(4);
            lp.gravity = Gravity.CENTER_VERTICAL;
            tabsRow.addView(tv, lp);
        }
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setFillViewport(true);
        hs.addView(tabsRow, new HorizontalScrollView.LayoutParams(-2, -1));
        return hs;
    }

    private View statusChips() {
        LinearLayout box = ui.hbox();
        if (VipStatus.active(a)) {
            TextView vip = ui.chip("VIP", KxUi.INK, KxUi.GOLD);
            vip.setOnClickListener(v -> open("settings", "VIP"));
            LinearLayout.LayoutParams vl = new LinearLayout.LayoutParams(-2, -2);
            vl.gravity = Gravity.CENTER_VERTICAL;
            vl.rightMargin = ui.dp(8);
            box.addView(vip, vl);
        }
        SaveFileCodec.SaveDocument d = host.save();
        if (d == null) return box;
        try {
            NativeCareerRepository r = NativeCareerRepository.of(d);
            JSONObject s = r.summary();
            LinearLayout pill = ui.hbox();
            pill.setBackground(ui.rect(KxUi.alpha(0xFFFFFFFF, 0.04f), 18, ui.LINE));
            pill.setPadding(ui.dp(12), ui.dp(6), ui.dp(12), ui.dp(6));
            pill.addView(ui.caps(shortLeague(SeasonData.of(r).myLeagueName()), 9.5f, ui.MUTED));
            int myRank = SeasonData.of(r).displayRank();
            TextView rk = ui.led("#" + (myRank > 0 ? String.valueOf(myRank) : "-"), 15, KxUi.LED);
            rk.setPadding(ui.dp(8), 0, 0, 0);
            pill.addView(rk);
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(Math.max(1, ui.dp(1)), ui.dp(16));
            sl.leftMargin = ui.dp(10);
            sl.rightMargin = ui.dp(10);
            pill.addView(vline(), sl);
            pill.addView(new KxIconView(a, "coin", KxUi.GOLD), new LinearLayout.LayoutParams(ui.dp(16), ui.dp(16)));
            TextView m = ui.num(KxUi.money(r.budget()), 15, KxUi.GOLD);
            m.setPadding(ui.dp(6), 0, 0, 0);
            pill.addView(m);
            pill.setOnClickListener(v -> open("finance", null));
            box.addView(pill);
        } catch (Exception ignored) { }
        return box;
    }

    private static String shortLeague(String name) {
        if (name == null) return "";
        if (name.length() <= 14) return name;
        return name.substring(0, 13) + "…";
    }

    private View vline() {
        View v = new View(a);
        v.setBackgroundColor(ui.LINE);
        return v;
    }

    private FrameLayout circleButton(String icon, String desc, int fill, int iconColor, View.OnClickListener l) {
        FrameLayout f = new FrameLayout(a);
        f.setBackground(ui.rect(fill, 22, fill == ui.ACCENT ? 0 : ui.LINE));
        KxIconView ic = new KxIconView(a, icon, iconColor);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ui.dp(22), ui.dp(22));
        lp.gravity = Gravity.CENTER;
        f.addView(ic, lp);
        f.setContentDescription(desc);
        f.setOnClickListener(l);
        return f;
    }

    private View rotateButton() {
        return circleButton("rotate", landscape ? "Ubah ke potret" : "Ubah ke lanskap",
                KxUi.alpha(0xFFFFFFFF, 0.05f), ui.TEXT, v -> toggleOrientation());
    }

    /** Tombol ekspor/buka save. Titik kuning = ada perubahan yang belum diekspor. */
    private View exportBlock(boolean wide) {
        FrameLayout f;
        View.OnClickListener click = v -> { if (host.save() == null) host.openSave(); else host.exportSave(); };
        if (!wide) {
            f = circleButton("export", "Ekspor save", ui.ACCENT, ui.ON_ACCENT, click);
            exportIcon = (KxIconView) f.getChildAt(0);
            exportTitle = null;
        } else {
            f = new FrameLayout(a);
            LinearLayout b = ui.hbox();
            b.setBackground(ui.rect(ui.ACCENT, 22, 0));
            b.setPadding(ui.dp(14), 0, ui.dp(18), 0);
            exportIcon = new KxIconView(a, "export", ui.ON_ACCENT);
            b.addView(exportIcon, new LinearLayout.LayoutParams(ui.dp(20), ui.dp(20)));
            exportTitle = ui.single("", 13.5f, ui.ON_ACCENT, true);
            exportTitle.setPadding(ui.dp(8), 0, 0, 0);
            b.addView(exportTitle);
            f.addView(b, new FrameLayout.LayoutParams(-2, -1));
            f.setOnClickListener(click);
            f.setContentDescription("Ekspor save");
        }
        exportDot = new View(a);
        exportDot.setBackground(new KxUi.Badge(KxUi.YELLOW, ui.BG, Math.max(1.5f, ui.dp(2))));
        FrameLayout.LayoutParams dl = new FrameLayout.LayoutParams(ui.dp(12), ui.dp(12));
        dl.gravity = Gravity.TOP | Gravity.END;
        f.addView(exportDot, dl);
        refreshStatus();
        return f;
    }

    /** Perbarui tombol ekspor (ikon/teks dan titik perubahan). */
    public void refreshStatus() {
        SaveFileCodec.SaveDocument d = host.save();
        if (exportIcon != null) exportIcon.setIcon(d == null ? "open" : "export");
        if (exportTitle != null) exportTitle.setText(Lang.t(d == null ? "Buka save" : "Ekspor"));
        if (exportDot != null) exportDot.setVisibility(d != null && d.hasUnexportedChanges() ? View.VISIBLE : View.GONE);
    }

    private void bindMyCrest(CrestView crest) {
        SaveFileCodec.SaveDocument d = host.save();
        if (d == null) { crest.setClub(-1, "KeeyX"); return; }
        try {
            NativeCareerRepository r = NativeCareerRepository.of(d);
            SeasonData sd = SeasonData.of(r);
            ClubCrests.get(a).bind(crest, sd.myTeam(), sd.clubName(sd.myTeam()));
        } catch (Exception e) {
            crest.setClub(-1, "KeeyX");
        }
    }

    /** {nama klub, "Liga · Musim N"} */
    private String[] clubIdentity() {
        SaveFileCodec.SaveDocument d = host.save();
        if (d == null) return new String[]{"KeeyX", "Your Football Save, Your Control."};
        try {
            SeasonData sd = SeasonData.of(NativeCareerRepository.of(d));
            String sub = (VipStatus.active(a) ? "VIP · " : "") + sd.myLeagueName() + " · Musim " + sd.season() + " · " + KxUi.money(NativeCareerRepository.of(d).budget());
            return new String[]{sd.clubName(sd.myTeam()), sub};
        } catch (Exception e) {
            return new String[]{"KeeyX", ""};
        }
    }

}
