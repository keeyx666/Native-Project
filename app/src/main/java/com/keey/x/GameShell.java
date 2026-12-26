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

    private static final String KEEYX_SLOGAN = "Your Football Career, Your Control.";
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
    /** Compact navigation rail on phone landscape; full labels remain on wide windows. */
    private int navigationRailWidthDp() {
        float widthDp = viewportWidthPx() / Math.max(0.1f, a.getResources().getDisplayMetrics().density);
        return widthDp < 720f ? 64 : 82;
    }

    public int availableContentWidthPx() {
        int measured = content == null ? 0 : content.getWidth();
        int insets = root == null ? 0 : root.getPaddingLeft() + root.getPaddingRight();
        if (landscape) {
            // Immediately after rotation the detached content view can still report its
            // previous portrait width until the next measure pass. Use the new window
            // width for that transition so every page selects its landscape grid at once.
            int expected = Math.max(1, viewportWidthPx()
                    - (ui == null ? Math.round(navigationRailWidthDp()
                    * a.getResources().getDisplayMetrics().density) : ui.dp(navigationRailWidthDp())) - insets);
            if (measured > 0 && Math.abs(measured - expected) <= (ui == null ? 48 : ui.dp(48)))
                return measured;
            return expected;
        }
        if (measured > 0) return measured;
        return Math.max(1, viewportWidthPx() - insets);
    }

    /** Measured vertical space available to the active page (not the full device display). */
    public int availableContentHeightPx() {
        int measured = content == null ? 0 : content.getHeight();
        if (landscape) {
            // Clamp stale portrait measurements to the newly active landscape viewport.
            int safeViewport = Math.max(1, viewportHeightPx()
                    - (root == null ? 0 : root.getPaddingTop() + root.getPaddingBottom()));
            return measured > 0 ? Math.max(1, Math.min(measured, safeViewport)) : safeViewport;
        }
        if (measured > 0) return measured;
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
        String o = a.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(PREF_ORIENTATION, "portrait");
        int wanted = "landscape".equals(o)
                ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
        // Do not re-request the same orientation on every menu tap. On some Android skins
        // that causes avoidable window/configuration churn while the page is being replaced.
        if (a.getRequestedOrientation() != wanted) a.setRequestedOrientation(wanted);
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

    /** Keep navigation on a real tab even when a stale/deep-link key is supplied. */
    static String normalizeTab(String section, String requestedTab) {
        String[] allowed = tabs(section);
        if (requestedTab != null) {
            for (String candidate : allowed) {
                if (candidate.equals(requestedTab)) return requestedTab;
            }
        }
        return defaultTab(section);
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
        tab = normalizeTab(section, tabKey);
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
        // A page is an opaque surface; a previous route can never bleed through it.
        if ("ml".equals(section)) {
            pageLayer.setBackground(new KxMasterLeague.Bg(ui == null ? 1f : ui.dp(1)));
        } else {
            pageLayer.setBackgroundColor(ui == null ? android.graphics.Color.BLACK : ui.BG);
        }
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
            case "settings": return new String[]{"Umum", "Kontrol", "Save", "VIP", "Tampilan", "Tema", "Musik", "KeeyX Online", "Tombol volume", "Akun", "Wallet"};
            case "database": return new String[]{"Data Pack"};
            case "mods": return new String[]{"Mod PES", "Aset PES18"};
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

        // Keep one permanent Activity root. Navigation only swaps its chrome/content;
        // repeatedly calling Activity.setContentView during page changes can leave stale
        // translucent frames on vendor Android builds.
        boolean firstInstall = root == null;
        if (content == null) content = new FrameLayout(a);
        if (content.getParent() instanceof ViewGroup) {
            ((ViewGroup) content.getParent()).removeView(content);
        }
        content.removeAllViews();
        content.setBackgroundColor(ui.BG);
        content.setPadding(0, 0, 0, ui.dp(contentBottomInsetDp(landscape, section)));

        // All routes render into this single content host. The three worlds own their
        // chrome, while the ordinary game shell shares one responsive header and dock.
        if ("ml".equals(section)) {
            KxMasterLeague.applyTheme(ui);
            KxMasterLeague.bindShell(this);
        }
        View chrome = landscape ? buildLandscape() : buildPortrait();

        if (firstInstall) {
            FrameLayout stableRoot = new FrameLayout(a);
            stableRoot.setClipChildren(false);
            stableRoot.setClipToPadding(false);
            root = stableRoot;
            stableRoot.addView(chrome, new FrameLayout.LayoutParams(-1, -1));
        } else {
            FrameLayout stableRoot = (FrameLayout) root;
            stableRoot.removeAllViews();
            stableRoot.addView(chrome, new FrameLayout.LayoutParams(-1, -1));
        }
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
        if (firstInstall) host.installRoot(root);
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

    private View.OnLayoutChangeListener rootLayoutListener;

    private void watchOrientation(final View r) {
        if (rootLayoutListener != null) r.removeOnLayoutChangeListener(rootLayoutListener);
        lastRootViewportWidthPx = -1;
        lastRootViewportHeightPx = -1;
        rootLayoutListener = new View.OnLayoutChangeListener() {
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
        };
        r.addOnLayoutChangeListener(rootLayoutListener);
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

        FrameLayout.LayoutParams navLp = new FrameLayout.LayoutParams(-1, ui.dp(68), Gravity.BOTTOM);
        frame.addView(dock(false), navLp);
        return frame;
    }

    /** Landscape: rail sembilan halaman di kiri, konten memakai seluruh lebar tersisa. */
    private View buildLandscape() {
        if ("mode-select".equals(section)) return bareWorldSelector();
        LinearLayout page = ui.hbox();
        page.setClipChildren(false);
        page.setClipToPadding(false);
        page.addView(dock(true), new LinearLayout.LayoutParams(ui.dp(navigationRailWidthDp()), -1));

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
        // Online worlds use the same top bar as offline screens; their world badge sits in the brand row.
        return headerBand();
    }

    // ------------------------------------------------------------------ kerangka Master League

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
        main.setBackground(new KxMasterLeague.Bg(ui.dp(1)));
        View accent = new View(a);
        accent.setBackgroundColor(KxMasterLeague.BLUE_HI);
        main.addView(accent, new LinearLayout.LayoutParams(-1, ui.dp(2)));
        main.addView(mlTopBar(g), new LinearLayout.LayoutParams(-1, -2));
        if (!landscape)
            main.addView(mlGroupStrip(g), new LinearLayout.LayoutParams(-1, ui.dp(42)));
        main.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));

        // Landscape follows the manager interface in the reference: a vertical
        // management rail beside a wide workspace. Portrait retains the compact strip.
        if (landscape) {
            LinearLayout frame = ui.hbox();
            frame.setBackground(new KxMasterLeague.Bg(ui.dp(1)));
            frame.addView(mlRail(g), new LinearLayout.LayoutParams(ui.dp(88), -1));
            frame.addView(main, new LinearLayout.LayoutParams(0, -1, 1f));
            return frame;
        }

        FrameLayout frame = new FrameLayout(a);
        frame.addView(main, new FrameLayout.LayoutParams(-1, -1));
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
        scroll.setBackgroundColor(KxUi.alpha(KxMasterLeague.BG_TOP, 0.92f));
        scroll.addView(items, new HorizontalScrollView.LayoutParams(-1, -1));
        return scroll;
    }

    private View mlNavItem(final int i, int active, boolean rail) {
        String[] gr = ML_GROUPS[i];
        boolean on = i == active;
        LinearLayout item = ui.vbox();
        item.setGravity(Gravity.CENTER);
        if (on) item.setBackground(rail ? KxMasterLeague.rect(ui,
                KxUi.alpha(KxMasterLeague.BLUE_HI, 0.16f), 6, KxUi.alpha(KxMasterLeague.BLUE_HI, 0.30f)) : null);
        item.addView(new KxIconView(a, gr[2], on ? KxMasterLeague.BLUE_HI : KxMasterLeague.MUT),
                new LinearLayout.LayoutParams(ui.dp(22), ui.dp(22)));
        String label = !rail && "dev".equals(gr[0]) ? "Progres" : gr[1];
        TextView t = ui.single(label, rail ? 10.5f : 10,
                on ? KxMasterLeague.BLUE_HI : KxMasterLeague.MUT, on);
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
        items.setPadding(ui.dp(5), ui.dp(8), ui.dp(5), ui.dp(8));
        CrestView crest = new CrestView(a);
        bindMyCrest(crest);
        crest.setOnClickListener(v -> open("ml", "Klub"));
        crest.setContentDescription(Lang.t("Klub"));
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ui.dp(42), ui.dp(42));
        cl.bottomMargin = ui.dp(8);
        items.addView(crest, cl);
        for (int i = 0; i < ML_GROUPS.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, ui.dp(58));
            lp.bottomMargin = ui.dp(4);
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
        sv.setBackgroundColor(KxUi.alpha(KxMasterLeague.BG_TOP, 0.92f));
        sv.addView(items, new ScrollView.LayoutParams(-1, -2));
        return sv;
    }

    private View mlIcon(String icon, String desc, View.OnClickListener l) {
        FrameLayout f = new FrameLayout(a);
        f.setBackground(ui.ripple(KxMasterLeague.rect(ui,
                KxUi.alpha(KxMasterLeague.PANEL, 0.86f), 8, KxMasterLeague.LINE), 8));
        KxIconView ic = new KxIconView(a, icon, KxMasterLeague.TXT);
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
        // headerBand() owns the safe-area inset; this wrapper only hosts context tabs.
        LinearLayout bar = ui.vbox();
        bar.setPadding(0, 0, 0, ui.dp(2));
        bar.setBackgroundColor(KxMasterLeague.BG_TOP);
        bar.addView(mlIdentityRow(), new LinearLayout.LayoutParams(-1, -2));
        LinearLayout row = ui.hbox(); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(ui.dp(10), 0, ui.dp(10), 0);
        if (gtabs.length > 1 || g == 0 || KxMasterLeague.topSubTabs(tab) != null)
            row.addView(mlTabs(gtabs), new LinearLayout.LayoutParams(0, ui.dp(42), 1f));
        else {
            TextView title = ui.single(g < 0 ? "Klub" : ML_GROUPS[g][1], 13, KxMasterLeague.TXT, true);
            row.addView(title, new LinearLayout.LayoutParams(0, ui.dp(42), 1f));
        }
        try {
            SeasonData sd = SeasonData.of(NativeCareerRepository.of(host.save()));
            NativeCareerRepository r = NativeCareerRepository.of(host.save());
            if (sd.displayRank() > 0) row.addView(ui.chip("Peringkat " + sd.displayRank(),
                KxMasterLeague.TXT, KxUi.alpha(KxMasterLeague.PANEL, 0.88f)), headerLp(-2));
        } catch (Exception ignored) { }
        LinearLayout go = ui.vbox(); go.setGravity(Gravity.CENTER); go.setPadding(ui.dp(9), ui.dp(3), ui.dp(9), ui.dp(3));
        go.setBackground(ui.ripple(KxMasterLeague.rect(ui, KxMasterLeague.BLUE_HI, 8, 0), 8));
        go.addView(ui.single("Lanjut", 12, KxMasterLeague.ON_BTN, true));
        String cap = mlNextCaption();
        if (cap != null) { TextView sub = ui.single(cap, 8, KxUi.alpha(KxMasterLeague.ON_BTN, 0.82f), false); sub.setMaxLines(1); go.addView(sub); }
        go.setOnClickListener(v -> { if (mlNext != null) mlNext.run(); });
        LinearLayout.LayoutParams gl = headerLp(-2); gl.leftMargin = ui.dp(5); row.addView(go, gl);
        bar.addView(row, new LinearLayout.LayoutParams(-1, -2));
        View line = new View(a); line.setBackgroundColor(ui.LINE);
        bar.addView(line, new LinearLayout.LayoutParams(-1, Math.max(1, ui.dp(1))));
        return bar;
    }

    /** Crest klub aktif + logo KeeyX di kiri; Keluar, mode tampilan dan pengaturan di kanan. */
    private View mlIdentityRow() {
        return headerBand();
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
            TextView tv = ui.single(subs != null ? KxMasterLeague.topSubLabel(t) : mlTabLabel(t), 13,
                    on ? KxMasterLeague.BLUE_HI : KxMasterLeague.MUT, on);
            tv.setLetterSpacing(0.04f);
            tv.setPadding(ui.dp(14), ui.dp(8), ui.dp(14), ui.dp(6));
            tv.setMinHeight(ui.dp(40)); // Sel yang menerima klik 48dp; 2dp sisanya untuk garis aktif.
            cell.addView(tv);
            View ul = new View(a);
            ul.setBackgroundColor(on ? KxMasterLeague.BLUE_HI : 0x00000000);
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
        int contentWidthPx = Math.max(ui.dp(1),
                viewportWidthPx() - (landscape ? ui.dp(navigationRailWidthDp()) : 0));
        int contentWidthDp = Math.round(contentWidthPx / ui.density);
        boolean roomy = contentWidthDp >= 390;
        boolean wideHeader = contentWidthDp >= 680;
        boolean independentWorld = "league".equals(section) || "majesty".equals(section);
        SaveFileCodec.SaveDocument document = host.save();
        boolean localCareer = document != null && !independentWorld;

        LinearLayout bar = ui.vbox();
        bar.setPadding(ui.dp(12), ui.dp(7) + headerTopInset, ui.dp(12), ui.dp(8));
        bar.setClipChildren(false);
        bar.setClipToPadding(false);
        insetHeader = bar;
        insetHeaderBaseTop = ui.dp(7);

        LinearLayout top = ui.hbox();
        top.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout brand = ui.vbox();
        brand.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout lockup = ui.hbox();
        lockup.setGravity(Gravity.CENTER_VERTICAL);
        ImageView appMark = new ImageView(a);
        appMark.setImageResource(VipStatus.active(a)
                ? R.drawable.keeyx_icon_vip : R.drawable.keeyx_icon_regular);
        appMark.setScaleType(ImageView.ScaleType.FIT_CENTER);
        lockup.addView(appMark, new LinearLayout.LayoutParams(ui.dp(27), ui.dp(27)));
        lockup.addView(logoText(20), new LinearLayout.LayoutParams(-2, -2));
        brand.addView(lockup, new LinearLayout.LayoutParams(-2, -2));
        TextView tagline = ui.single("Your Football Career, Your Control.", 8.5f, ui.MUTED, false);
        tagline.setLetterSpacing(0.06f);
        brand.addView(tagline, new LinearLayout.LayoutParams(-2, -2));
        top.addView(brand, new LinearLayout.LayoutParams(0, -2, 1f));

        if (localCareer && contentWidthDp >= 520) {
            try {
                NativeCareerRepository repository = NativeCareerRepository.of(document);
                top.addView(metricChip("euro", KxUi.moneyM(repository.budget()), KxUi.GOLD),
                        headerActionLp(5));
                top.addView(metricChip("coin", KxUi.moneyM(repository.walletBalance()), ui.ACCENT),
                        headerActionLp(5));
            } catch (Exception ignored) { }
        }

        if (roomy && VipStatus.active(a)) {
            TextView vip = ui.chip("VIP", KxUi.INK, KxUi.GOLD);
            vip.setTextSize(9);
            vip.setPadding(ui.dp(9), ui.dp(5), ui.dp(9), ui.dp(5));
            LinearLayout.LayoutParams vipLp = new LinearLayout.LayoutParams(-2, ui.dp(34));
            vipLp.leftMargin = ui.dp(5);
            top.addView(vip, vipLp);
        }

        top.addView(roundIcon("trophy", "Pilih X Universe", v -> open("mode-select", null)),
                headerActionLp(5));
        top.addView(exportBlock(false), headerActionLp(5));
        top.addView(roundIcon("settings", "Pengaturan",
                v -> KxPanels.showSettings(a, ui, v, panelNav())), headerActionLp(5));
        top.addView(roundIcon("power", "Keluar dari aplikasi", v -> confirmExit()),
                headerActionLp(5));

        bar.setBackground(ui.design().surface(ui.PANEL, KxDesignSystem.CARD_RADIUS, ui.LINE));
        bar.addView(top, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout context = ui.hbox();
        context.setGravity(Gravity.CENTER_VERTICAL);
        context.setPadding(ui.dp(2), ui.dp(8), ui.dp(2), 0);

        if (localCareer) {
            CrestView activeCrest = new CrestView(a);
            bindMyCrest(activeCrest);
            activeCrest.setContentDescription(Lang.t("Logo klub aktif"));
            activeCrest.setOnClickListener(v -> {
                if ("ml".equals(section)) open("ml", "Klub");
                else open("club", "Ikhtisar");
            });
            context.addView(activeCrest, new LinearLayout.LayoutParams(ui.dp(25), ui.dp(25)));

            LinearLayout identity = ui.vbox();
            identity.setPadding(ui.dp(8), 0, 0, 0);
            try {
                SeasonData season = SeasonData.of(NativeCareerRepository.of(document));
                identity.addView(ui.single(season.clubName(season.myTeam()), 10.5f, ui.TEXT, true));
                identity.addView(ui.single(season.myLeagueName() + " · Musim " + season.season(),
                        8.5f, ui.MUTED, false));
            } catch (Exception unavailable) {
                identity.addView(ui.single("Karier aktif", 10.5f, ui.TEXT, true));
                identity.addView(ui.single("Data musim", 8.5f, ui.MUTED, false));
            }
            identity.setOnClickListener(v -> {
                if ("ml".equals(section)) open("ml", "Klub");
                else open("club", "Ikhtisar");
            });
            context.addView(identity, new LinearLayout.LayoutParams(0, -2, 1f));
        } else {
            String worldLabel = independentWorld
                    ? ("majesty".equals(section) ? "X MAJESTY · GLOBAL RANKING" : "X LEAGUE · OFFICIAL COMPETITION")
                    : ("ml".equals(section) ? "X LEGACY · PROFESSIONAL CAREER" : "THREE WORLDS. ONE FOOTBALL UNIVERSE");
            TextView world = ui.caps(worldLabel, 8.5f,
                    "majesty".equals(section) ? KxUi.GOLD : ui.ACCENT);
            world.setLetterSpacing(0.08f);
            context.addView(world, new LinearLayout.LayoutParams(0, -2, 1f));
        }

        if (wideHeader) {
            TextView language = ui.chip(Lang.current().toUpperCase(java.util.Locale.ROOT),
                    ui.TEXT, ui.PANEL);
            language.setOnClickListener(v -> host.languagePicker());
            language.setContentDescription(Lang.t("Pilih bahasa"));
            context.addView(language, new LinearLayout.LayoutParams(-2, -2));
            View appearance = roundIcon("drop", "Mode tampilan",
                    v -> KxPanels.showGlass(a, ui, v, panelNav()));
            LinearLayout.LayoutParams appearanceLp = new LinearLayout.LayoutParams(ui.dp(30), ui.dp(30));
            appearanceLp.leftMargin = ui.dp(6);
            context.addView(appearance, appearanceLp);
        }
        // Orientation remains reachable on phones as well as tablets and desktop-sized windows.
        View rotate = rotateButton();
        LinearLayout.LayoutParams rotateLp = new LinearLayout.LayoutParams(ui.dp(30), ui.dp(30));
        rotateLp.leftMargin = ui.dp(6);
        context.addView(rotate, rotateLp);
        bar.addView(context, new LinearLayout.LayoutParams(-1, -2));
        View accentEdge = new View(a);
        accentEdge.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{ui.ACCENT, KxUi.alpha(ui.ACCENT, 0.46f), 0x00000000}));
        bar.addView(accentEdge, new LinearLayout.LayoutParams(-1, Math.max(1, ui.dp(1))));
        return bar;
    }

    private LinearLayout.LayoutParams headerActionLp(int leftMarginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ui.dp(34), ui.dp(34));
        lp.leftMargin = ui.dp(leftMarginDp);
        return lp;
    }

    private View metricChip(String icon, String value, int color) {
        LinearLayout chip = ui.hbox();
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(ui.dp(6), ui.dp(4), ui.dp(7), ui.dp(4));
        chip.setBackground(ui.rect(KxUi.alpha(ui.PANEL, 0.92f), 99, ui.LINE));
        chip.addView(new KxIconView(a, icon, color),
                new LinearLayout.LayoutParams(ui.dp(13), ui.dp(13)));
        TextView amount = ui.single(value, 8.8f, ui.TEXT, true);
        LinearLayout.LayoutParams valueLp = new LinearLayout.LayoutParams(-2, -2);
        valueLp.leftMargin = ui.dp(4);
        chip.addView(amount, valueLp);
        chip.setContentDescription(value);
        return chip;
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
        f.setBackground(ui.ripple(ui.rect(KxUi.alpha(ui.PANEL, 0.82f),
                18, KxUi.alpha(ui.ACCENT, 0.24f)), 18));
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
            items.setPadding(ui.dp(5), ui.dp(12), ui.dp(5), ui.dp(12));
            for (String[] item : NAV) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, ui.dp(52));
                lp.bottomMargin = ui.dp(4);
                items.addView(dockItem(item[0], item[1], item[2], false, true), lp);
            }
            ScrollView scroll = new ScrollView(a);
            scroll.setVerticalScrollBarEnabled(false);
            scroll.addView(items, new ScrollView.LayoutParams(-1, -2));
            scroll.setBackground(ui.card(ui.BG2, 16));
            return scroll;
        }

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
        GradientDrawable navBg = ui.design().surface(ui.PANEL, 17, ui.LINE);
        navBg.setCornerRadii(new float[]{
                ui.dp(17), ui.dp(17), ui.dp(17), ui.dp(17), 0, 0, 0, 0
        });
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
        topLine.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{ui.ACCENT, KxUi.alpha(ui.ACCENT, 0.24f), 0x00000000}));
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
        item.setPadding(ui.dp(4), ui.dp(5), ui.dp(4), ui.dp(4));
        item.setMinimumWidth(ui.dp(60));
        if (on) {
            GradientDrawable selected = ui.design().surface(
                    KxUi.alpha(ui.ACCENT, vertical ? 0.29f : 0.25f),
                    vertical ? 10 : 12,
                    KxUi.alpha(ui.ACCENT, 0.92f));
            item.setBackground(ui.ripple(selected, vertical ? 10 : 12));
            if (!ui.lite) item.setElevation(ui.dp(vertical ? 5 : 4));
        }
        KxIconView ic = new KxIconView(a, icon, on ? ui.ACCENT : ui.MUTED);
        item.addView(ic, new LinearLayout.LayoutParams(ui.dp(vertical ? 22 : 20), ui.dp(vertical ? 22 : 20)));
        TextView t = ui.single(Lang.t(label), vertical ? 9.5f : 9f,
                on ? ui.TEXT : ui.MUTED, on);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setPadding(0, ui.dp(4), 0, 0);
        item.addView(t, new LinearLayout.LayoutParams(-1, -2));
        if (on && vertical) {
            item.setElevation(ui.lite ? 0 : ui.dp(3));
        }
        if (on && !vertical) {
            View activeLine = new View(a);
            activeLine.setBackground(ui.rect(ui.ACCENT, 3, 0));
            if (!ui.lite) activeLine.setElevation(ui.dp(2));
            LinearLayout.LayoutParams markerLp = new LinearLayout.LayoutParams(ui.dp(24), ui.dp(2));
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
        tabsRow.setPadding(ui.dp(12), ui.dp(5), ui.dp(12), ui.dp(5));
        for (String t : tabs(section)) {
            boolean on = t.equals(tab);
            LinearLayout cell = ui.vbox();
            cell.setGravity(Gravity.CENTER);
            TextView label = ui.single(Lang.t(t), 12, on ? ui.TEXT : ui.MUTED, on);
            label.setGravity(Gravity.CENTER);
            label.setPadding(ui.dp(15), 0, ui.dp(15), 0);
            cell.addView(label, new LinearLayout.LayoutParams(-2, 0, 1f));
            if (on) {
                GradientDrawable active = ui.design().surface(
                        KxUi.alpha(ui.ACCENT, 0.20f), 11, KxUi.alpha(ui.ACCENT, 0.78f));
                cell.setBackground(ui.ripple(active, 11));
            }
            cell.setSelected(on);
            cell.setContentDescription(on ? Lang.t(t) + Lang.t(", dipilih") : Lang.t(t));
            cell.setOnClickListener(v -> open(section, t));
            tabsRow.addView(cell, new LinearLayout.LayoutParams(-2, -1));
        }
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setFillViewport(true);
        hs.setBackgroundColor(ui.BG);
        hs.addView(tabsRow, new HorizontalScrollView.LayoutParams(-2, -1));
        return hs;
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
        if (d == null) return new String[]{"KeeyX", "Your Football Career, Your Control."};
        try {
            SeasonData sd = SeasonData.of(NativeCareerRepository.of(d));
            String sub = (VipStatus.active(a) ? "VIP · " : "") + sd.myLeagueName() + " · Musim " + sd.season() + " · " + KxUi.money(NativeCareerRepository.of(d).budget());
            return new String[]{sd.clubName(sd.myTeam()), sub};
        } catch (Exception e) {
            return new String[]{"KeeyX", ""};
        }
    }

}
