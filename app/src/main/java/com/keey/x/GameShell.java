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
import android.widget.GridLayout;
import android.widget.ImageView;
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
        /** Tombol ID di header (index.html #btnLang). */
        void languagePicker();
    }

    /** Pembuat isi tab. Mengembalikan View, atau null bila layar lama memasang dirinya sendiri. */
    public interface Renderer { View render(String section, String tab); }

    private static final String KEEYX_SLOGAN = "Your Football, Your Control.";
    public static final String PREFS = "keeyx_prefs";
    public static final String PREF_ORIENTATION = "kx_orientation";
    /** Last valid world selection; does not contain or mutate any world data. */
    public static final String PREF_LAST_WORLD = "kx_last_world";
    /** Sembilan halaman utama KeeyX; rute legacy tetap tersedia untuk modul internal. */
    public static final String[][] SECTIONS = {
            {"home", "Beranda KeeyX", "home"},
            {"ml", "X Legacy", "trophy"},
            {"league", "X League", "trophy"},
            {"majesty", "X Majesty", "starf"},
            {"players", "Pemain", "person"},
            {"database", "Database", "open"},
            {"mods", "Mod & Aset", "editor"},
            {"tactics", "Taktik", "pitch"},
            {"settings", "Pengaturan", "settings"},
            {"club", "Klub", "club"},
            {"transfer", "Transfer", "transfer"},
            {"dev", "Perkembangan", "dev"},
            {"finance", "Keuangan", "finance"},
            {"coach", "Pelatih", "coach"},
            {"season", "Musim", "season"},
            {"editor", "Editor", "editor"},
            {"hist", "Sejarah", "starf"}};
    /** Navigasi primer menuju sembilan halaman mandiri. */
    private static final String[][] NAV = {
            {"home", "Beranda", "home"},
            {"ml", "X Legacy", "trophy"},
            {"league", "X League", "trophy"},
            {"majesty", "X Majesty", "starf"},
            {"players", "Pemain", "person"},
            {"database", "Database", "open"},
            {"mods", "Mod & Aset", "editor"},
            {"tactics", "Taktik", "pitch"},
            {"settings", "Lainnya", "settings"}};
    public static String[] primaryNavigationKeys() {
        String[] keys = new String[NAV.length];
        for (int i = 0; i < NAV.length; i++) keys[i] = NAV[i][0];
        return keys;
    }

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
    // Safe-area insets are placed inside the header (so its background reaches behind the status bar)
    // and around the shell root (so the dock stays clear of Android system gestures/navigation.
    private View insetHeader;
    private int insetHeaderBaseTop;
    private int headerTopInset;

    public GameShell(Host host) {
        this.host = host;
        this.a = host.activity();
    }

    public void setRenderer(Renderer r) { this.renderer = r; }

    /** Tombol "Lanjut" Master League (mainkan pekan berikutnya), dipasang GameScreens. */
    public Runnable mlNext;

    public View root() { return root; }

    public boolean isLandscape() { return landscape; }

    /** Measured width available to page content, excluding the landscape navigation rail. */
    public int availableContentWidthPx() {
        if (content != null && content.getWidth() > 0) return content.getWidth();
        int fallback = Math.max(1, viewportWidthPx());
        if (landscape && ui != null) fallback -= ui.dp(78);
        if (root != null) fallback -= root.getPaddingLeft() + root.getPaddingRight();
        return Math.max(1, fallback);
    }

    /** Measured vertical space available to the active page (not the full device display). */
    public int availableContentHeightPx() {
        if (content != null && content.getHeight() > 0) return content.getHeight();
        return Math.max(1, viewportHeightPx());
    }

    private int viewportWidthPx() {
        View decor = a.getWindow() == null ? null : a.getWindow().getDecorView();
        int width = decor == null ? 0 : decor.getWidth();
        return width > 0 ? width : a.getResources().getDisplayMetrics().widthPixels;
    }

    private int viewportHeightPx() {
        View decor = a.getWindow() == null ? null : a.getWindow().getDecorView();
        int height = decor == null ? 0 : decor.getHeight();
        return height > 0 ? height : a.getResources().getDisplayMetrics().heightPixels;
    }

    public KxUi ui() { return ui; }

    public String section() { return section; }

    public String tab() { return tab; }

    // ------------------------------------------------------------------ orientasi

    /** Terapkan orientasi tersimpan (default potret). Dipanggil sebelum setContentView. */
    public static void applySavedOrientation(Activity a) {
        String o = a.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(PREF_ORIENTATION, "landscape");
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
        // Screen-size changes can keep the same orientation (split-screen/freeform).
        // Rebuild the active page even when the landscape flag itself did not change.
        boolean nowLand = isLandNow();
        View keep = currentRebuildable ? null : currentContent;
        if (keep != null && keep.getParent() instanceof ViewGroup) ((ViewGroup) keep.getParent()).removeView(keep);
        buildChrome();
        if (keep != null) attachContent(keep, false);
        else renderCurrent();
    }

    /** Dipanggil lagi saat jendela dapat fokus (MIUI/HyperOS kadang memunculkan kembali bilah sistem). */
    public void reapplySystemBars() {
        if (root == null) return;
        // Pastikan mode sesuai orientasi dipulihkan setiap kali jendela mendapat fokus.
        // Warna bilah hanya diperbarui bila berubah; portrait selalu meminta system bars tampil.
        applySystemBars();
    }

    private int lastSb, lastNb;
    private boolean barsDone, barsLand, barsImmersive;

    private void applySystemBars() {
        Window w = a.getWindow();
        boolean ml = "ml".equals(section);
        // Portrait keeps Android status and navigation bars visible; landscape is immersive fullscreen.
        boolean immersive = landscape;
        int sbColor = ml ? KxMasterLeague.BG_TOP : ui.BG;
        int nbColor = ml ? KxMasterLeague.BG_BOT : landscape ? ui.BG : navBottomColor();
        // Perubahan section juga mengubah mode immersive walau orientasi tetap landscape.
        boolean firstOrChanged = !barsDone || barsLand != landscape || barsImmersive != immersive;
        if (firstOrChanged || sbColor != lastSb) w.setStatusBarColor(sbColor);
        if (firstOrChanged || nbColor != lastNb) w.setNavigationBarColor(nbColor);
        lastSb = sbColor; lastNb = nbColor;
        // Lanskap: layar penuh sampai area kamera (poni/lubang), latar KeeyX menutup seluruh layar.
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                android.view.WindowManager.LayoutParams at = w.getAttributes();
                int mode = !landscape ? android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
                        : Build.VERSION.SDK_INT >= 30 ? android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                        : android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                if (at.layoutInDisplayCutoutMode != mode) { at.layoutInDisplayCutoutMode = mode; w.setAttributes(at); }
            } catch (RuntimeException ignored) { }
        }
        Runnable bars = () -> {
            if (Build.VERSION.SDK_INT >= 30) {
                WindowInsetsController c = w.getInsetsController();
                if (c != null) {
                    if (immersive) {
                        c.hide(WindowInsets.Type.systemBars());
                        c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    } else {
                        c.show(WindowInsets.Type.systemBars());
                    }
                }
            } else {
                int flags = immersive
                        ? (View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                           | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                           | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
                        : 0;
                w.getDecorView().setSystemUiVisibility(flags);
            }
        };
        bars.run();
        // sekali lagi setelah jendela terpasang (panggilan pertama bisa diabaikan sistem); hanya saat perlu
        if (firstOrChanged || landscape) w.getDecorView().post(bars);
        barsDone = true; barsLand = landscape; barsImmersive = immersive;
        // Lanskap: isi menjauhi lubang kamera / bilah yang sedang tampil; latar tetap penuh (padding ada di root).
        if (root != null) {
            final View r = root;
            r.setOnApplyWindowInsetsListener((v, in) -> {
                int l = 0, t = 0, rt = 0, b = 0, headerTop = 0;
                if (immersive) {
                    // Lanskap: bilah sistem disembunyikan, tetapi dock tetap harus berada di luar
                    // area gestur bawah dan konten/header tidak boleh masuk ke area cutout.
                    if (Build.VERSION.SDK_INT >= 30) {
                        android.graphics.Insets cutout = in.getInsets(WindowInsets.Type.displayCutout());
                        android.graphics.Insets safe = in.getInsets(
                                WindowInsets.Type.displayCutout() | WindowInsets.Type.systemGestures());
                        l = safe.left;
                        rt = safe.right;
                        b = safe.bottom;
                        headerTop = cutout.top;
                    } else {
                        if (Build.VERSION.SDK_INT >= 28 && in.getDisplayCutout() != null) {
                            android.view.DisplayCutout dc = in.getDisplayCutout();
                            l = dc.getSafeInsetLeft();
                            headerTop = dc.getSafeInsetTop();
                            rt = dc.getSafeInsetRight();
                            b = dc.getSafeInsetBottom();
                        }
                        if (Build.VERSION.SDK_INT >= 29) {
                            android.graphics.Insets gestures = in.getSystemGestureInsets();
                            l = Math.max(l, gestures.left);
                            rt = Math.max(rt, gestures.right);
                            b = Math.max(b, gestures.bottom);
                        }
                    }
                } else if (Build.VERSION.SDK_INT >= 35) {
                    // Android 15 memaksa edge-to-edge untuk targetSdk 35. Pindahkan konten
                    // dari status/navigation bars, tetapi sisipkan inset atas ke header agar
                    // gradasi header tetap menjadi latar area status bar seperti baseline HTML.
                    android.graphics.Insets systemBarInsets = in.getInsets(
                            WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars()
                                    | WindowInsets.Type.displayCutout());
                    android.graphics.Insets topBars = in.getInsets(
                            WindowInsets.Type.statusBars() | WindowInsets.Type.displayCutout());
                    l = systemBarInsets.left;
                    rt = systemBarInsets.right;
                    b = systemBarInsets.bottom;
                    headerTop = topBars.top;
                }
                headerTopInset = headerTop;
                if (insetHeader != null) {
                    int wantedTop = insetHeaderBaseTop + headerTop;
                    if (insetHeader.getPaddingTop() != wantedTop) {
                        insetHeader.setPadding(insetHeader.getPaddingLeft(), wantedTop,
                                insetHeader.getPaddingRight(), insetHeader.getPaddingBottom());
                    }
                } else {
                    // Halaman tanpa chrome (mis. pemilih dunia) belum memiliki header untuk
                    // menampung inset status bar, jadi inset atas diterapkan langsung ke root.
                    t = headerTop;
                }
                if (v.getPaddingLeft() != l || v.getPaddingTop() != t || v.getPaddingRight() != rt || v.getPaddingBottom() != b)
                    v.setPadding(l, t, rt, b);
                return in;
            });
            r.requestApplyInsets();
        }
    }

    // ------------------------------------------------------------------ navigasi

    static String canonicalSectionKey(String key) {
        if (key == null || key.trim().isEmpty()) return "home";
        switch (key) {
            case "money": return "finance";
            case "x-legacy": case "legacy": return "ml";
            case "x-league": return "league";
            case "x-majesty": return "majesty";
            case "mod-assets": case "assets": return "mods";
            case "tactic": return "tactics";
            default: return key;
        }
    }

    /**
     * Bottom inset reserved inside the scroll/content frame. The three world pages overlay
     * their dock in portrait, so their content must stop above it. Landscape uses a left rail.
     */
    static int contentBottomInsetDp(boolean landscape, String section) {
        if (landscape) return 0;
        section = canonicalSectionKey(section);
        if ("mode-select".equals(section)) return 0;
        if ("ml".equals(section) || "league".equals(section) || "majesty".equals(section)) return 68;
        return 88;
    }

    /** First native screen to open from the primary navigation. */
    static String defaultTab(String section) {
        section = canonicalSectionKey(section);
        if ("ml".equals(section)) return "Menu";
        if ("league".equals(section) || "majesty".equals(section)) return "Beranda";
        String[] screens = tabs(section);
        return screens.length == 0 ? "Ikhtisar" : screens[0];
    }

    /** Accept only a known world route; a missing or stale value opens the selector. */
    static String startupSection(String savedWorld) {
        String route = canonicalSectionKey(savedWorld);
        return isWorldSection(route) ? route : "mode-select";
    }

    static String startupSection(Context context) {
        if (context == null) return "mode-select";
        String saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(PREF_LAST_WORLD, null);
        return startupSection(saved);
    }

    static boolean isWorldSection(String section) {
        String route = canonicalSectionKey(section);
        return "ml".equals(route) || "league".equals(route) || "majesty".equals(route);
    }

    /** Android Back from any world root returns to the world selector, never another world's home. */
    static String worldRootBackTarget(String section) {
        return isWorldSection(section) ? "mode-select" : null;
    }

    public void open(String sectionKey, String tabKey) {
        section = canonicalSectionKey(sectionKey);
        String[] tabs = tabs(section);
        tab = tabKey != null ? tabKey : defaultTab(section);
        if (isWorldSection(section)) {
            a.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString(PREF_LAST_WORLD, section).apply();
        }
        enforceOrientation();
        buildChrome();
        renderCurrent();
    }

    /** Semua area, termasuk Master League, mengikuti preferensi orientasi pengguna. */
    private void enforceOrientation() {
        applySavedOrientation(a);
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
        FrameLayout pageLayer = new FrameLayout(a);
        pageLayer.setClipChildren(false);
        pageLayer.setClipToPadding(false);
        pageLayer.addView(v, new FrameLayout.LayoutParams(-1, -1));

        // Logo klub ditampilkan pada slot header/kolom yang memang disediakan UI,
        // bukan sebagai ImageView overlay yang tampak mengambang di atas konten halaman.
        content.addView(pageLayer, new FrameLayout.LayoutParams(-1, -1));
        currentContent = v;
        currentRebuildable = rebuildable;
        currentTabRoot = rebuildable || rendering;
        refreshStatus();
    }

    /** Tombol Kembali Android. */
    public boolean handleBack() {
        // Sub-layar (mis. editor pemain dari tabel) kembali ke tab induknya terlebih dahulu.
        if ("mode-select".equals(section)) return false;
        if (!currentTabRoot) { open(section, tab); return true; }
        if ("ml".equals(section) && tab != null && !"Menu".equals(tab)) {
            open("ml", "Beranda".equals(tab) ? "Menu" : "Beranda");
            return true;
        }
        String worldBack = worldRootBackTarget(section);
        if (worldBack != null) {
            open(worldBack, null);
            return true;
        }
        String[] tabs = tabs(section);
        if (tab != null && !tab.equals(tabs[0])) { open(section, tabs[0]); return true; }
        if (!"home".equals(section)) { open("home", "Ikhtisar"); return true; }
        return false;
    }

    public static String[] tabs(String section) {
        section = canonicalSectionKey(section);
        switch (section) {
            case "club": return new String[]{"Ikhtisar", "Skuad", "Taktik", "Pemain", "Kontrak", "Penghargaan"};
            case "transfer": return new String[]{"Pasar", "Kontrak"};
            case "dev": return new String[]{"Catatan", "Akademi", "Latihan"};
            case "finance": return new String[]{"Ikhtisar", "Gaji", "Dana", "Riwayat"};
            case "coach": return new String[]{"Profil", "Dompet"};
            case "season": return new String[]{"Klasemen", "Jadwal", "Statistik", "Liga", "Eropa"};
            case "editor": return new String[]{"Pemain", "Aksi cepat", "Formasi", "Bersihkan"};
            case "settings": return new String[]{"Umum", "Kontrol", "Save", "VIP", "Tampilan", "Tema", "Aset", "Musik", "Tombol volume", "Akun", "Wallet"};
            case "database": return new String[]{"Data Pack"};
            case "mods": return new String[]{"Mod PES", "Aset 3D"};
            case "tactics": return new String[]{"Taktik"};
            case "home": return new String[]{"Ikhtisar", "Online"};
            case "mode-select": return new String[]{"Pilih Dunia"};
            case "players": return new String[]{"Pemain"};
            case "hist": return new String[]{"Riwayat", "Penghargaan"};
            case "ml": return KxMasterLeague.tabs();
            case "league": case "majesty": return new String[]{"Beranda"};
            default: return new String[]{"Ikhtisar"};
        }
    }

    public static String sectionLabel(String key) {
        String route = canonicalSectionKey(key);
        for (String[] s : SECTIONS) if (s[0].equals(route)) return s[1];
        return route;
    }

    private static String sectionIcon(String key) {
        String route = canonicalSectionKey(key);
        for (String[] s : SECTIONS) if (s[0].equals(route)) return s[2];
        return "home";
    }

    // ------------------------------------------------------------------ kerangka

    private void buildChrome() {
        ui = new KxUi(a, host.colors());
        a.getWindow().setStatusBarColor(ui.BG);
        a.getWindow().setNavigationBarColor(ui.BG);
        landscape = isLandNow();
        insetHeader = null;
        insetHeaderBaseTop = 0;
        headerTopInset = 0;
        content = new FrameLayout(a);
        // Seperti index.html: potret dan lanskap memakai kerangka yang sama (header, tab, menu bawah).
        // Di lanskap isi dibatasi 860 dp di tengah (main{max-width:860px;margin:0 auto}).
        // Only the main offline shell reserves space for its fixed bottom dock.
        // X Legacy, X League, X Majesty, and the world selector own their own chrome.
        content.setPadding(0, 0, 0, ui.dp(contentBottomInsetDp(landscape, section)));
        // Semua modul, termasuk Master League, memakai satu kerangka native yang sama
        // dengan index.html: header KeeyX, tab, konten, dan dock navigasi responsif.
        // Konten Master League tetap dirender oleh KxMasterLeague; hanya chrome duplikatnya
        // yang dilepas agar navigasi dan hierarki visual konsisten di seluruh aplikasi.
        if ("ml".equals(section)) KxMasterLeague.bindShell(this);
        root = landscape ? buildLandscape() : buildPortrait();
        root.setBackground(ui.pageBackground());
        try {
            if (KxUi.glass(a)) {
                a.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
                a.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            } else {
                a.getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
                a.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(ui.BG));
            }
        } catch (RuntimeException ignored) { }
        host.installRoot(root);
        applySystemBars();
        watchOrientation(root);
    }

    /**
     * Orientasi sebenarnya dari ukuran layar, bukan hanya Configuration.orientation: di beberapa HP (mis. MIUI)
     * nilai konfigurasi masih potret sesaat setelah diputar, sehingga kerangka potret terpasang di layar lanskap.
     */
    private Boolean measuredLand;

    private boolean isLandNow() {
        if (measuredLand != null) return measuredLand;
        boolean configuredLandscape = a.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        return ViewportOrientationPolicy.isLandscape(viewportWidthPx(), viewportHeightPx(), configuredLandscape);
    }

    /** Pengaman: bila ukuran root ternyata tidak cocok dengan kerangka yang terpasang, bangun ulang sekali. */
    private int lastRootViewportWidthPx = -1;
    private int lastRootViewportHeightPx = -1;

    private boolean isImeVisible(View view) {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                WindowInsets insets = view.getRootWindowInsets();
                if (insets != null) return insets.isVisible(WindowInsets.Type.ime());
            } catch (RuntimeException ignored) { }
        }
        android.graphics.Rect visible = new android.graphics.Rect();
        int[] location = new int[2];
        view.getWindowVisibleDisplayFrame(visible);
        view.getLocationOnScreen(location);
        int hiddenBottom = location[1] + view.getHeight() - visible.bottom;
        return hiddenBottom >= (ui == null ? 80 : ui.dp(80));
    }

    private void watchOrientation(final View r) {
        lastRootViewportWidthPx = -1;
        lastRootViewportHeightPx = -1;
        r.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int rr, int b, int ol, int ot, int orr, int ob) {
                int w = rr - l, h = b - t;
                if (w <= 0 || h <= 0 || r != root) return;
                boolean wide = w > h;
                boolean ime = isImeVisible(r);
                boolean resized = ViewportResizePolicy.requiresLayoutReflow(
                        lastRootViewportWidthPx, lastRootViewportHeightPx, w, h,
                        ui == null ? 48 : ui.dp(48), ime);
                lastRootViewportWidthPx = w;
                if (!ime) lastRootViewportHeightPx = h;
                if (wide == landscape && !resized) return;
                r.removeOnLayoutChangeListener(this);
                r.post(() -> {
                    if (r != root || rendering) return;
                    measuredLand = wide;
                    try { onConfigurationChanged(); } finally { measuredLand = null; }
                });
            }
        });
    }

    /**
     * Kerangka index.html: header sticky, isi max-width 860dp, navigasi lima tab
     * selalu horizontal di bawah pada potret maupun lanskap.
     */
    private View buildPortrait() {
        if ("ml".equals(section)) return mlChromeActive() ? buildMl() : bareMl();
        if ("mode-select".equals(section)) return bareWorldSelector();
        if ("league".equals(section) || "majesty".equals(section)) return buildIndependentWorld();
        boolean multi = tabs(section).length > 1;
        LinearLayout inner = ui.vbox();
        if (multi) inner.addView(tabStrip(), new LinearLayout.LayoutParams(-1, ui.dp(48)));

        inner.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));

        FrameLayout frame = new FrameLayout(a);
        LinearLayout col = ui.vbox();
        col.addView(headerBand(), new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams mainLp = new LinearLayout.LayoutParams(-1, 0, 1f);
        int maxW = ui.dp(860);
        int screenW = viewportWidthPx();
        // Portrait uses a readable content measure; landscape deliberately fills the full width.
        if (!landscape && screenW > maxW) {
            mainLp.width = maxW;
            mainLp.gravity = Gravity.CENTER_HORIZONTAL;
        }
        col.addView(inner, mainLp);
        frame.addView(col, new FrameLayout.LayoutParams(-1, -1));

        FrameLayout.LayoutParams navLp = new FrameLayout.LayoutParams(-1, ui.dp(60), Gravity.BOTTOM);
        frame.addView(dock(false), navLp);
        return frame;
    }

    /** Landscape: rail sembilan halaman di kiri, konten memakai seluruh lebar tersisa. */
    private View buildLandscape() {
        if ("mode-select".equals(section)) return bareWorldSelector();
        LinearLayout page = ui.hbox();
        page.setClipChildren(false);
        page.setClipToPadding(false);
        page.addView(dock(true), new LinearLayout.LayoutParams(ui.dp(78), -1));

        View destination;
        if ("ml".equals(section)) {
            destination = mlChromeActive() ? buildMl() : bareMl();
        } else if ("league".equals(section) || "majesty".equals(section)) {
            destination = buildIndependentWorld();
        } else {
            LinearLayout column = ui.vbox();
            column.addView(headerBand(), new LinearLayout.LayoutParams(-1, -2));
            LinearLayout body = ui.vbox();
            if (tabs(section).length > 1)
                body.addView(tabStrip(), new LinearLayout.LayoutParams(-1, ui.dp(48)));
            body.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));
            column.addView(body, new LinearLayout.LayoutParams(-1, 0, 1f));
            destination = column;
        }
        page.addView(destination, new LinearLayout.LayoutParams(0, -1, 1f));
        return page;
    }

    /** Mode selector berdiri sendiri; tidak memakai header, tabs, atau dock UI utama. */
    private View bareWorldSelector() {
        FrameLayout frame = new FrameLayout(a);
        frame.addView(content, new FrameLayout.LayoutParams(-1, -1));
        return frame;
    }

    /** X League dan X Majesty memakai identitas navigasi sendiri, terpisah dari chrome karier Offline. */
    private View buildIndependentWorld() {
        LinearLayout column = ui.vbox();
        column.addView(independentWorldHeader(), new LinearLayout.LayoutParams(-1, -2));
        column.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));

        FrameLayout frame = new FrameLayout(a);
        frame.addView(column, new FrameLayout.LayoutParams(-1, -1));
        if (!landscape) {
            FrameLayout.LayoutParams navLp = new FrameLayout.LayoutParams(-1, ui.dp(60), Gravity.BOTTOM);
            frame.addView(dock(false), navLp);
        }
        return frame;
    }

    private View independentWorldHeader() {
        boolean majesty = "majesty".equals(section);
        int accent = majesty ? KxUi.GOLD : ui.ACCENT;

        LinearLayout bar = ui.hbox();
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(ui.dp(16), ui.dp(9) + headerTopInset, ui.dp(16), ui.dp(9));
        bar.setBackgroundColor(ui.BG2);
        insetHeader = bar;
        insetHeaderBaseTop = ui.dp(9);

        LinearLayout identity = ui.vbox();
        identity.setGravity(Gravity.CENTER_VERTICAL);
        identity.addView(logoText(18), new LinearLayout.LayoutParams(-2, -2));
        TextView world = ui.single(majesty ? "X MAJESTY · PERINGKAT GLOBAL" : "X LEAGUE · DUNIA ONLINE",
                9.5f, accent, true);
        world.setLetterSpacing(0.08f);
        world.setPadding(0, ui.dp(2), 0, 0);
        identity.addView(world);
        TextView slogan = ui.single(KEEYX_SLOGAN, 8.5f, ui.MUTED, false);
        slogan.setSingleLine(true);
        slogan.setEllipsize(android.text.TextUtils.TruncateAt.END);
        identity.addView(slogan);
        bar.addView(identity, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView switchWorld = ui.outlineChip("GANTI DUNIA", accent);
        switchWorld.setTextSize(9.5f);
        switchWorld.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8));
        switchWorld.setOnClickListener(v -> open("mode-select", null));
        switchWorld.setContentDescription(Lang.t("Kembali ke pemilih dunia"));
        bar.addView(switchWorld, new LinearLayout.LayoutParams(-2, -2));

        View divider = new View(a);
        divider.setBackgroundColor(KxUi.alpha(ui.LINE, 0.9f));
        LinearLayout shell = ui.vbox();
        shell.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        shell.addView(divider, new LinearLayout.LayoutParams(-1, Math.max(1, ui.dp(1))));
        return shell;
    }

    // ------------------------------------------------------------------ kerangka Master League

    /** Kelompok menu samping Master League: {kunci, label, ikon, tab (dipisah koma)}. */
    private static final String[][] ML_GROUPS = {
            {"home", "Beranda", "home", "Beranda,Kotak masuk,Berita,Dewan direksi"},
            {"transfer", "Transfer", "transfer", "Transfer"},
            {"dev", "Perkembangan", "dev", "Perkembangan"},
            {"finance", "Keuangan", "finance", "Keuangan"},
            {"me", "Me", "coach", "Pelatih,Dompet,Taruhan,Kursus,Editor"},
            {"season", "Musim", "season", "Klasemen,Jadwal,Statistik,Liga,Eropa,Musim"}};

    /** Tab Klub (dibuka lewat lambang klub, bukan lewat rel): sama seperti referensi ml.zip. */
    private static final String ML_CLUB_TABS = "Klub,Skuad,Pemain,Kontrak,Penghargaan,Taktik";

    /** Nama tab di layar mengikuti referensi; kunci internal tab tidak berubah. */
    private static String mlTabLabel(String t) {
        switch (t) {
            case "Beranda": case "Klub": return "Ikhtisar";
            case "Statistik": return "Papan statistik";
            case "Eropa": return "Europe";
            case "Musim": return "Ringkasan";
            case "Pelatih": return "Beranda";
            default: return t;
        }
    }

    private static boolean isClubTab(String t) {
        if (t == null) return false;
        for (String x : ML_CLUB_TABS.split(",")) if (x.equals(t)) return true;
        return false;
    }

    private String[] mlTabsOf(int g) { return (g < 0 ? ML_CLUB_TABS : ML_GROUPS[g][3]).split(","); }

    private boolean mlChromeActive() { return host.save() != null && tab != null && !"Menu".equals(tab); }

    /** Indeks grup rel untuk tab ini; -1 berarti grup Klub (tidak ada item rel yang aktif). */
    private int mlGroupOf(String t) {
        if (isClubTab(t)) return -1;
        for (int i = 0; i < ML_GROUPS.length; i++)
            for (String x : ML_GROUPS[i][3].split(",")) if (x.equals(t)) return i;
        return 0;
    }

    /** Menu / Game baru / Simpanan: layar penuh tanpa rel dan bilah atas. */
    private View bareMl() {
        FrameLayout f = new FrameLayout(a);
        f.addView(content, new FrameLayout.LayoutParams(-1, -1));
        if (!landscape) {
            FrameLayout.LayoutParams navLp = new FrameLayout.LayoutParams(-1, ui.dp(60), Gravity.BOTTOM);
            f.addView(dock(false), navLp);
        }
        return f;
    }

    private View buildMl() {
        final int g = mlGroupOf(tab);
        LinearLayout main = ui.vbox();
        View accent = new View(a);
        accent.setBackgroundColor(ui.ACCENT);
        main.addView(accent, new LinearLayout.LayoutParams(-1, ui.dp(2)));
        main.addView(mlTopBar(g), new LinearLayout.LayoutParams(-1, -2));
        main.addView(mlGroupStrip(g), new LinearLayout.LayoutParams(-1, ui.dp(54)));
        main.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));
        if (landscape) return main;

        LinearLayout col = ui.vbox();
        col.addView(main, new LinearLayout.LayoutParams(-1, 0, 1f));
        FrameLayout frame = new FrameLayout(a);
        frame.addView(col, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout.LayoutParams navLp = new FrameLayout.LayoutParams(-1, ui.dp(60), Gravity.BOTTOM);
        frame.addView(dock(false), navLp);
        return frame;
    }

    /** Enam kelompok Legacy menjadi submenu; navigasi primer tetap satu lapis di bawah/kiri. */
    private View mlGroupStrip(int active) {
        LinearLayout items = ui.hbox();
        items.setGravity(Gravity.CENTER_VERTICAL);
        items.setPadding(ui.dp(8), ui.dp(3), ui.dp(8), ui.dp(3));
        for (int i = 0; i < ML_GROUPS.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1f);
            lp.setMargins(ui.dp(2), 0, ui.dp(2), 0);
            items.addView(mlNavItem(i, active, false), lp);
        }
        HorizontalScrollView scroll = new HorizontalScrollView(a);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(KxUi.alpha(ui.BG2, 0.88f));
        scroll.addView(items, new HorizontalScrollView.LayoutParams(-1, -1));
        return scroll;
    }

    private View mlNavItem(final int i, int active, boolean rail) {
        String[] gr = ML_GROUPS[i];
        boolean on = i == active;
        LinearLayout item = ui.vbox();
        item.setGravity(Gravity.CENTER);
        if (on) item.setBackground(rail ? ui.rect(KxUi.alpha(ui.ACCENT, 0.16f), 6, 0) : null);
        item.addView(new KxIconView(a, gr[2], on ? ui.ACCENT : ui.MUTED), new LinearLayout.LayoutParams(ui.dp(22), ui.dp(22)));
        String label = !rail && "dev".equals(gr[0]) ? "Progres" : gr[1];
        TextView t = ui.single(label, rail ? 10.5f : 10, on ? ui.ACCENT : ui.MUTED, on);
        t.setGravity(Gravity.CENTER);
        t.setPadding(ui.dp(2), ui.dp(4), ui.dp(2), 0);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        item.addView(t, new LinearLayout.LayoutParams(-1, -2));
        item.setSelected(on);
        item.setContentDescription(on ? Lang.t(gr[1]) + Lang.t(", dipilih") : Lang.t(gr[1]));
        final String first = gr[3].split(",")[0];
        item.setOnClickListener(v -> { if (i != mlGroupOf(tab)) open("ml", first); });
        return item;
    }

    private View mlRail(int active) {
        LinearLayout items = ui.vbox();
        items.setGravity(Gravity.CENTER_HORIZONTAL);
        items.setPadding(ui.dp(6), ui.dp(8), ui.dp(6), ui.dp(8));
        CrestView crest = new CrestView(a);
        bindMyCrest(crest);
        crest.setOnClickListener(v -> open("ml", "Klub"));
        crest.setContentDescription(Lang.t("Klub"));
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ui.dp(44), ui.dp(44));
        cl.bottomMargin = ui.dp(8);
        items.addView(crest, cl);
        for (int i = 0; i < ML_GROUPS.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, ui.dp(54));
            lp.bottomMargin = ui.dp(3);
            items.addView(mlNavItem(i, active, true), lp);
        }
        LinearLayout st = ui.vbox();
        st.setGravity(Gravity.CENTER);
        st.addView(new KxIconView(a, "settings", ui.MUTED), new LinearLayout.LayoutParams(ui.dp(20), ui.dp(20)));
        TextView stt = ui.single("Pengaturan", 10, ui.MUTED, false);
        stt.setGravity(Gravity.CENTER);
        stt.setPadding(0, ui.dp(3), 0, 0);
        st.addView(stt);
        st.setOnClickListener(v -> open("settings", null));
        items.addView(st, new LinearLayout.LayoutParams(-1, ui.dp(50)));
        ScrollView sv = new ScrollView(a);
        sv.setVerticalScrollBarEnabled(false);
        sv.setBackgroundColor(KxUi.alpha(ui.BG2, 0.9f));
        sv.addView(items, new ScrollView.LayoutParams(-1, -2));
        return sv;
    }

    private View mlIcon(String icon, String desc, View.OnClickListener l) {
        FrameLayout f = new FrameLayout(a);
        f.setBackground(ui.ripple(ui.rect(KxUi.alpha(ui.PANEL, 0.6f), 4, ui.LINE), 4));
        KxIconView ic = new KxIconView(a, icon, ui.TEXT);
        FrameLayout.LayoutParams il = new FrameLayout.LayoutParams(ui.dp(18), ui.dp(18));
        il.gravity = Gravity.CENTER;
        f.addView(ic, il);
        f.setContentDescription(desc);
        f.setOnClickListener(l);
        return f;
    }

    /** Header Master League mengikuti referensi video/index: crest klub, identitas KeeyX,
     * aksi utama dan tab. Seluruh tombol tetap memakai handler native yang sudah ada. */
    private View mlTopBar(int g) {
        String[] gtabs = mlTabsOf(g);
        LinearLayout bar = ui.vbox();
        bar.setPadding(0, ui.dp(4) + headerTopInset, 0, ui.dp(4));
        insetHeader = bar;
        insetHeaderBaseTop = ui.dp(4);
        bar.setBackground(ui.card(ui.BG2, 10));
        bar.addView(mlIdentityRow(), new LinearLayout.LayoutParams(-1, -2));
        bar.addView(mlQuickActions(), new LinearLayout.LayoutParams(-1, ui.dp(44)));

        LinearLayout row = ui.hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(ui.dp(10), ui.dp(4), ui.dp(10), ui.dp(4));
        if ((gtabs.length > 1 || g == 0 || KxMasterLeague.topSubTabs(tab) != null)) {
            row.addView(mlTabs(gtabs), new LinearLayout.LayoutParams(0, ui.dp(48), 1f));
        } else {
            TextView title = ui.single(g < 0 ? "Klub" : ML_GROUPS[g][1], 15, ui.TEXT, true);
            title.setLetterSpacing(0.06f);
            row.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        try {
            SeasonData sd = SeasonData.of(NativeCareerRepository.of(host.save()));
            NativeCareerRepository r = NativeCareerRepository.of(host.save());
            if (sd.displayRank() > 0) row.addView(ui.chip("Peringkat " + sd.displayRank(), ui.TEXT, KxUi.alpha(ui.PANEL, 0.7f)), headerLp(-2));
            row.addView(ui.chip(KxUi.money(r.budget()), ui.TEXT, KxUi.alpha(ui.PANEL, 0.7f)), headerLp(-2));
        } catch (Exception ignored) { }
        LinearLayout go = ui.vbox();
        go.setGravity(Gravity.CENTER);
        go.setPadding(ui.dp(10), ui.dp(4), ui.dp(10), ui.dp(4));
        go.setBackground(ui.ripple(ui.rect(ui.ACCENT, 8, 0), 8));
        go.addView(ui.single("Lanjut", 13, ui.ON_ACCENT, true));
        String cap = mlNextCaption();
        if (cap != null) {
            TextView sub = ui.single(cap, 9, KxUi.alpha(ui.ON_ACCENT, 0.8f), false);
            sub.setMaxLines(1);
            go.addView(sub);
        }
        go.setOnClickListener(v -> { if (mlNext != null) mlNext.run(); });
        LinearLayout.LayoutParams gl = headerLp(-2);
        gl.leftMargin = ui.dp(6);
        row.addView(go, gl);
        bar.addView(row, new LinearLayout.LayoutParams(-1, -2));
        View line = new View(a);
        line.setBackgroundColor(ui.LINE);
        bar.addView(line, new LinearLayout.LayoutParams(-1, Math.max(1, ui.dp(1))));
        return bar;
    }

    /** Crest klub aktif + logo KeeyX di kiri; Keluar, mode tampilan dan pengaturan di kanan. */
    private View mlIdentityRow() {
        LinearLayout row = ui.hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));

        CrestView crest = new CrestView(a);
        bindMyCrest(crest);
        crest.setContentDescription(Lang.t("Logo klub aktif"));
        crest.setOnClickListener(v -> open("ml", "Klub"));
        row.addView(crest, new LinearLayout.LayoutParams(ui.dp(56), ui.dp(56)));

        LinearLayout identity = ui.vbox();
        identity.setGravity(Gravity.CENTER_VERTICAL);
        identity.addView(logoText(21), new LinearLayout.LayoutParams(-2, -2));
        String[] info = clubIdentity();
        TextView club = ui.single(info[0], 11.5f, ui.ACCENT, true);
        club.setMaxLines(1);
        club.setEllipsize(android.text.TextUtils.TruncateAt.END);
        identity.addView(club, new LinearLayout.LayoutParams(-1, -2));
        TextView season = ui.single(info[1], 10, ui.MUTED, false);
        season.setMaxLines(1);
        season.setEllipsize(android.text.TextUtils.TruncateAt.END);
        identity.addView(season, new LinearLayout.LayoutParams(-1, -2));
        TextView slogan = ui.single(KEEYX_SLOGAN, 8.5f, ui.MUTED, false);
        slogan.setSingleLine(true);
        slogan.setEllipsize(android.text.TextUtils.TruncateAt.END);
        identity.addView(slogan, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams identityLp = new LinearLayout.LayoutParams(0, -2, 1f);
        identityLp.leftMargin = ui.dp(12);
        row.addView(identity, identityLp);

        // The legacy header uses a compact right control column: exit, two 32dp icons, app version.
        LinearLayout controls = ui.vbox();
        controls.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView exit = ui.single("⏻  " + Lang.t("Keluar"), 10.5f, 0xFFFF9C9C, true);
        exit.setGravity(Gravity.CENTER);
        exit.setSingleLine(true);
        exit.setPadding(ui.dp(5), 0, ui.dp(5), 0);
        exit.setBackground(ui.ripple(
                ui.rect(KxUi.alpha(0xFFFF5A5A, 0.12f), 10, KxUi.alpha(0xFFFF7A7A, 0.6f)), 10));
        exit.setContentDescription(Lang.t("Keluar dari aplikasi KeeyX"));
        exit.setOnClickListener(v -> confirmExit());
        controls.addView(exit, new LinearLayout.LayoutParams(ui.dp(72), ui.dp(30)));

        LinearLayout controlIcons = ui.hbox();
        controlIcons.setGravity(Gravity.CENTER);
        View appearance = roundIcon("drop", "Mode tampilan", v -> KxPanels.showGlass(a, ui, v, panelNav()));
        View settings = roundIcon("settings", "Pengaturan",
                v -> KxPanels.showSettings(a, ui, v, panelNav()));
        controlIcons.addView(appearance, new LinearLayout.LayoutParams(ui.dp(30), ui.dp(30)));
        LinearLayout.LayoutParams settingsLp = new LinearLayout.LayoutParams(ui.dp(30), ui.dp(30));
        settingsLp.leftMargin = ui.dp(8);
        controlIcons.addView(settings, settingsLp);
        LinearLayout.LayoutParams iconsLp = new LinearLayout.LayoutParams(-2, ui.dp(30));
        iconsLp.topMargin = ui.dp(6);
        controls.addView(controlIcons, iconsLp);

        TextView version = ui.single(KxVersion.label(), 10.5f, ui.MUTED, true);
        version.setGravity(Gravity.CENTER);
        version.setSingleLine(true);
        LinearLayout.LayoutParams versionLp = new LinearLayout.LayoutParams(-1, -2);
        versionLp.topMargin = ui.dp(5);
        controls.addView(version, versionLp);

        LinearLayout.LayoutParams controlsLp = new LinearLayout.LayoutParams(ui.dp(72), -2);
        controlsLp.leftMargin = ui.dp(8);
        row.addView(controls, controlsLp);
        return row;
    }

    /** Empat tombol cepat seperti header referensi: ID, XI, Buka, Simpan. */
    private View mlQuickActions() {
        LinearLayout row = ui.hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(ui.dp(12), ui.dp(2), ui.dp(12), ui.dp(2));
        android.widget.Button id = headerButton(Lang.current().toUpperCase(java.util.Locale.ROOT));
        id.setOnClickListener(v -> host.languagePicker());
        row.addView(id, new LinearLayout.LayoutParams(0, ui.dp(40), 1f));

        android.widget.Button xi = headerButton("XI");
        xi.setLetterSpacing(0.2f);
        xi.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        xi.setEnabled(host.save() != null);
        xi.setAlpha(host.save() != null ? 1f : 0.4f);
        xi.setOnClickListener(v -> open("ml", "Skuad"));
        LinearLayout.LayoutParams xlp = new LinearLayout.LayoutParams(0, ui.dp(40), 1f);
        xlp.leftMargin = ui.dp(6);
        row.addView(xi, xlp);

        android.widget.Button open = headerButton(Lang.t("Buka"));
        open.setOnClickListener(v -> host.openSave());
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(0, ui.dp(40), 1f);
        olp.leftMargin = ui.dp(6);
        row.addView(open, olp);

        android.widget.Button save = headerPrimaryButton(Lang.t("Simpan"));
        save.setOnClickListener(v -> { if (host.save() == null) host.openSave(); else host.exportSave(); });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, ui.dp(40), 1f);
        slp.leftMargin = ui.dp(6);
        row.addView(save, slp);
        return row;
    }

    private String mlNextCaption() {
        try {
            SeasonData sd = SeasonData.of(NativeCareerRepository.of(host.save()));
            SeasonData.Match m = sd.nextMatch();
            if (m == null) return null;
            long opp = m.home == sd.myTeam() ? m.away : m.home;
            return "Pekan " + m.round + " · " + KxUi.shortName(sd.clubName(opp));
        } catch (Exception e) { return null; }
    }

    /** Tab teks dengan garis bawah aksen pada tab aktif. */
    private View mlTabs(String[] gtabs) {
        final String[] subs = KxMasterLeague.topSubTabs(tab);
        final String subCur = subs == null ? null : KxMasterLeague.topSubCur(tab);
        if (subs != null) gtabs = subs;
        LinearLayout tabsRow = ui.hbox();
        tabsRow.setGravity(Gravity.CENTER_VERTICAL);
        for (final String t : gtabs) {
            boolean on = subs != null ? t.equals(subCur) : t.equals(tab);
            LinearLayout cell = ui.vbox();
            cell.setGravity(Gravity.CENTER);
            TextView tv = ui.single(subs != null ? KxMasterLeague.topSubLabel(t) : mlTabLabel(t), 13, on ? ui.TEXT : ui.MUTED, on);
            tv.setLetterSpacing(0.04f);
            tv.setPadding(ui.dp(14), ui.dp(8), ui.dp(14), ui.dp(6));
            tv.setMinHeight(ui.dp(46)); // Sel yang menerima klik 48dp; 2dp sisanya untuk garis aktif.
            cell.addView(tv);
            View ul = new View(a);
            ul.setBackgroundColor(on ? ui.ACCENT : 0x00000000);
            cell.addView(ul, new LinearLayout.LayoutParams(-1, ui.dp(2)));
            cell.setOnClickListener(v -> {
                if (subs != null) { KxMasterLeague.topSubSet(tab, t); open("ml", tab); }
                else open("ml", t);
            });
            tabsRow.addView(cell, new LinearLayout.LayoutParams(-2, -1));
        }
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(tabsRow, new HorizontalScrollView.LayoutParams(-2, -1));
        return hs;
    }

    /** Header mengikuti index.html: crest besar, identitas, lalu aksi dalam grid responsif. */
    private View headerBand() {
        LinearLayout wrap = ui.vbox();
        insetHeader = wrap;
        insetHeaderBaseTop = 0;
        wrap.setPadding(0, headerTopInset, 0, 0);
        wrap.setClipChildren(false);
        wrap.setClipToPadding(false);

        LinearLayout identity = ui.hbox();
        // The bottom inset is supplied by the action grid so the header matches the legacy row gap.
        identity.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(4));
        identity.setGravity(Gravity.CENTER_VERTICAL);
        identity.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        identity.setClipChildren(false);
        identity.setClipToPadding(false);

        // Baseline keeps a 68dp logo visible: KeeyX brand without a save, club crest with a save.
        FrameLayout appMark = new FrameLayout(a);
        appMark.setBackground(ui.rect(KxUi.alpha(ui.ACCENT, 0.10f), 13,
                KxUi.alpha(ui.ACCENT, 0.48f)));
        ImageView brandMark = new ImageView(a);
        brandMark.setImageResource(VipStatus.active(a)
                ? R.drawable.keeyx_icon_vip : R.drawable.keeyx_icon_regular);
        brandMark.setScaleType(ImageView.ScaleType.FIT_CENTER);
        brandMark.setPadding(ui.dp(2), ui.dp(2), ui.dp(2), ui.dp(2));
        appMark.addView(brandMark,
                new FrameLayout.LayoutParams(ui.dp(54), ui.dp(54), Gravity.CENTER));
        appMark.setContentDescription(VipStatus.active(a) ? Lang.t("Logo KeeyX VIP") : Lang.t("Logo KeeyX"));
        appMark.setOnClickListener(vw -> open("mode-select", null));
        LinearLayout.LayoutParams markLp = new LinearLayout.LayoutParams(ui.dp(56), ui.dp(56));
        markLp.rightMargin = ui.dp(12);
        markLp.gravity = Gravity.CENTER_VERTICAL;
        identity.addView(appMark, markLp);
        LinearLayout col = ui.vbox();
        col.setGravity(Gravity.CENTER_VERTICAL);
        // One clearly named portal opens the three independent game worlds.
        LinearLayout brandLine = ui.hbox();
        brandLine.setGravity(Gravity.CENTER_VERTICAL);
        if (musicTab()) {
            brandLine.addView(musikLogo(30), new LinearLayout.LayoutParams(-2, ui.dp(30)));
        } else {
            // Unboxed wordmark lets the crest and club identity define the header.
            brandLine.addView(logoText(21), new LinearLayout.LayoutParams(-2, -2));
        }
        TextView universe = ui.outlineChip("X Universe", ui.ACCENT);
        universe.setTextSize(10);
        universe.setPadding(ui.dp(9), ui.dp(6), ui.dp(9), ui.dp(6));
        LinearLayout.LayoutParams universeLp = new LinearLayout.LayoutParams(-2, -2);
        universeLp.leftMargin = ui.dp(8);
        brandLine.addView(universe, universeLp);
        universe.setContentDescription(Lang.t("X Universe — buka X Legacy, X League, dan X Majesty"));
        universe.setOnClickListener(v -> open("mode-select", null));
        if (VipStatus.active(a)) {
            TextView vip = ui.chip("VIP", KxUi.INK, KxUi.GOLD);
            vip.setTextSize(9);
            vip.setPadding(ui.dp(7), ui.dp(4), ui.dp(7), ui.dp(4));
            LinearLayout.LayoutParams vipLp = new LinearLayout.LayoutParams(-2, -2);
            vipLp.leftMargin = ui.dp(6);
            vipLp.gravity = Gravity.CENTER_VERTICAL;
            brandLine.addView(vip, vipLp);
        }
        col.addView(brandLine, new LinearLayout.LayoutParams(-1, -2));
        String[] hi = headerInfo();
        TextView clubName = ui.single(host.save() == null ? "Manajemen Sepak Bola" : hi[0],
                12.5f, ui.TEXT, true);
        clubName.setPadding(0, ui.dp(4), 0, 0);
        clubName.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(clubName);
        TextView seasonMeta = ui.single(host.save() == null ? "EDISI NATIVE" : hi[1] + "  ·  KARIER KEEYX",
                9.5f, ui.MUTED, true);
        seasonMeta.setLetterSpacing(0.10f);
        seasonMeta.setPadding(0, ui.dp(2), 0, 0);
        col.addView(seasonMeta);
        // Keep the canonical KeeyX slogan visible both before and after a save is opened.
        TextView slogan = ui.single(KEEYX_SLOGAN, 8.5f, ui.MUTED, false);
        slogan.setSingleLine(true);
        slogan.setEllipsize(android.text.TextUtils.TruncateAt.END);
        slogan.setPadding(0, ui.dp(2), 0, 0);
        col.addView(slogan);
        identity.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));

        // Kolom kontrol kanan mengikuti hdrTidy/hdrRight di index.html:
        // Keluar di atas, dua kontrol bundar di bawah, lalu versi aplikasi.
        LinearLayout controls = ui.vbox();
        // Legacy hdrRight aligns the exit, icon pair, and version to the right edge.
        controls.setGravity(Gravity.END);

        LinearLayout exit = ui.hbox();
        exit.setGravity(Gravity.CENTER);
        GradientDrawable exitBg = new GradientDrawable();
        exitBg.setColor(KxUi.alpha(0xFFFF5A5A, 0.12f));
        exitBg.setCornerRadius(ui.dp(99));
        exitBg.setStroke(Math.max(1, ui.dp(1)), KxUi.alpha(0xFFFF7A7A, 0.6f));
        exit.setBackground(ui.ripple(exitBg, 10));
        KxIconView power = new KxIconView(a, "power", 0xFFFF9C9C);
        exit.addView(power, new LinearLayout.LayoutParams(ui.dp(13), ui.dp(13)));
        TextView exitLabel = ui.single("Keluar", 11f, 0xFFFF9C9C, true);
        LinearLayout.LayoutParams exitTextLp = new LinearLayout.LayoutParams(-2, -2);
        exitTextLp.leftMargin = ui.dp(5);
        exit.addView(exitLabel, exitTextLp);
        exit.setContentDescription(Lang.t("Keluar dari aplikasi KeeyX"));
        exit.setOnClickListener(v -> confirmExit());
        controls.addView(exit, new LinearLayout.LayoutParams(ui.dp(72), ui.dp(30)));

        LinearLayout controlIcons = ui.hbox();
        controlIcons.setGravity(Gravity.END);
        View appearance = roundIcon("drop", "Mode tampilan",
                v -> KxPanels.showGlass(a, ui, v, panelNav()));
        View settings = roundIcon("settings", "Pengaturan",
                v -> KxPanels.showSettings(a, ui, v, panelNav()));
        controlIcons.addView(appearance, new LinearLayout.LayoutParams(ui.dp(30), ui.dp(30)));
        LinearLayout.LayoutParams settingsLp = new LinearLayout.LayoutParams(ui.dp(30), ui.dp(30));
        settingsLp.leftMargin = ui.dp(8);
        controlIcons.addView(settings, settingsLp);
        LinearLayout.LayoutParams iconsLp = new LinearLayout.LayoutParams(-2, ui.dp(30));
        iconsLp.topMargin = ui.dp(6);
        controls.addView(controlIcons, iconsLp);

        TextView version = ui.single(KxVersion.label(), 10.5f, ui.MUTED, true);
        version.setGravity(Gravity.CENTER);
        version.setSingleLine(true);
        // Keep the version at its intrinsic width, aligned to the action column's end.
        LinearLayout.LayoutParams versionLp = new LinearLayout.LayoutParams(-2, -2);
        versionLp.topMargin = ui.dp(5);
        controls.addView(version, versionLp);

        // Legacy hdr-act uses two 32dp controls with an 8dp gap; exit spans the same 72dp width.
        LinearLayout.LayoutParams controlsLp = new LinearLayout.LayoutParams(ui.dp(72), -2);
        controlsLp.leftMargin = ui.dp(8);
        identity.addView(controls, controlsLp);
        wrap.addView(identity, new LinearLayout.LayoutParams(-1, -2));
        wrap.addView(headerActions(), new LinearLayout.LayoutParams(-1, -2));

        // Padanan header HTML: gradasi aksen -> BG2 dan sudut bawah 22px.
        boolean glass = KxUi.glass(a);
        int glassT = Math.max(0, Math.min(85,
                a.getSharedPreferences(PREFS, 0).getInt("glass_t", 45)));
        float headerOpacity = glass ? 1f - glassT / 100f : 1f;
        int headerTop = KxUi.mix(ui.BG2, ui.ACCENT, 0.07f);
        int headerBottom = ui.BG2;
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{KxUi.alpha(headerTop, headerOpacity), KxUi.alpha(headerBottom, headerOpacity)});
        float radius = ui.dp(16);
        bg.setCornerRadii(new float[]{0, 0, 0, 0, radius, radius, radius, radius});
        bg.setStroke(Math.max(1, ui.dp(1)), KxUi.alpha(ui.LINE, glass ? 0.54f : 0.82f));
        wrap.setBackground(bg);
        return wrap;
    }

    /** Logo teks "Keey" + "X" berwarna aksen, persis header index.html (.ttl 22px, tebal 800, tanpa bingkai). */
    private View logoText(float sp) {
        android.graphics.Typeface heavy = android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.NORMAL);
        LinearLayout l = ui.hbox();
        l.setClipChildren(false);
        l.setClipToPadding(false);
        l.setGravity(Gravity.CENTER_VERTICAL);
        TextView k = ui.single("Keey", sp, ui.TEXT, true);
        k.setTypeface(heavy);
        k.setIncludeFontPadding(false);
        k.setLetterSpacing(0.01f);
        l.addView(k);
        // X disambar petir berkala (index.html @keyframes kxBolt). Ruang cahaya di luar huruf memakai margin negatif.
        KxBoltX x = new KxBoltX(a, sp, ui.BRAND ? ui.LG_RT : ui.ACCENT, true); // html.brand .ttl .ml
        x.setTypeface(heavy);
        int g = x.glowPad();
        LinearLayout.LayoutParams xl = new LinearLayout.LayoutParams(-2, -2);
        xl.gravity = Gravity.CENTER_VERTICAL;
        xl.setMargins(-g, -g, -g, -g);
        l.addView(x, xl);
        if (KxVersion.beta()) {
            TextView b = ui.chip("BETA", ui.ON_ACCENT, ui.ACCENT);
            b.setTextSize(9);
            b.setPadding(ui.dp(6), ui.dp(1), ui.dp(6), ui.dp(1));
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2);
            bl.leftMargin = ui.dp(8);
            bl.gravity = Gravity.CENTER_VERTICAL;
            l.addView(b, bl);
        }
        l.setContentDescription(Lang.t("KeeyX"));
        return l;
    }

    /** Navigasi untuk panel ⚙ / 💧 (index.html #setPanel, #glPanel). */
    private KxPanels.Nav panelNav() {
        return new KxPanels.Nav() {
            @Override public void openPage(String sec, String tab) { if (sec == null) refresh(); else open(sec, tab); }
            @Override public void languagePicker() { host.languagePicker(); }
            @Override public void refreshBackground() { if (root != null) root.setBackground(ui.pageBackground()); }
        };
    }

    /** Aksi header disusun 4 kolom pada HP dan satu baris pada lanskap. */
    private View headerActions() {
        GridLayout grid = new GridLayout(a);
        // Index HTML menempatkan empat aksi utama dalam satu baris: Bahasa, XI, Buka, Simpan.
        // Jumlah kolom tetap empat pada potret maupun lanskap agar urutan dan posisi konsisten.
        int columns = 4;
        grid.setColumnCount(columns);
        grid.setAlignmentMode(GridLayout.ALIGN_BOUNDS);
        grid.setUseDefaultMargins(false);
        // Compact, balanced action rail with a deliberate gap from the identity row.
        grid.setPadding(ui.dp(14), ui.dp(3), ui.dp(14), ui.dp(8));
        int h = ui.dp(38);
        java.util.ArrayList<View> actions = new java.util.ArrayList<>();

        android.widget.Button lang = headerButton(Lang.current().toUpperCase(java.util.Locale.ROOT));
        lang.setOnClickListener(v -> host.languagePicker());
        actions.add(lang);
        android.widget.Button xi = headerButton("XI");
        xi.setLetterSpacing(0.2f);
        xi.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        xi.setEnabled(host.save() != null);
        xi.setAlpha(host.save() != null ? 1f : 0.4f);
        boolean xiOn = "club".equals(section) && "Skuad".equals(tab);
        xi.setBackground(ui.ripple(ui.rect(xiOn ? KxUi.alpha(ui.ACCENT, 0.3f) : ui.PANEL,
                10, KxUi.alpha(0xFFEBF3FF, 0.55f)), 10));
        xi.setContentDescription(Lang.t("Buka susunan pemain utama (XI)"));
        xi.setOnClickListener(v -> { if (xiOn) open("home", null); else open("club", "Skuad"); });
        actions.add(xi);

        android.widget.Button open = headerButton(Lang.t("Buka"));
        open.setOnClickListener(v -> host.openSave());
        actions.add(open);

        FrameLayout saveF = new FrameLayout(a);
        android.widget.Button save = headerPrimaryButton(Lang.t("Simpan"));
        save.setEnabled(host.save() != null);
        save.setAlpha(host.save() != null ? 1f : 0.4f);
        save.setOnClickListener(v -> { if (host.save() != null) host.exportSave(); });
        saveF.addView(save, new FrameLayout.LayoutParams(-1, -1));
        exportIcon = null;
        exportTitle = save;
        exportDot = new View(a);
        exportDot.setBackground(new KxUi.Badge(KxUi.YELLOW, ui.BG, Math.max(1.5f, ui.dp(2))));
        FrameLayout.LayoutParams dl = new FrameLayout.LayoutParams(ui.dp(12), ui.dp(12));
        dl.gravity = Gravity.TOP | Gravity.END;
        saveF.addView(exportDot, dl);
        actions.add(saveF);

        for (int i = 0; i < actions.size(); i++) {
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                    GridLayout.spec(i / columns), GridLayout.spec(i % columns, 1f));
            lp.width = 0;
            lp.height = h;
            int column = i % columns;
            int left = column == 0 ? 0 : 4;
            int right = column == columns - 1 ? 0 : 4;
            // The legacy CSS grid has 8dp between cells, with no extra outer margins.
            lp.setMargins(ui.dp(left), ui.dp(4), ui.dp(right), ui.dp(4));
            grid.addView(actions.get(i), lp);
        }
        refreshStatus();
        return grid;
    }

    private android.widget.Button headerButton(String label) {
        return fitHeaderButton(ui.button(label, false));
    }

    private android.widget.Button headerPrimaryButton(String label) {
        return fitHeaderButton(ui.button(label, true));
    }

    /** Samakan teks tombol header dengan index: satu baris dan elipsis bila ruang menyempit. */
    private android.widget.Button fitHeaderButton(android.widget.Button b) {
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setSingleLine(true);
        b.setEllipsize(android.text.TextUtils.TruncateAt.END);
        b.setGravity(Gravity.CENTER);
        // Match the legacy header: 6dp horizontal padding and 13sp labels.
        // Compact sizing preserves readable labels on narrow portrait screens.
        b.setPadding(ui.dp(6), 0, ui.dp(6), 0);
        b.setTextSize(13f);
        return b;
    }

    private LinearLayout.LayoutParams headerLp(int h) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, h);
        lp.leftMargin = ui.dp(landscape ? 5 : 4);
        return lp;
    }

    private void confirmExit() {
        new KxDialog(a).setTitle("KELUAR KEEYX")
                .setMessage("Keluar dari aplikasi KeeyX?")
                .setNegativeButton("Batal", null)
                .setPositiveButton("Keluar", (dialog, which) -> a.finishAffinity())
                .show();
    }

    private View roundIcon(String icon, String desc, View.OnClickListener l) {
        FrameLayout f = new FrameLayout(a);
        GradientDrawable iconBg = new GradientDrawable();
        iconBg.setShape(GradientDrawable.OVAL);
        iconBg.setColor(KxUi.alpha(ui.PANEL, 0.82f));
        iconBg.setStroke(Math.max(1, ui.dp(1)), KxUi.alpha(ui.ACCENT, 0.24f));
        f.setBackground(ui.ripple(iconBg, 18));
        KxIconView ic = new KxIconView(a, icon, ui.TEXT);
        FrameLayout.LayoutParams il = new FrameLayout.LayoutParams(ui.dp(16), ui.dp(16));
        il.gravity = Gravity.CENTER;
        f.addView(ic, il);
        f.setContentDescription(desc);
        f.setOnClickListener(l);
        return f;
    }

    /** Warna dasar bilah navigasi bawah (#193465 di UI asli, mengikuti aksen). */
    private int navBottomColor() { return KxUi.mix(ui.ACCENT, ui.BG2, 0.12f); }

    private boolean musicTab() { return "settings".equals(section) && "Musik".equals(tab); }

    private View musikLogo(int hDp) {
        KxMusikLogo l = new KxMusikLogo(a, ui.ACCENT, ui.TEXT, ui.MUTED);
        l.setPadding(0, 0, ui.dp(8), 0);
        return l;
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
            return new String[]{sd.clubName(sd.myTeam()), "S" + sd.season()};
        } catch (Exception e) {
            return new String[]{"KeeyX", ""};
        }
    }

    /** Dock melayang berbentuk pil (vertikal di lanskap, mendatar di potret). */
    private View dock(boolean vertical) {
        if (vertical) {
            LinearLayout items = ui.vbox();
            items.setGravity(Gravity.CENTER_HORIZONTAL);
            for (String[] item : NAV) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, ui.dp(48));
                lp.bottomMargin = ui.dp(2);
                items.addView(dockItem(item[0], item[1], item[2], false, true), lp);
            }
            ScrollView scroll = new ScrollView(a);
            scroll.setVerticalScrollBarEnabled(false);
            scroll.addView(items, new ScrollView.LayoutParams(-1, -2));
            return scroll;
        }

        // Legacy nav: five equal columns when possible, 68dp minimum when the viewport is narrow.
        // Width is finalized from the measured nav view so cutouts, gesture insets, and split-screen
        // are included instead of using the full DisplayMetrics width.
        final int minItemWidth = ui.dp(60);
        LinearLayout items = ui.hbox();
        items.setGravity(Gravity.CENTER);
        for (String[] item : NAV) {
            items.addView(dockItem(item[0], item[1], item[2], false, false),
                    new LinearLayout.LayoutParams(minItemWidth, -1));
        }

        HorizontalScrollView scroll = new HorizontalScrollView(a);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        scroll.addView(items, new HorizontalScrollView.LayoutParams(-2, -1));

        FrameLayout nav = new FrameLayout(a);
        // A solid dock gives content a stable base instead of another decorative card.
        GradientDrawable navBg = new GradientDrawable();
        navBg.setColor(ui.PANEL);
        float navTopRadius = ui.dp(15);
        navBg.setCornerRadii(new float[]{
                navTopRadius, navTopRadius, navTopRadius, navTopRadius, 0, 0, 0, 0
        });
        navBg.setStroke(Math.max(1, ui.dp(1)), KxUi.alpha(ui.LINE, 0.88f));
        nav.setBackground(navBg);
        nav.setElevation(ui.dp(5));
        nav.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        nav.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            int available = right - left;
            if (available <= 0) return;
            int baseWidth = Math.max(minItemWidth, available / NAV.length);
            boolean fits = available >= minItemWidth * NAV.length;
            int remainder = fits ? available - baseWidth * NAV.length : 0;
            for (int i = 0; i < items.getChildCount(); i++) {
                View child = items.getChildAt(i);
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) child.getLayoutParams();
                int wanted = baseWidth + (fits && i == NAV.length - 1 ? remainder : 0);
                if (lp.width != wanted) {
                    lp.width = wanted;
                    child.setLayoutParams(lp);
                }
            }
        });
        View topLine = new View(a);
        topLine.setBackgroundColor(KxUi.alpha(ui.LINE, 0.9f));
        FrameLayout.LayoutParams lineLp = new FrameLayout.LayoutParams(-1,
                Math.max(1, ui.dp(1)), Gravity.TOP);
        nav.addView(topLine, lineLp);
        return nav;
    }

    private View dockItem(String key, String label, String icon, boolean menu, boolean vertical) {
        String route = canonicalSectionKey(key);
        boolean on = route.equals(section)
                || ("players".equals(route) && (
                        ("editor".equals(section) && "Pemain".equals(tab))
                                || ("club".equals(section) && "Pemain".equals(tab))))
                || ("tactics".equals(route) && "club".equals(section) && "Taktik".equals(tab));
        LinearLayout item = ui.vbox();
        item.setGravity(Gravity.CENTER);
        item.setPadding(ui.dp(3), ui.dp(5), ui.dp(3), ui.dp(4));
        item.setMinimumWidth(ui.dp(60));
        if (on) {
            GradientDrawable selected = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{KxUi.alpha(ui.ACCENT, 0.22f), KxUi.alpha(ui.ACCENT2, 0.13f)});
            selected.setCornerRadius(ui.dp(9));
            selected.setStroke(Math.max(1, ui.dp(1)), KxUi.alpha(ui.ACCENT, 0.66f));
            item.setBackground(ui.ripple(selected, 9));
            item.setElevation(ui.dp(1));
        }
        KxIconView ic = new KxIconView(a, icon, on ? ui.ACCENT : ui.MUTED);
        item.addView(ic, new LinearLayout.LayoutParams(ui.dp(vertical ? 20 : 18), ui.dp(vertical ? 20 : 18)));
        TextView t = ui.single(Lang.t(label), 10.5f, on ? ui.ACCENT : ui.MUTED, on);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setPadding(0, ui.dp(3), 0, 0);
        item.addView(t, new LinearLayout.LayoutParams(-1, -2));
        if (on && !vertical) {
            View activeLine = new View(a);
            GradientDrawable marker = new GradientDrawable();
            marker.setColor(ui.ACCENT);
            marker.setCornerRadius(ui.dp(2));
            activeLine.setBackground(marker);
            LinearLayout.LayoutParams markerLp = new LinearLayout.LayoutParams(ui.dp(22), ui.dp(2));
            markerLp.gravity = Gravity.CENTER_HORIZONTAL;
            markerLp.topMargin = ui.dp(3);
            item.addView(activeLine, markerLp);
        }
        item.setSelected(on);
        item.setContentDescription(on ? Lang.t(label) + Lang.t(", dipilih") : Lang.t(label));
        item.setFocusable(true);
        item.setClickable(true);
        item.setOnClickListener(v -> open(route, defaultTab(route)));
        return item;
    }

    /** Tab berbentuk pil; tab aktif terisi warna klub transparan. */
    private View tabStrip() {
        LinearLayout tabsRow = ui.hbox();
        tabsRow.setGravity(Gravity.CENTER_VERTICAL);
        tabsRow.setPadding(ui.dp(12), 0, ui.dp(12), 0);
        for (String t : tabs(section)) {
            boolean on = t.equals(tab);
            LinearLayout cell = ui.vbox();
            cell.setGravity(Gravity.CENTER);
            TextView label = ui.single(Lang.t(t), 12.5f, on ? ui.TEXT : ui.MUTED, on);
            label.setGravity(Gravity.CENTER);
            label.setPadding(ui.dp(13), 0, ui.dp(13), 0);
            cell.addView(label, new LinearLayout.LayoutParams(-2, 0, 1f));
            View marker = new View(a);
            marker.setBackgroundColor(on ? ui.ACCENT : 0x00000000);
            LinearLayout.LayoutParams markerLp = new LinearLayout.LayoutParams(ui.dp(on ? 22 : 10), ui.dp(2));
            markerLp.gravity = Gravity.CENTER_HORIZONTAL;
            markerLp.bottomMargin = ui.dp(1);
            cell.addView(marker, markerLp);
            cell.setSelected(on);
            cell.setContentDescription(on ? Lang.t(t) + Lang.t(", dipilih") : Lang.t(t));
            cell.setOnClickListener(v -> open(section, t));
            tabsRow.addView(cell, new LinearLayout.LayoutParams(-2, -1));
        }
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setFillViewport(true);
        hs.setBackgroundColor(ui.BG2);
        hs.addView(tabsRow, new HorizontalScrollView.LayoutParams(-2, -1));
        return hs;
    }

    private View statusChips() {
        LinearLayout box = ui.hbox();
        boolean vipActive = VipStatus.active(a);
        TextView tier = vipActive
                ? ui.chip("VIP", KxUi.INK, KxUi.GOLD)
                : ui.chip("FREE", ui.TEXT, ui.PANEL2);
        tier.setOnClickListener(v -> open("settings", "VIP"));
        tier.setContentDescription(vipActive ? Lang.t("Status VIP aktif") : Lang.t("Status KeeyX Free, ketuk untuk melihat fitur VIP"));
        LinearLayout.LayoutParams tierLp = new LinearLayout.LayoutParams(-2, -2);
        tierLp.gravity = Gravity.CENTER_VERTICAL;
        tierLp.rightMargin = ui.dp(8);
        box.addView(tier, tierLp);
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
            f.setContentDescription(Lang.t("Ekspor save"));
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
        if (exportTitle != null) {
            boolean dirty = d != null && d.hasUnexportedChanges();
            exportTitle.setText(Lang.t("Simpan") + (dirty ? " •" : ""));
            exportTitle.setEnabled(d != null);
            exportTitle.setAlpha(d == null ? 0.4f : 1f);
        }
        // Index displays the unsaved marker inline after "Simpan", not as a separate badge.
        if (exportDot != null) exportDot.setVisibility(View.GONE);
    }

    private void bindMyCrest(CrestView crest) {
        SaveFileCodec.SaveDocument d = host.save();
        if (d == null) { crest.setClub(-1, "KeeyX"); return; }
        try {
            NativeCareerRepository r = NativeCareerRepository.of(d);
            SeasonData sd = SeasonData.of(r);
            long activeClubId = sd.myTeam();
            String activeClubName = sd.clubName(activeClubId);
            ClubCrests.activeClub = activeClubId;
            ClubCrests.activeName = activeClubName;
            ClubCrests.get(a).bind(crest, activeClubId, activeClubName);
            VolumeService.syncActiveClubLogo(a, activeClubId, activeClubName);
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
