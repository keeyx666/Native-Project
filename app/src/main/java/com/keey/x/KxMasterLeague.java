package com.keey.x;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Master League native. Mengikuti token warna dan hierarki permukaan index.html tanpa membawa HTML/WebView.
 * Menu samping (lanskap) / pil atas (potret), bilah status, dan navigasi bawah tetap native.
 */
public final class KxMasterLeague {
    // ---- palet: tata letak eFootball PC, warna mengikuti tema UI (logo klub / warna pilihan sendiri)
    static int BG_TOP = 0xFF0B1040, BG_BOT = 0xFF04061A, BAND = 0xFF1B2C9C;
    static int PANEL = 0xFF1C1F2E, PANEL2 = 0xFF272B3D, LINE = 0x2EFFFFFF;
    static int YEL = 0xFFE4F20F, BLUE = 0xFF1E2BD4, BLUE_HI = 0xFF3D4CFF, BLUE_DK = 0xFF141C8E, RED = 0xFFE3182E;
    static int TXT = 0xFFFFFFFF, MUT = 0xFF9AA3C4, GRN = 0xFF2EE58A, ON_BTN = 0xFFFFFFFF;
    /** Teks gelap di atas kartu terang (item menu terpilih, tabel). */
    static int INK = 0xFF0B0F2E, CARD_HI = 0xFFF6F7FF, SOFT = 0xFFDDE2FF;

    /** Ambil warna dari tema aktif (ThemeManager → KxUi): sama dengan tampilan index. */
    static void applyTheme(KxUi ui) {
        if (ui == null) return;
        int acc = ui.BRAND ? ui.LG_R : ui.ACCENT, acc2 = ui.BRAND ? ui.LG_B : ui.ACCENT2;
        // Match index.html tokens: --bg, --bg2, --card, --line, --tx, --mut, --ac, --ac2.
        // Master League uses the same base surface hierarchy; only the active theme supplies accents.
        BG_BOT = ui.BG;
        BG_TOP = ui.BG2;
        BAND = KxUi.alpha(acc, 0.10f);
        PANEL = ui.PANEL;
        PANEL2 = ui.PANEL2;
        LINE = ui.LINE;
        YEL = ui.BRAND ? ui.LG_RT : ui.ACCENT;
        BLUE = acc2;
        BLUE_HI = acc;
        BLUE_DK = KxUi.mix(acc2, 0xFF000000, 0.35f);
        TXT = ui.TEXT;
        MUT = ui.MUTED;
        ON_BTN = ThemeManager.onColor(KxUi.mix(acc, acc2, 0.5f));
        INK = KxUi.mix(acc2, 0xFF000000, 0.75f);
        CARD_HI = KxUi.mix(acc, 0xFFFFFFFF, 0.92f);
        SOFT = KxUi.mix(acc, 0xFFFFFFFF, 0.80f);
    }

    /** Warna panel dengan alfa (tetap gelap/terang mengikuti tema). */
    static int panelA(float a) { return KxUi.alpha(PANEL, a); }
    static int panel2A(float a) { return KxUi.alpha(PANEL2, a); }

    /** Kaca transparan untuk navbar/statbar: isi tipis dari warna teks tema (gelap/terang ikut tema), garis halus. */
    static GradientDrawable glass(KxUi ui, float fillAlpha, float r, int stroke) {
        return rect(ui, KxUi.alpha(TXT, fillAlpha), r, stroke);
    }

    /** Item navigasi terpilih: tint aksen transparan + garis aksen, teks tetap warna tema. */
    static GradientDrawable glassOn(KxUi ui, float r) {
        return rect(ui, KxUi.alpha(BLUE_HI, 0.16f), r, KxUi.alpha(BLUE_HI, 0.72f));
    }

    public static final String[][] MENU = {
            {"Menu", "home"}, {"Beranda", "home"}, {"Jadwal", "calendar"}, {"Skuad", "pitch"}, {"Klasemen", "trophy"},
            {"Transfer", "transfer"}, {"Perkembangan", "dev"}, {"Keuangan", "finance"}, {"Musim", "season"},
            {"Online", "trophy"}};

    public static String[] tabs() {
        String[] t = new String[MENU.length];
        for (int i = 0; i < MENU.length; i++) t[i] = MENU[i][0];
        return t;
    }

    static final String[] MONTHS = {"Agustus", "September", "Oktober", "November", "Desember", "Januari",
            "Februari", "Maret", "April", "Mei"};

    static Typeface heavy() { return Typeface.create("sans-serif-condensed", Typeface.BOLD); }

    // =================================================================== kerangka

    /** Aksi dari kerangka ke layar (Lanjut = mainkan pekan berikutnya). */
    public interface Chrome {
        void open(String tab);
        void back();
        void next();
    }

    public static View chrome(Activity a, KxUi ui, boolean land, String tab, FrameLayout content,
                              SaveFileCodec.SaveDocument doc, Chrome ch) {
        applyTheme(ui);
        FrameLayout root = new FrameLayout(a);
        root.setBackground(new Bg(ui.dp(1)));
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(topBar(a, ui, land, doc), new LinearLayout.LayoutParams(-1, ui.dp(land ? 54 : 58)));
        if (land) {
            LinearLayout row = new LinearLayout(a);
            row.addView(sideMenu(a, ui, tab, ch), new LinearLayout.LayoutParams(ui.dp(168), -1));
            row.addView(content, new LinearLayout.LayoutParams(0, -1, 1f));
            col.addView(row, new LinearLayout.LayoutParams(-1, 0, 1f));
        } else {
            col.addView(pillMenu(a, ui, tab, ch), new LinearLayout.LayoutParams(-1, ui.dp(46)));
            col.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));
        }
        col.addView(bottomBar(a, ui, land, tab, ch), new LinearLayout.LayoutParams(-1, ui.dp(52)));
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));
        return root;
    }

    private static View topBar(Activity a, KxUi ui, boolean land, SaveFileCodec.SaveDocument doc) {
        FrameLayout f = new FrameLayout(a);
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(ui.dp(14), ui.dp(6), ui.dp(12), ui.dp(6));
        String club = "Master League", sub = "";
        long team = -1;
        int rank = 0;
        double funds = 0;
        boolean window = false;
        try {
            NativeCareerRepository r = NativeCareerRepository.of(doc);
            SeasonData sd = SeasonData.of(r);
            team = sd.myTeam();
            club = sd.clubName(team);
            sub = "Musim " + sd.season() + "  ·  " + sd.myLeagueName();
            rank = sd.displayRank();
            funds = r.budget();
            window = transferWindow(sd);
        } catch (Exception ignored) { }
        CrestView cr = new CrestView(a);
        cr.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(38), ui.dp(38)));
        ClubCrests.get(a).bind(cr, team, club);
        row.addView(cr);
        LinearLayout tl = new LinearLayout(a);
        tl.setOrientation(LinearLayout.VERTICAL);
        tl.setPadding(ui.dp(10), 0, 0, 0);
        TextView n = label(a, club, 17, TXT, true);
        tl.addView(n);
        tl.addView(label(a, sub, 11.5f, MUT, false));
        row.addView(tl, new LinearLayout.LayoutParams(0, -2, 1f));
        if (rank > 0) row.addView(statusChip(a, ui, "#" + rank, "Peringkat"));
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
        cl.leftMargin = ui.dp(6);
        row.addView(statusChip(a, ui, KxUi.money(funds), "Dana"), cl);
        if (window) {
            TextView w = label(a, "■ Jendela Transfer", 11.5f, TXT, true);
            w.setPadding(ui.dp(18), ui.dp(6), ui.dp(12), ui.dp(6));
            w.setBackground(new Slant(RED, ui.dp(12)));
            LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-2, -2);
            wl.leftMargin = ui.dp(8);
            row.addView(w, wl);
        }
        f.addView(row, new FrameLayout.LayoutParams(-1, -1));
        return f;
    }

    private static View statusChip(Activity a, KxUi ui, String value, String desc) {
        LinearLayout c = new LinearLayout(a);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(ui.dp(10), ui.dp(5), ui.dp(12), ui.dp(5));
        c.setBackground(glass(ui, 0.06f, 99, LINE));
        View dot = new View(a);
        dot.setBackground(rect(ui, desc.equals("Dana") ? 0xFFB8C2D8 : YEL, 8, 0));
        c.addView(dot, new LinearLayout.LayoutParams(ui.dp(10), ui.dp(10)));
        TextView t = label(a, value, 12.5f, TXT, true);
        t.setPadding(ui.dp(7), 0, 0, 0);
        c.addView(t);
        c.setContentDescription(desc + " " + value);
        return c;
    }

    private static View sideMenu(Activity a, KxUi ui, String tab, Chrome ch) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(ui.dp(10), ui.dp(10), ui.dp(6), ui.dp(10));
        for (String[] m : MENU) {
            boolean on = m[0].equals(tab);
            LinearLayout it = new LinearLayout(a);
            it.setGravity(Gravity.CENTER_VERTICAL);
            it.setPadding(ui.dp(12), 0, ui.dp(10), 0);
            it.setBackground(ui.ripple(on ? rect(ui, KxUi.alpha(BLUE_HI, 0.18f), 10, KxUi.alpha(BLUE_HI, 0.55f)) : rect(ui, 0x00000000, 10, 0), 10));
            KxIconView ic = new KxIconView(a, m[1], on ? BLUE_HI : MUT);
            it.addView(ic, new LinearLayout.LayoutParams(ui.dp(17), ui.dp(17)));
            TextView t = label(a, m[0], 13.5f, TXT, true);
            t.setPadding(ui.dp(10), 0, 0, 0);
            it.addView(t);
            it.setOnClickListener(v -> ch.open(m[0]));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, ui.dp(42));
            lp.bottomMargin = ui.dp(4);
            box.addView(it, lp);
        }
        ScrollView sv = new ScrollView(a);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(box);
        return sv;
    }

    private static View pillMenu(Activity a, KxUi ui, String tab, Chrome ch) {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(ui.dp(10), ui.dp(4), ui.dp(10), ui.dp(4));
        View sel = null;
        for (String[] m : MENU) {
            boolean on = m[0].equals(tab);
            TextView t = label(a, m[0], 13, on ? TXT : MUT, on);
            t.setGravity(Gravity.CENTER);
            t.setPadding(ui.dp(14), 0, ui.dp(14), 0);
            t.setBackground(ui.ripple(on ? rect(ui, KxUi.alpha(BLUE_HI, 0.20f), 99, KxUi.alpha(BLUE_HI, 0.65f)) : rect(ui, PANEL, 99, LINE), 99));
            t.setOnClickListener(v -> ch.open(m[0]));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -1);
            lp.rightMargin = ui.dp(6);
            lp.height = ui.dp(36);
            row.addView(t, lp);
            if (on) sel = t;
        }
        final HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(row);
        final View s = sel;
        if (s != null) hs.post(() -> hs.scrollTo(Math.max(0, s.getLeft() - ui.dp(40)), 0));
        return hs;
    }

    private static View bottomBar(Activity a, KxUi ui, boolean land, String tab, Chrome ch) {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(ui.dp(12), ui.dp(6), ui.dp(12), ui.dp(8));
        TextView back = label(a, "‹   Kembali", 14, TXT, true);
        back.setGravity(Gravity.CENTER);
        back.setBackground(ui.ripple(rect(ui, PANEL, 10, LINE), 10));
        back.setOnClickListener(v -> ch.back());
        row.addView(back, new LinearLayout.LayoutParams(ui.dp(land ? 160 : 130), -1));
        row.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView next = label(a, "Lanjut   ›", 14, TXT, true);
        next.setGravity(Gravity.CENTER);
        next.setBackground(ui.ripple(rect(ui, BLUE_HI, 10, 0), 10));
        next.setTextColor(ON_BTN);
        next.setOnClickListener(v -> ch.next());
        row.addView(next, new LinearLayout.LayoutParams(ui.dp(land ? 170 : 140), -1));
        return row;
    }

    /** Surface kartu mengikuti .card pada index.html: --card, --line, radius 14dp. */
    static GradientDrawable cardSurface(KxUi ui) {
        return rect(ui, PANEL, 14, LINE);
    }

    /** Surface statistik mengikuti .stat pada index.html: --bg2, --line, radius 12dp. */
    static GradientDrawable statSurface(KxUi ui) {
        return rect(ui, BG_TOP, 12, LINE);
    }

    static TextView blueButton(Activity a, KxUi ui, String s, boolean strong) {
        TextView b = label(a, s, 14, ON_BTN, true);
        b.setGravity(Gravity.CENTER);
        // Match index.html button.pri: solid --ac2, 10dp radius, no legacy sharp eFootball bevel.
        GradientDrawable g = new GradientDrawable();
        g.setColor(strong ? BLUE : PANEL);
        g.setCornerRadius(ui.dp(10));
        if (!strong) g.setStroke(Math.max(1, ui.dp(1)), LINE);
        b.setTextColor(strong ? ON_BTN : TXT);
        b.setBackground(ui.ripple(g, 10));
        return b;
    }

    static TextView whiteButton(Activity a, KxUi ui, String s) {
        TextView b = label(a, s, 14, TXT, true);
        b.setGravity(Gravity.CENTER);
        // Secondary button follows index.html: --card surface, --line border, 10dp radius.
        b.setBackground(ui.ripple(rect(ui, PANEL, 10, LINE), 10));
        return b;
    }

    static TextView label(Activity a, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(a);
        t.setText(Lang.t(s));
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setIncludeFontPadding(false);
        if (bold) t.setTypeface(heavy());
        return t;
    }

    static GradientDrawable rect(KxUi ui, int fill, float r, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(ui.dp(r));
        if (stroke != 0) g.setStroke(Math.max(1, ui.dp(1)), stroke);
        return g;
    }

    /** Pekan pertama (pramusim, Juli–Agustus) dan pertengahan musim (Januari) = jendela transfer. */
    static boolean transferWindow(SeasonData sd) {
        JSONObject st = sd.myState();
        if (st == null) return false;
        int cur = sd.currentRound(st), n = Math.max(1, sd.totalRounds(st));
        return cur <= 1 || cur == n / 2 + 1;
    }

    static int monthOfRound(int round, int rounds) {
        int n = Math.max(1, rounds);
        return Math.max(0, Math.min(MONTHS.length - 1, (round - 1) * MONTHS.length / n));
    }

    /** Latar native mengikuti permukaan dasar index.html; tanpa pita dekoratif eFootball lama. */
    static final class Bg extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final float px;
        Bg(float px) { this.px = px; }
        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            p.setColor(BG_BOT);
            c.drawRect(b, p);
            p.setColorFilter(null);
            p.setShader(null);
        }
        @Override public void setAlpha(int alpha) { }
        @Override public void setColorFilter(ColorFilter cf) { }
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }

    /** Pita miring merah (Jendela Transfer). */
    static final class Slant extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final float cut;
        Slant(int color, float cut) { p.setColor(color); this.cut = cut; }
        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            path.reset();
            path.moveTo(b.left + cut, b.top);
            path.lineTo(b.right, b.top);
            path.lineTo(b.right, b.bottom);
            path.lineTo(b.left, b.bottom);
            path.close();
            c.drawPath(path, p);
        }
        @Override public void setAlpha(int alpha) { p.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { p.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    // =================================================================== layar

    /** Aksi layar ke aplikasi (dipasang GameScreens). */
    public interface Actions {
        void editPlayer(int index);
        /** Isi tab lama (Transfer, Perkembangan, Keuangan) di dalam kerangka Master League. */
        View delegate(String section, String tab);
        void refresh();
        void showSub(View v);
        void toast(String m);
        SaveFileCodec.SaveDocument doc();
        void buy(String worldId, String name, boolean free);
        void sell(String worldId, String name, long club, double value);
    }

    private final Activity a;
    private final KxUi ui;
    private final boolean land;
    private final NativeCareerRepository repo;
    private final SeasonData sd;
    private final Actions act;
    private static int selRound = -1;
    private static String selCard;
    private Map<Long, Integer> strengthCache;

    public KxMasterLeague(Activity a, KxUi ui, boolean land, NativeCareerRepository repo, SeasonData sd, Actions act) {
        this.a = a;
        this.ui = ui;
        this.land = land;
        this.repo = repo;
        this.sd = sd;
        this.act = act;
        applyTheme(ui);
    }

    public View page(String tab) throws JSONException {
        final View content;
        switch (tab == null ? "Beranda" : tab) {
            case "Jadwal": content = schedule(); break;
            case "Skuad": content = squad(); break;
            case "Klasemen": content = table(); break;
            case "Transfer": content = transfer(); break;
            case "Perkembangan": content = development(); break;
            case "Keuangan": content = new KxMlPages(this, a, ui, land, repo, sd, act).finance(); break;
            case "Musim": content = new KxMlPages(this, a, ui, land, repo, sd, act).season(); break;
            case "Online":
                content = act.delegate("home", "Online");
                if (content == null) content = emptyPanel("Halaman Online belum tersedia");
                break;
            default: content = home(); break;
        }
        // Transisi halaman native yang ringan; tidak mengubah state atau listener layar.
        content.setAlpha(0f);
        content.setTranslationY(ui.dp(5));
        content.animate().alpha(1f).translationY(0f).setDuration(170L).start();
        return content;
    }

    LinearLayout pageBox() {
        LinearLayout p = new LinearLayout(a);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(ui.dp(land ? 14 : 12), ui.dp(10), ui.dp(land ? 18 : 12), ui.dp(16));
        return p;
    }

    View scroll(View v) {
        ScrollView s = new ScrollView(a);
        s.setFillViewport(true);
        s.addView(v);
        return s;
    }

    TextView title(String s) {
        TextView t = label(a, s, land ? 24 : 22, TXT, true);
        t.setShadowLayer(0, 0, 0, 0);
        t.setPadding(0, 0, 0, ui.dp(10));
        return t;
    }

    CrestView crest(long id, int sizeDp) {
        CrestView v = new CrestView(a);
        v.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(sizeDp), ui.dp(sizeDp)));
        ClubCrests.get(a).bind(v, id, sd.clubName(id));
        return v;
    }

    /** Kekuatan tim = rata-rata OVR 11 terbaik di data dunia. */
    int strength(long club) {
        if (strengthCache == null) {
            strengthCache = new HashMap<>();
            try {
                JSONObject w = repo.metaObject("iml_world_v1");
                JSONObject ps = w == null ? null : w.optJSONObject("players");
                Map<Long, List<Integer>> by = new HashMap<>();
                if (ps != null) {
                    java.util.Iterator<String> it = ps.keys();
                    while (it.hasNext()) {
                        JSONObject r = ps.optJSONObject(it.next());
                        if (r == null || "retired".equals(r.optString("status"))) continue;
                        long c = r.optLong("club", -1);
                        int o = NewCareer.recOvr(r);
                        if (c < 0 || o <= 0) continue;
                        List<Integer> l = by.get(c);
                        if (l == null) by.put(c, l = new ArrayList<>());
                        l.add(o);
                    }
                }
                for (Map.Entry<Long, List<Integer>> e : by.entrySet()) {
                    List<Integer> o = e.getValue();
                    Collections.sort(o, Collections.reverseOrder());
                    int n = Math.min(11, o.size()), sum = 0;
                    for (int i = 0; i < n; i++) sum += o.get(i);
                    strengthCache.put(e.getKey(), Math.round(sum / (float) n));
                }
            } catch (Exception ignored) { }
        }
        Integer v = strengthCache.get(club);
        return v == null ? 0 : v;
    }

    // ------------------------------------------------------------------ Beranda

    private View home() throws JSONException {
        LinearLayout p = pageBox();
        p.addView(title("Master League"));
        long me = sd.myTeam();
        SeasonData.Match next = sd.nextMatch();
        View hero = next != null ? matchPanel(next, me) : emptyPanel("Musim liga selesai");
        LinearLayout tiles = new LinearLayout(a);
        tiles.setOrientation(LinearLayout.VERTICAL);
        String[][] items = {
                {"Jadwal", "calendar", "Kalender laga per bulan"},
                {"Skuad", "pitch", "Susunan pemain & cadangan"},
                {"Klasemen", "trophy", "Peringkat liga"},
                {"Transfer", "transfer", "Pasar, tawaran, pemain bebas"},
                {"Perkembangan", "dev", "Catatan, akademi, latihan"},
                {"Keuangan", "finance", "Dana, gaji, riwayat"},
                {"Musim", "season", "Statistik, Eropa, riwayat"},
                {"Online", "trophy", "Liga resmi KeeyX · skuad tervalidasi"}};
        int cols = land ? 3 : 2;
        LinearLayout row = null;
        for (int i = 0; i < items.length; i++) {
            if (i % cols == 0) {
                row = new LinearLayout(a);
                LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, ui.dp(land ? 112 : 104));
                rl.bottomMargin = ui.dp(8);
                tiles.addView(row, rl);
            }
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -1, 1f);
            if (i % cols > 0) tl.leftMargin = ui.dp(8);
            final String tab = items[i][0];
            row.addView(menuTile(items[i][0], items[i][1], items[i][2], i == 0, v -> openTab(tab)), tl);
        }
        if (land) {
            LinearLayout r = new LinearLayout(a);
            r.addView(hero, new LinearLayout.LayoutParams(0, -2, 1.05f));
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1.5f);
            tl.leftMargin = ui.dp(12);
            r.addView(tiles, tl);
            p.addView(r);
        } else {
            p.addView(hero);
            p.addView(tiles, margins(0, 12, 0, 0));
        }
        try { p.addView(new KxMlFans(this, a, ui, land, repo, sd, act).card(), margins(0, 12, 0, 0)); }
        catch (RuntimeException ignored) { }
        p.addView(recent(me), margins(0, 12, 0, 0));
        return scroll(p);
    }

    private void openTab(String tab) {
        GameShell sh = shellRef;
        if (sh != null) sh.open("ml", tab);
    }

    /** Buka layar di luar Master League (mis. editor dana). */
    void open(String section, String tab) {
        GameShell sh = shellRef;
        if (sh != null) sh.open(section, tab);
    }

    private static GameShell shellRef;
    public static void bindShell(GameShell s) { shellRef = s; }

    private View menuTile(String t, String icon, String sub, boolean first, View.OnClickListener l) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(ui.dp(14), ui.dp(12), ui.dp(12), ui.dp(10));
        c.setBackground(ui.ripple(rect(ui, first ? CARD_HI : panel2A(0.9f), 6, first ? 0 : LINE), 6));
        KxIconView ic = new KxIconView(a, icon, first ? BLUE : BLUE_HI);
        c.addView(ic, new LinearLayout.LayoutParams(ui.dp(28), ui.dp(28)));
        TextView tt = label(a, t, 18, first ? INK : TXT, true);
        tt.setPadding(0, ui.dp(10), 0, ui.dp(3));
        c.addView(tt);
        TextView st = label(a, sub, 11.5f, first ? KxUi.mix(INK, 0xFFFFFFFF, 0.4f) : MUT, false);
        c.addView(st);
        c.setOnClickListener(l);
        return c;
    }

    View emptyPanel(String s) {
        LinearLayout b = new LinearLayout(a);
        b.setGravity(Gravity.CENTER);
        b.setBackground(rect(ui, panelA(0.9f), 6, LINE));
        b.addView(label(a, s, 14, MUT, true));
        b.setMinimumHeight(ui.dp(150));
        return b;
    }

    /** Panel laga seperti "Matchday 3" eFootball: logo besar, V, nama, kekuatan di pita hijau. */
    private View matchPanel(SeasonData.Match m, long me) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(rect(ui, KxUi.mix(BLUE, PANEL, 0.82f), 6, KxUi.alpha(BLUE_HI, 0.35f)));
        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(4));
        head.addView(label(a, "Pekan " + m.round, 14, TXT, true), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView ha = label(a, m.home == me ? "Kandang" : m.away == me ? "Tandang" : "Liga", 11, INK, true);
        ha.setPadding(ui.dp(10), ui.dp(4), ui.dp(10), ui.dp(4));
        ha.setBackground(rect(ui, CARD_HI, 10, 0));
        head.addView(ha);
        box.addView(head);
        TextView when = label(a, monthLabel(m.round), 11.5f, MUT, false);
        when.setPadding(ui.dp(12), 0, ui.dp(12), ui.dp(6));
        box.addView(when);

        FrameLayout stage = new FrameLayout(a);
        GradientDrawable sg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{KxUi.mix(BLUE_HI, PANEL, 0.55f), KxUi.mix(BLUE, BG_BOT, 0.75f)});
        stage.setBackground(sg);
        LinearLayout tr = new LinearLayout(a);
        tr.setGravity(Gravity.CENTER);
        tr.setPadding(ui.dp(10), ui.dp(14), ui.dp(10), ui.dp(10));
        for (int s = 0; s < 2; s++) {
            long id = s == 0 ? m.home : m.away;
            LinearLayout t = new LinearLayout(a);
            t.setOrientation(LinearLayout.VERTICAL);
            t.setGravity(Gravity.CENTER_HORIZONTAL);
            CrestView c = crest(id, land ? 72 : 64);
            t.addView(c);
            TextView nm = label(a, sd.clubName(id), 13.5f, TXT, true);
            nm.setGravity(Gravity.CENTER);
            nm.setPadding(0, ui.dp(8), 0, 0);
            t.addView(nm, new LinearLayout.LayoutParams(-1, -2));
            tr.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            if (s == 0) {
                String mid = m.played() ? m.hg + " - " + m.ag : "V";
                TextView v = label(a, mid, m.played() ? 26 : 40, TXT, true);
                v.setShadowLayer(ui.dp(8), 0, 0, BLUE_HI);
                v.setPadding(ui.dp(6), 0, ui.dp(6), ui.dp(16));
                tr.addView(v);
            }
        }
        stage.addView(tr, new FrameLayout.LayoutParams(-1, -2));
        box.addView(stage);

        LinearLayout str = new LinearLayout(a);
        GradientDrawable gg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{BLUE_HI, BLUE_DK});
        str.setBackground(gg);
        for (int s = 0; s < 2; s++) {
            long id = s == 0 ? m.home : m.away;
            LinearLayout c = new LinearLayout(a);
            c.setOrientation(LinearLayout.VERTICAL);
            c.setGravity(Gravity.CENTER);
            c.setPadding(0, ui.dp(6), 0, ui.dp(8));
            c.addView(label(a, "Kekuatan", 10.5f, KxUi.alpha(ON_BTN, 0.85f), false));
            int st = strength(id);
            c.addView(label(a, st > 0 ? String.valueOf(st) : "-", 20, ON_BTN, true));
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, -2, 1f);
            if (s == 1) cl.leftMargin = ui.dp(2);
            str.addView(c, cl);
            if (s == 0) { View d = new View(a); d.setBackgroundColor(0x55FFFFFF); str.addView(d, new LinearLayout.LayoutParams(ui.dp(1), -1)); }
        }
        box.addView(str);
        // performa 5 laga
        LinearLayout fr = new LinearLayout(a);
        fr.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(10));
        fr.addView(formRow(sd.form(m.home, 5)), new LinearLayout.LayoutParams(0, -2, 1f));
        View fa = formRow(sd.form(m.away, 5));
        ((LinearLayout) fa).setGravity(Gravity.END);
        fr.addView(fa, new LinearLayout.LayoutParams(0, -2, 1f));
        box.addView(fr);
        return box;
    }

    private View formRow(String form) {
        LinearLayout r = new LinearLayout(a);
        String f = form == null ? "" : form;
        for (int i = 0; i < 5; i++) {
            char c = i < f.length() ? f.charAt(i) : 0;
            TextView t = label(a, c == 0 ? "–" : String.valueOf(c), 10.5f, TXT, true);
            t.setGravity(Gravity.CENTER);
            int col = c == 'M' ? 0xFF13A35A : c == 'S' ? 0xFF7A8099 : c == 'K' ? RED : 0x33FFFFFF;
            t.setBackground(rect(ui, col, 3, 0));
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(ui.dp(20), ui.dp(20));
            l.rightMargin = ui.dp(4);
            r.addView(t, l);
        }
        return r;
    }

    private String monthLabel(int round) {
        JSONObject st = sd.myState();
        int n = st == null ? sd.rounds() : Math.max(1, sd.totalRounds(st));
        return MONTHS[monthOfRound(round, n)] + "  ·  " + "Liga " + sd.myLeagueName();
    }

    private View recent(long me) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(rect(ui, panelA(0.9f), 6, LINE));
        box.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(6));
        box.addView(label(a, "Hasil terakhir", 14, YEL, true), margins(0, 0, 0, 6));
        JSONObject st = sd.myState();
        List<SeasonData.Match> all = st == null ? new ArrayList<SeasonData.Match>() : sd.teamMatches(st, me);
        List<SeasonData.Match> played = new ArrayList<>();
        for (SeasonData.Match m : all) if (m.played()) played.add(m);
        if (played.isEmpty()) { box.addView(label(a, "Belum ada laga dimainkan musim ini.", 12.5f, MUT, false), margins(0, 2, 0, 8)); return box; }
        for (int i = Math.max(0, played.size() - 5); i < played.size(); i++) {
            SeasonData.Match m = played.get(i);
            LinearLayout r = new LinearLayout(a);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(0, ui.dp(5), 0, ui.dp(5));
            char res = m.resultFor(me);
            TextView b = label(a, String.valueOf(res), 11, TXT, true);
            b.setGravity(Gravity.CENTER);
            b.setBackground(rect(ui, res == 'M' ? 0xFF13A35A : res == 'K' ? RED : 0xFF7A8099, 3, 0));
            r.addView(b, new LinearLayout.LayoutParams(ui.dp(22), ui.dp(22)));
            TextView pk = label(a, "P" + m.round, 11, MUT, false);
            pk.setPadding(ui.dp(8), 0, ui.dp(6), 0);
            r.addView(pk, new LinearLayout.LayoutParams(ui.dp(40), -2));
            TextView hn = label(a, sd.clubName(m.home), 13, m.home == me ? YEL : TXT, true);
            hn.setGravity(Gravity.END);
            r.addView(hn, new LinearLayout.LayoutParams(0, -2, 1f));
            r.addView(crestSmall(m.home));
            TextView sc = label(a, m.hg + " - " + m.ag, 14, TXT, true);
            sc.setPadding(ui.dp(8), 0, ui.dp(8), 0);
            r.addView(sc);
            r.addView(crestSmall(m.away));
            TextView an = label(a, sd.clubName(m.away), 13, m.away == me ? YEL : TXT, true);
            an.setPadding(ui.dp(4), 0, 0, 0);
            r.addView(an, new LinearLayout.LayoutParams(0, -2, 1f));
            box.addView(r);
        }
        return box;
    }

    private View crestSmall(long id) {
        CrestView c = crest(id, 22);
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(ui.dp(22), ui.dp(22));
        l.leftMargin = ui.dp(4);
        c.setLayoutParams(l);
        return c;
    }

    // ------------------------------------------------------------------ Transfer & Scouting

    static final String[] TR_TABS = {"Pasar", "Scouting", "Daftar jual", "Pemain bebas", "Riwayat"};
    private static String trTab = "Pasar", trPos = "Semua", trQuery = "";
    private static int trStars = 0;
    private static boolean trByValue;

    /** Bintang pasar ala eFootball dari OVR. */
    static int stars(int ovr) {
        return ovr >= 90 ? 5 : ovr >= 85 ? 4 : ovr >= 80 ? 3 : ovr >= 75 ? 2 : 1;
    }

    private static String posGroup(String pos) {
        if (pos == null) return "";
        switch (pos) {
            case "GK": return "GK";
            case "CB": case "LB": case "RB": return "Belakang";
            case "DMF": case "CMF": case "AMF": case "LMF": case "RMF": return "Tengah";
            default: return "Depan";
        }
    }

    private int ageFromBorn(String born) {
        try {
            int by = Integer.parseInt(born.substring(0, 4));
            String d = sd.date();
            int cy = d != null && d.length() >= 4 ? Integer.parseInt(d.substring(0, 4)) : by + 25;
            int bm = Integer.parseInt(born.substring(5, 7)), cm = d != null && d.length() >= 7 ? Integer.parseInt(d.substring(5, 7)) : 7;
            return cy - by - (cm < bm ? 1 : 0);
        } catch (Exception e) { return 0; }
    }

    private View transfer() throws JSONException {
        LinearLayout p = pageBox();
        NativeTransferRepository tr;
        try { tr = new NativeTransferRepository(act.doc()); }
        catch (Exception e) { p.addView(title("Transfer")); p.addView(emptyPanel("Data pasar transfer tidak ada di save")); return scroll(p); }
        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(title(trTab.equals("Pasar") ? "Pasar Transfer" : trTab), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView fund = label(a, KxUi.money(repo.budget()), 13, TXT, true);
        fund.setPadding(ui.dp(10), ui.dp(5), ui.dp(10), ui.dp(5));
        fund.setBackground(rect(ui, panelA(0.85f), 3, LINE));
        head.addView(fund);
        p.addView(head);
        // sub-tab
        LinearLayout tabs = new LinearLayout(a);
        for (String t : TR_TABS) {
            boolean on = t.equals(trTab);
            TextView b = label(a, t, 12.5f, on ? INK : TXT, true);
            b.setGravity(Gravity.CENTER);
            b.setPadding(ui.dp(12), 0, ui.dp(12), 0);
            b.setBackground(ui.ripple(rect(ui, on ? CARD_HI : panelA(0.6f), 3, on ? 0 : LINE), 3));
            b.setOnClickListener(v -> { trTab = t; act.refresh(); });
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, ui.dp(34));
            l.rightMargin = ui.dp(6);
            tabs.addView(b, l);
        }
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(tabs);
        p.addView(hs, margins(0, 0, 0, 10));
        JSONObject win = tr.getWindowStatus();
        boolean open = transferWindow(sd);
        TextView ws = label(a, (open ? "■ Jendela transfer terbuka" : "■ Jendela transfer tutup — tawaran diproses saat jendela buka")
                + (win.optString("to", "").isEmpty() ? "" : "  ·  sampai " + win.optString("to")), 11.5f, open ? YEL : MUT, true);
        p.addView(ws, margins(0, 0, 0, 8));
        long me = sd.myTeam();
        switch (trTab) {
            case "Scouting": scouting(p, tr, me); break;
            case "Daftar jual": sellList(p, tr, me); break;
            case "Pemain bebas": freeList(p, tr); break;
            case "Riwayat": history(p, tr); break;
            default: market(p, tr, me);
        }
        return scroll(p);
    }

    private void market(LinearLayout p, NativeTransferRepository tr, long me) throws JSONException {
        // filter
        LinearLayout f = new LinearLayout(a);
        f.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.EditText q = new android.widget.EditText(a);
        q.setSingleLine(true);
        q.setHint(Lang.t("Cari nama"));
        q.setText(trQuery);
        q.setTextSize(13);
        q.setTextColor(TXT);
        q.setHintTextColor(MUT);
        q.setPadding(ui.dp(10), 0, ui.dp(10), 0);
        q.setBackground(rect(ui, panelA(0.9f), 3, LINE));
        q.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        q.setOnEditorActionListener((v, id, ev) -> { trQuery = q.getText().toString().trim(); act.refresh(); return true; });
        f.addView(q, new LinearLayout.LayoutParams(0, ui.dp(36), 1f));
        TextView sort = blueButton(a, ui, trByValue ? "Urut: Nilai" : "Urut: OVR", false);
        sort.setOnClickListener(v -> { trByValue = !trByValue; act.refresh(); });
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ui.dp(104), ui.dp(36));
        sl.leftMargin = ui.dp(6);
        f.addView(sort, sl);
        p.addView(f, margins(0, 0, 0, 6));
        LinearLayout chips = new LinearLayout(a);
        for (String g : new String[]{"Semua", "GK", "Belakang", "Tengah", "Depan"}) chips.addView(chip(g, g.equals(trPos), v -> { trPos = g; act.refresh(); }));
        for (int st : new int[]{0, 3, 4, 5}) {
            final int s2 = st;
            chips.addView(chip(st == 0 ? "★ Semua" : st + "★+", st == trStars, v -> { trStars = s2; act.refresh(); }));
        }
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(chips);
        p.addView(hs, margins(0, 0, 0, 8));

        JSONArray all = tr.listMarket(me, 3000);
        List<JSONObject> rows = new ArrayList<>();
        String qq = trQuery.toLowerCase(Locale.ROOT);
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o == null) continue;
            if (!"Semua".equals(trPos) && !trPos.equals(posGroup(o.optString("position")))) continue;
            if (trStars > 0 && stars(o.optInt("overall")) < trStars) continue;
            if (!qq.isEmpty()
                    && !o.optString("name", "").toLowerCase(Locale.ROOT).contains(qq)
                    && !o.optString("position", "").toLowerCase(Locale.ROOT).contains(qq)
                    && !o.optString("club_name", "").toLowerCase(Locale.ROOT).contains(qq)) continue;
            rows.add(o);
        }
        if (trByValue) Collections.sort(rows, (x, y) -> Double.compare(y.optDouble("value"), x.optDouble("value")));
        p.addView(label(a, rows.size() + " pemain", 11.5f, MUT, false), margins(0, 0, 0, 6));
        int n = Math.min(rows.size(), 80);
        for (int i = 0; i < n; i++) p.addView(marketRow(rows.get(i), false), margins(0, 0, 0, 6));
        if (rows.size() > n) p.addView(label(a, "Tampil 80 teratas. Persempit dengan filter atau cari nama.", 11.5f, MUT, false));
    }

    private TextView chip(String s, boolean on, View.OnClickListener l) {
        TextView t = label(a, s, 12, on ? INK : TXT, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(ui.dp(12), 0, ui.dp(12), 0);
        t.setBackground(ui.ripple(rect(ui, on ? YEL : panelA(0.7f), 14, on ? 0 : LINE), 14));
        if (on) t.setTextColor(ThemeManager.onColor(YEL));
        t.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, ui.dp(30));
        lp.rightMargin = ui.dp(6);
        t.setLayoutParams(lp);
        return t;
    }

    /** Baris pemain seperti daftar "Standard Player": foto kartu, OVR/posisi, nama, klub, bintang, nilai. */
    private View marketRow(JSONObject o, boolean mine) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(ui.dp(8), ui.dp(6), ui.dp(10), ui.dp(6));
        r.setBackground(ui.ripple(rect(ui, panel2A(0.92f), 4, LINE), 4));
        String card = String.valueOf(o.opt("card"));
        String name = o.optString("name", "Pemain"), pos = o.optString("position", "");
        int ovr = o.optInt("overall");
        FrameLayout pic = new FrameLayout(a);
        pic.setBackground(rect(ui, KxUi.mix(BLUE, PANEL, 0.5f), 3, 0));
        PlayerPhotoView ph = new PlayerPhotoView(a);
        ph.setPlayer(name, pos);
        ph.setCard(card);
        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(ui.dp(40), ui.dp(40));
        pl.gravity = Gravity.BOTTOM | Gravity.END;
        pic.addView(ph, pl);
        TextView ot = label(a, ovr + "\n" + pos, 10.5f, TXT, true);
        ot.setSingleLine(false);
        ot.setMaxLines(2);
        ot.setShadowLayer(ui.dp(2), 0, 0, 0xCC000000);
        FrameLayout.LayoutParams otl = new FrameLayout.LayoutParams(-2, -2);
        otl.setMargins(ui.dp(3), ui.dp(2), 0, 0);
        pic.addView(ot, otl);
        r.addView(pic, new LinearLayout.LayoutParams(ui.dp(54), ui.dp(48)));
        LinearLayout mid = new LinearLayout(a);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.setPadding(ui.dp(10), 0, ui.dp(6), 0);
        mid.addView(label(a, name, 14, TXT, true));
        long club = o.optLong("club_id", -1);
        int age = ageFromBorn(o.optString("born", ""));
        String sub = (club > 0 ? sd.clubName(club) : "Bebas kontrak") + (age > 0 ? "  ·  " + age + " th" : "");
        mid.addView(label(a, sub, 11.5f, MUT, false), margins(0, 3, 0, 0));
        StringBuilder sb = new StringBuilder();
        int st = stars(ovr);
        for (int i = 0; i < 5; i++) sb.append(i < st ? '★' : '☆');
        mid.addView(label(a, sb.toString(), 11, YEL, false), margins(0, 2, 0, 0));
        r.addView(mid, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout right = new LinearLayout(a);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.END);
        right.addView(label(a, KxUi.moneyM(o.optDouble("value")), 13.5f, TXT, true));
        right.addView(label(a, "Gaji " + KxUi.moneyK(o.optDouble("wage")) + "/mg", 10.5f, MUT, false), margins(0, 3, 0, 0));
        r.addView(right);
        r.setOnClickListener(v -> act.showSub(scoutReport(o, mine)));
        return r;
    }

    private void scouting(LinearLayout p, NativeTransferRepository tr, long me) throws JSONException {
        p.addView(label(a, "Bakat muda terbaik (umur ≤ 21, potensi tertinggi)", 12.5f, TXT, true), margins(0, 0, 0, 8));
        JSONArray all = tr.listMarket(me, 3000);
        List<JSONObject> young = new ArrayList<>();
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o == null) continue;
            int age = ageFromBorn(o.optString("born", ""));
            if (age > 0 && age <= 21) young.add(o);
        }
        Collections.sort(young, (x, y) -> y.optInt("pa") - x.optInt("pa"));
        if (young.isEmpty()) p.addView(emptyPanel("Belum ada laporan scout"));
        for (int i = 0; i < Math.min(40, young.size()); i++) p.addView(marketRow(young.get(i), false), margins(0, 0, 0, 6));
    }

    private void sellList(LinearLayout p, NativeTransferRepository tr, long me) throws JSONException {
        JSONArray own = tr.listClubPlayers(me);
        List<JSONObject> l = new ArrayList<>();
        for (int i = 0; i < own.length(); i++) if (own.optJSONObject(i) != null) l.add(own.optJSONObject(i));
        Collections.sort(l, (x, y) -> Double.compare(y.optDouble("value"), x.optDouble("value")));
        p.addView(label(a, "Ketuk pemain untuk laporan & jual", 11.5f, MUT, false), margins(0, 0, 0, 6));
        if (l.isEmpty()) p.addView(emptyPanel("Tidak ada pemain klub"));
        for (JSONObject o : l) p.addView(marketRow(o, true), margins(0, 0, 0, 6));
    }

    private void freeList(LinearLayout p, NativeTransferRepository tr) throws JSONException {
        JSONArray fa = tr.listFreeAgents(150);
        p.addView(label(a, fa.length() + " pemain bebas kontrak · tanpa biaya transfer", 11.5f, MUT, false), margins(0, 0, 0, 6));
        if (fa.length() == 0) p.addView(emptyPanel("Tidak ada pemain bebas"));
        for (int i = 0; i < fa.length(); i++) if (fa.optJSONObject(i) != null) p.addView(marketRow(fa.optJSONObject(i), false), margins(0, 0, 0, 6));
    }

    private void history(LinearLayout p, NativeTransferRepository tr) throws JSONException {
        JSONArray h = tr.getTransferHistory(60);
        if (h.length() == 0) { p.addView(emptyPanel("Belum ada transfer")); return; }
        for (int i = 0; i < h.length(); i++) {
            JSONObject it = h.optJSONObject(i);
            if (it == null) continue;
            LinearLayout r = new LinearLayout(a);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8));
            r.setBackground(rect(ui, panel2A(0.85f), 4, LINE));
            LinearLayout m = new LinearLayout(a);
            m.setOrientation(LinearLayout.VERTICAL);
            m.addView(label(a, it.optString("name", it.optString("player", "Transfer")), 13.5f, TXT, true));
            String from = it.optString("from", it.optString("from_club", "")), to = it.optString("to", it.optString("to_club", ""));
            if (!from.isEmpty() || !to.isEmpty()) m.addView(label(a, from + "  →  " + to, 11.5f, MUT, false), margins(0, 3, 0, 0));
            r.addView(m, new LinearLayout.LayoutParams(0, -2, 1f));
            LinearLayout rr = new LinearLayout(a);
            rr.setOrientation(LinearLayout.VERTICAL);
            rr.setGravity(Gravity.END);
            String fee = it.optString("fee", "");
            rr.addView(label(a, fee.isEmpty() || "0".equals(fee) ? "Bebas" : fee, 13, YEL, true));
            rr.addView(label(a, it.optString("date", it.optString("season", "")), 10.5f, MUT, false));
            r.addView(rr);
            p.addView(r, margins(0, 0, 0, 6));
        }
    }

    /** Laporan scout: kartu, wajah, data kontrak, penilaian, lalu tombol tawar / jual. */
    private View scoutReport(JSONObject o, boolean mine) {
        LinearLayout p = pageBox();
        String id = o.optString("world_player_id"), name = o.optString("name", "Pemain"), pos = o.optString("position", "");
        String card = String.valueOf(o.opt("card"));
        int ovr = o.optInt("overall"), pa = o.optInt("pa"), ca = o.optInt("ca");
        long club = o.optLong("club_id", -1);
        boolean free = club == 0;
        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout figBox = new FrameLayout(a);
        figBox.setBackground(rect(ui, panelA(0.4f), 6, LINE));
        KxPlayerFigure fig = new KxPlayerFigure(a);
        List<String> sw = ThemeManager.clubSwatches(club);
        int k1 = sw.isEmpty() ? BLUE : ThemeManager.hex(sw.get(0));
        fig.setKit(k1, sw.size() > 1 ? ThemeManager.hex(sw.get(1)) : 0xFFFFFFFF);
        fig.setPlayer(name, 0, "GK".equals(pos));
        fig.setTattoos(o.optBoolean("tattoos", o.optBoolean("has_tattoos", false)));
        fig.setCard(card);
        figBox.addView(fig, new FrameLayout.LayoutParams(-1, -1));
        top.addView(figBox, new LinearLayout.LayoutParams(ui.dp(land ? 190 : 140), ui.dp(land ? 230 : 190)));
        LinearLayout info = new LinearLayout(a);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(ui.dp(14), 0, 0, 0);
        TextView nm = label(a, name, land ? 26 : 22, YEL, true);
        nm.setSingleLine(false);
        nm.setMaxLines(2);
        info.addView(nm);
        LinearLayout cr = new LinearLayout(a);
        cr.setGravity(Gravity.CENTER_VERTICAL);
        if (club > 0) cr.addView(crest(club, 22));
        TextView cn = label(a, club > 0 ? sd.clubName(club) : "Bebas kontrak", 13, TXT, false);
        cn.setPadding(ui.dp(6), 0, 0, 0);
        cr.addView(cn);
        info.addView(cr, margins(0, 6, 0, 8));
        LinearLayout big = new LinearLayout(a);
        big.setGravity(Gravity.BOTTOM);
        big.addView(label(a, String.valueOf(ovr), 38, TXT, true));
        TextView pp = label(a, pos, 17, TXT, true);
        pp.setPadding(ui.dp(8), 0, 0, ui.dp(4));
        big.addView(pp);
        StringBuilder sb = new StringBuilder("  ");
        for (int i = 0; i < 5; i++) sb.append(i < stars(ovr) ? '★' : '☆');
        TextView stv = label(a, sb.toString(), 15, YEL, false);
        stv.setPadding(0, 0, 0, ui.dp(5));
        big.addView(stv);
        info.addView(big);
        top.addView(info, new LinearLayout.LayoutParams(0, -2, 1f));
        p.addView(top);

        int age = ageFromBorn(o.optString("born", ""));
        String[][] kv = {
                {"Umur", age > 0 ? age + " th" : "-"},
                {"Nilai pasar", KxUi.moneyM(o.optDouble("value"))},
                {"Gaji", KxUi.moneyK(o.optDouble("wage")) + "/mg"},
                {"Kontrak s/d", o.opt("contract_until") == null || o.opt("contract_until") == JSONObject.NULL ? "-" : "Musim " + o.opt("contract_until")}};
        LinearLayout grid = new LinearLayout(a);
        for (String[] k : kv) {
            LinearLayout c = new LinearLayout(a);
            c.setOrientation(LinearLayout.VERTICAL);
            c.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8));
            c.setBackground(rect(ui, panel2A(0.9f), 4, LINE));
            c.addView(label(a, k[0], 10.5f, MUT, false));
            c.addView(label(a, k[1], 14, TXT, true), margins(0, 3, 0, 0));
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, -2, 1f);
            if (grid.getChildCount() > 0) l.leftMargin = ui.dp(6);
            grid.addView(c, l);
        }
        p.addView(grid, margins(0, 12, 0, 10));

        // penilaian scout (dari OVR, CA/PA, umur)
        LinearLayout rep = new LinearLayout(a);
        rep.setOrientation(LinearLayout.VERTICAL);
        rep.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        rep.setBackground(rect(ui, panelA(0.9f), 4, LINE));
        rep.addView(label(a, "Laporan scout", 14, YEL, true), margins(0, 0, 0, 6));
        int growth = pa > 0 && ca > 0 ? Math.max(0, (pa - ca) / 2) : 0;
        String pot = growth >= 25 ? "Potensi sangat tinggi" : growth >= 12 ? "Masih bisa berkembang" : growth > 0 ? "Hampir di puncak" : "Sudah di puncak";
        String verdict = ovr >= 90 ? "Pemain kelas dunia, langsung jadi starter." : ovr >= 85 ? "Pemain inti untuk klub papan atas."
                : ovr >= 80 ? "Pelapis kuat atau starter klub menengah." : ovr >= 75 ? "Pemain rotasi." : "Cadangan atau proyek jangka panjang.";
        TextView vt = new TextView(a);
        vt.setText(Lang.t(verdict) + "\n" + Lang.t(pot) + (growth > 0 ? " (±" + growth + " OVR)" : "") + "."
                + (age > 0 && age >= 31 ? "\n" + Lang.t("Umur 31+: nilai akan turun, kontrak pendek lebih aman.") : ""));
        vt.setTextColor(TXT);
        vt.setTextSize(13);
        vt.setLineSpacing(0, 1.2f);
        rep.addView(vt);
        p.addView(rep);

        LinearLayout btns = new LinearLayout(a);
        if (mine) {
            TextView s = blueButton(a, ui, "Jual / daftarkan", true);
            s.setOnClickListener(v -> act.sell(id, name, club, o.optDouble("value")));
            btns.addView(s, new LinearLayout.LayoutParams(0, ui.dp(42), 1f));
        } else {
            TextView b = blueButton(a, ui, free ? "Rekrut gratis" : "Ajukan tawaran", true);
            b.setOnClickListener(v -> act.buy(id, name, free));
            btns.addView(b, new LinearLayout.LayoutParams(0, ui.dp(42), 1f));
        }
        if (!KxFaces.has(a, card)) {
            TextView d = whiteButton(a, ui, "Unduh wajah");
            d.setOnClickListener(v -> KxFaces.ensure(a, card, ok -> a.runOnUiThread(() -> {
                act.toast(ok ? "Wajah pemain terpasang" : "Wajah tidak ditemukan di pesdb (periksa internet)");
                if (ok) fig.setCard(card);
            })));
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(0, ui.dp(42), 1f);
            dl.leftMargin = ui.dp(8);
            btns.addView(d, dl);
        }
        p.addView(btns, margins(0, 12, 0, 0));
        return scroll(p);
    }

    // ------------------------------------------------------------------ Perkembangan

    static final String[] DEV_TABS = {"Rencana mingguan", "Latihan individu", "Catatan", "Akademi"};
    private static String devTab = "Rencana mingguan";

    View subTabs(String[] tabs, String cur, java.util.function.Consumer<String> pick) {
        LinearLayout row = new LinearLayout(a);
        for (String t : tabs) {
            boolean on = t.equals(cur);
            TextView b = label(a, t, 12.5f, on ? INK : TXT, true);
            b.setGravity(Gravity.CENTER);
            b.setPadding(ui.dp(12), 0, ui.dp(12), 0);
            b.setBackground(ui.ripple(rect(ui, on ? CARD_HI : panelA(0.6f), 3, on ? 0 : LINE), 3));
            b.setOnClickListener(v -> pick.accept(t));
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, ui.dp(34));
            l.rightMargin = ui.dp(6);
            row.addView(b, l);
        }
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(row);
        return hs;
    }

    private View development() throws JSONException {
        LinearLayout p = pageBox();
        p.addView(title(devTab));
        p.addView(subTabs(DEV_TABS, devTab, t -> { devTab = t; act.refresh(); }), margins(0, 0, 0, 10));
        switch (devTab) {
            case "Latihan individu": individual(p); break;
            case "Catatan": growthNotes(p); break;
            case "Akademi": academy(p); break;
            default: weeklyPlan(p);
        }
        return scroll(p);
    }

    static String dayLabel(String d) {
        switch (d == null ? "" : d) {
            case "intense": case "hard": return "Intens";
            case "normal": return "Normal";
            case "recovery": return "Pemulihan";
            default: return "Libur";
        }
    }

    static int dayColor(String d) {
        switch (d == null ? "" : d) {
            case "intense": case "hard": return 0xFFFF5A5A;
            case "normal": return 0xFF46E37A;
            case "recovery": return 0xFF3FB8FF;
            default: return 0xFF7A8099;
        }
    }

    private void weeklyPlan(LinearLayout p) throws JSONException {
        if (repo.readOnlyReason() != null) p.addView(label(a, repo.readOnlyReason(), 12, RED, true), margins(0, 0, 0, 8));
        final JSONObject t;
        try { t = KxTraining.root(repo); } catch (JSONException e) { p.addView(emptyPanel("Data latihan tidak ada di save")); return; }
        final JSONObject plan = t.getJSONObject("plan");
        final JSONArray days = plan.getJSONArray("days");
        p.addView(label(a, "Ketuk hari untuk ganti: Libur → Pemulihan → Normal → Intens", 11.5f, MUT, false), margins(0, 0, 0, 8));
        LinearLayout week = new LinearLayout(a);
        String[] names = {"Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min"};
        for (int i = 0; i < 7; i++) {
            final int di = i;
            boolean match = i == 5, off = i == 6;
            String d = i < 5 ? days.optString(i, "normal") : match ? "match" : "rest";
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
            col.setPadding(ui.dp(3), ui.dp(8), ui.dp(3), ui.dp(8));
            col.setBackground(ui.ripple(rect(ui, match ? KxUi.mix(BLUE, PANEL, 0.4f) : panel2A(0.9f), 4, match ? BLUE_HI : LINE), 4));
            col.addView(label(a, names[i], 12, MUT, true));
            int h = match ? 0 : off ? 8 : 18 + KxTraining.load(d) * 26;
            View bar = new View(a);
            bar.setBackground(rect(ui, match ? 0 : dayColor(d), 2, 0));
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ui.dp(land ? 34 : 22), ui.dp(Math.max(1, h)));
            bl.topMargin = ui.dp(100 - h);
            if (match) {
                TextView m = label(a, "Laga", 13, TXT, true);
                col.addView(m, margins(0, 40, 0, 40));
            } else col.addView(bar, bl);
            TextView lb = label(a, match ? "" : dayLabel(d), 10.5f, match ? TXT : dayColor(d), true);
            lb.setGravity(Gravity.CENTER);
            col.addView(lb, margins(0, 6, 0, 0));
            if (i < 5) col.setOnClickListener(v -> {
                if (repo.readOnlyReason() != null) { act.toast(repo.readOnlyReason()); return; }
                try { days.put(di, KxTraining.next(days.optString(di))); plan.put("auto", false); KxTraining.commit(repo); act.refresh(); }
                catch (JSONException e) { act.toast(GameLabels.msg(e)); }
            });
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, ui.dp(170), 1f);
            if (i > 0) cl.leftMargin = ui.dp(5);
            week.addView(col, cl);
        }
        p.addView(week);
        int load = KxTraining.weekLoad(plan);
        LinearLayout meter = new LinearLayout(a);
        meter.setGravity(Gravity.CENTER_VERTICAL);
        meter.addView(label(a, "Muatan pekan", 12.5f, TXT, true), new LinearLayout.LayoutParams(ui.dp(110), -2));
        android.widget.ProgressBar pb = new android.widget.ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(15);
        pb.setProgress(load);
        int lc = load >= 12 ? 0xFFFF5A5A : load >= 8 ? 0xFF46E37A : 0xFF3FB8FF;
        pb.setProgressTintList(android.content.res.ColorStateList.valueOf(lc));
        pb.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(LINE));
        meter.addView(pb, new LinearLayout.LayoutParams(0, ui.dp(8), 1f));
        TextView lt = label(a, load >= 12 ? "Berat · progres cepat" : load >= 8 ? "Seimbang" : "Ringan · progres lambat", 11.5f, lc, true);
        lt.setPadding(ui.dp(10), 0, 0, 0);
        meter.addView(lt);
        p.addView(meter, margins(0, 12, 0, 14));

        // Phase 62: kesiapan skuad dihitung dari data kesehatan pemain yang sudah tersimpan.
        int roster = repo.playerCount(), injured = 0, tired = 0, fatigueTotal = 0;
        for (int pi = 0; pi < roster; pi++) {
            String pc = repo.cardAt(pi);
            int fatigue = repo.fatigue(pc);
            fatigueTotal += Math.max(0, fatigue);
            boolean hurt = repo.isInjured(pc);
            if (hurt) injured++;
            else if (fatigue >= 50) tired++;
        }
        int ready = Math.max(0, roster - injured - tired);
        LinearLayout prep = new LinearLayout(a);
        prep.setOrientation(LinearLayout.VERTICAL);
        prep.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        prep.setBackground(rect(ui, panel2A(0.92f), 4, LINE));
        prep.addView(label(a, "Persiapan pertandingan", 15, YEL, true));
        prep.addView(label(a, ready + " siap · " + tired + " kelelahan · " + injured + " cedera", 12.5f, TXT, true), margins(0, 5, 0, 3));
        android.widget.ProgressBar readiness = new android.widget.ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        readiness.setMax(Math.max(1, roster));
        readiness.setProgress(ready);
        readiness.setProgressTintList(android.content.res.ColorStateList.valueOf(GRN));
        readiness.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(LINE));
        prep.addView(readiness, new LinearLayout.LayoutParams(-1, ui.dp(7)));
        String advice = injured > 0 ? "Periksa pemain cedera sebelum memilih susunan." :
                tired > 0 ? "Pertimbangkan rotasi pemain dengan kelelahan tinggi." :
                "Skuad siap. Sesuaikan fokus dan intensitas dengan jadwal laga.";
        prep.addView(label(a, advice, 11.5f, MUT, false), margins(0, 6, 0, 0));
        p.addView(prep, margins(0, 0, 0, 10));

        // Phase 63: daftar prioritas pemulihan, hanya membaca data kesehatan save yang sudah ada.
        List<Integer> recoveryOrder = new ArrayList<>();
        for (int ri = 0; ri < roster; ri++) recoveryOrder.add(ri);
        Collections.sort(recoveryOrder, (left, right) -> {
            try {
                String leftCard = repo.cardAt(left), rightCard = repo.cardAt(right);
                int ls = repo.fatigue(leftCard) + (repo.isInjured(leftCard) ? 1000 : 0);
                int rs = repo.fatigue(rightCard) + (repo.isInjured(rightCard) ? 1000 : 0);
                return Integer.compare(rs, ls);
            } catch (JSONException ex) { return 0; }
        });
        LinearLayout recovery = new LinearLayout(a);
        recovery.setOrientation(LinearLayout.VERTICAL);
        recovery.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        recovery.setBackground(rect(ui, panel2A(0.92f), 4, LINE));
        recovery.addView(label(a, "Prioritas pemulihan", 14, TXT, true));
        int shown = 0;
        for (int ri : recoveryOrder) {
            if (shown >= 5) break;
            String rc = repo.cardAt(ri);
            int rf = repo.fatigue(rc);
            boolean hurt = repo.isInjured(rc);
            if (!hurt && rf < 25) continue;
            LinearLayout item = new LinearLayout(a);
            item.setGravity(Gravity.CENTER_VERTICAL);
            TextView nm = label(a, repo.displayName(ri), 12, TXT, true);
            item.addView(nm, new LinearLayout.LayoutParams(0, -2, 1f));
            String status = hurt ? "Cedera" : rf >= 50 ? "Kelelahan tinggi" : "Perlu istirahat";
            int statusColor = hurt ? RED : rf >= 50 ? YEL : MUT;
            item.addView(label(a, status + " · " + rf + "%", 11, statusColor, true));
            recovery.addView(item, margins(0, 7, 0, 0));
            shown++;
        }
        if (shown == 0) recovery.addView(label(a, "Tidak ada pemain dengan kebutuhan pemulihan tinggi.", 11.5f, MUT, false), margins(0, 5, 0, 0));
        else recovery.addView(label(a, "Urutan berdasarkan cedera dan tingkat kelelahan.", 10.5f, MUT, false), margins(0, 7, 0, 0));
        p.addView(recovery, margins(0, 0, 0, 14));

        p.addView(label(a, "Fokus tim", 15, YEL, true), margins(0, 0, 0, 6));
        String f = plan.optString("focus", "attack");
        String[][] fs = {{"attack", "Kombinasi serangan", "Latihan individu menyerang +25%"},
                {"defense", "Organisasi pertahanan", "Latihan individu bertahan +25%"},
                {"stamina", "Cadangan stamina", "Latihan individu fisik +25%"}};
        LinearLayout fr = new LinearLayout(a);
        fr.setOrientation(land ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        for (String[] it : fs) {
            boolean on = it[0].equals(f) || ("defense".equals(it[0]) && "defence".equals(f));
            LinearLayout c = new LinearLayout(a);
            c.setOrientation(LinearLayout.VERTICAL);
            c.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
            c.setBackground(ui.ripple(rect(ui, on ? CARD_HI : panel2A(0.9f), 4, on ? 0 : LINE), 4));
            c.addView(label(a, it[1], 14, on ? INK : TXT, true));
            c.addView(label(a, it[2], 11, on ? KxUi.mix(INK, 0xFFFFFFFF, 0.4f) : MUT, false), margins(0, 3, 0, 0));
            c.setOnClickListener(v -> {
                if (repo.readOnlyReason() != null) { act.toast(repo.readOnlyReason()); return; }
                try { plan.put("focus", it[0]); KxTraining.commit(repo); act.refresh(); } catch (JSONException e) { act.toast(GameLabels.msg(e)); }
            });
            LinearLayout.LayoutParams l = land ? new LinearLayout.LayoutParams(0, -2, 1f) : new LinearLayout.LayoutParams(-1, -2);
            if (fr.getChildCount() > 0) { if (land) l.leftMargin = ui.dp(6); else l.topMargin = ui.dp(6); }
            fr.addView(c, l);
        }
        p.addView(fr);
        TextView note = new TextView(a);
        note.setText(Lang.t("Latihan dihitung tiap pekan dimainkan. Muatan berat mempercepat latihan individu."));
        note.setTextColor(MUT);
        note.setTextSize(11.5f);
        p.addView(note, margins(0, 10, 0, 0));
    }

    private void individual(LinearLayout p) throws JSONException {
        final JSONObject t;
        try { t = KxTraining.root(repo); } catch (JSONException e) { p.addView(emptyPanel("Data latihan tidak ada di save")); return; }
        final JSONObject plan = t.getJSONObject("plan");
        final JSONObject ind = plan.getJSONObject("individual");
        JSONObject pts = t.getJSONObject("points");
        int load = KxTraining.weekLoad(plan);
        p.addView(label(a, ind.length() + " pemain berlatih · ketuk untuk pilih atribut", 11.5f, MUT, false), margins(0, 0, 0, 8));
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < repo.playerCount(); i++) order.add(i);
        final Map<Integer, Integer> ov = new HashMap<>();
        for (int i : order) ov.put(i, repo.playerView(i).optInt("_overall", 0));
        Collections.sort(order, (x, y) -> {
            try {
                boolean bx = ind.has(repo.cardAt(x)), by = ind.has(repo.cardAt(y));
                if (bx != by) return bx ? -1 : 1;
            } catch (JSONException ignored) { }
            return ov.get(y) - ov.get(x);
        });
        int[] kit = kit();
        for (int i : order) {
            final String card = repo.cardAt(i);
            JSONObject pl = repo.playerView(i);
            String name = repo.displayName(i), pos = GameData.positionName(NativeCareerRepository.param(pl, 0));
            int attr = ind.optInt(card, -1);
            LinearLayout r = new LinearLayout(a);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(ui.dp(8), ui.dp(6), ui.dp(10), ui.dp(6));
            r.setBackground(ui.ripple(rect(ui, panel2A(0.92f), 4, attr >= 0 ? KxUi.alpha(YEL, 0.6f) : LINE), 4));
            View c = playerCard(card, name, pos, ov.get(i), kit, false, 44);
            r.addView(c, new LinearLayout.LayoutParams(ui.dp(44), ui.dp(58)));
            LinearLayout mid = new LinearLayout(a);
            mid.setOrientation(LinearLayout.VERTICAL);
            mid.setPadding(ui.dp(10), 0, ui.dp(8), 0);
            mid.addView(label(a, name, 14, TXT, true));
            int age = NativeCareerRepository.age(pl);
            JSONObject cc = pl.optJSONObject("_iml_ca");
            int ca = cc == null ? 0 : cc.optInt("ca"), pa = cc == null ? 0 : cc.optInt("pa");
            if (attr >= 0) {
                int v = NativeCareerRepository.param(pl, attr);
                mid.addView(label(a, attrLabel(attr) + "  " + v, 12, YEL, true), margins(0, 3, 0, 3));
                android.widget.ProgressBar pb = new android.widget.ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
                pb.setMax(100);
                pb.setProgress((int) Math.min(100, pts.optDouble(card, 0)));
                pb.setProgressTintList(android.content.res.ColorStateList.valueOf(YEL));
                pb.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(LINE));
                mid.addView(pb, new LinearLayout.LayoutParams(-1, ui.dp(6)));
                double wk = KxTraining.weeklyPoints(load, age, ca, pa, KxTraining.inFocus(plan.optString("focus"), attr));
                int weeks = wk <= 0 ? -1 : (int) Math.ceil(Math.max(0, 100 - pts.optDouble(card, 0)) / wk);
                mid.addView(label(a, weeks < 0 ? "Muatan pekan 0 · tidak ada progres" : "+1 dalam ±" + weeks + " pekan", 10.5f, MUT, false), margins(0, 3, 0, 0));
            } else {
                mid.addView(label(a, pos + "  ·  " + age + " th  ·  Tidak berlatih", 11.5f, MUT, false), margins(0, 3, 0, 0));
            }
            r.addView(mid, new LinearLayout.LayoutParams(0, -2, 1f));
            r.setOnClickListener(v -> pickTraining(card, name, pl, ind));
            p.addView(r, margins(0, 0, 0, 6));
        }
    }

    private void pickTraining(String card, String name, JSONObject pl, JSONObject ind) {
        if (repo.readOnlyReason() != null) { act.toast(repo.readOnlyReason()); return; }
        boolean gk = "GK".equals(GameData.positionName(NativeCareerRepository.param(pl, 0)));
        List<Integer> opts = new ArrayList<>();
        for (int x : KxTraining.TRAINABLE) if (gk == GameData.isGoalkeeperAttribute(x) || (gk && (x == 34 || x == 39 || x == 40))) opts.add(x);
        String[] items = new String[opts.size() + 1];
        items[0] = Lang.t("Tidak berlatih");
        for (int k = 0; k < opts.size(); k++) items[k + 1] = attrLabel(opts.get(k)) + "  (" + NativeCareerRepository.param(pl, opts.get(k)) + ")";
        new KxDialog(a).setTitle(name).setItems(items, (d, w) -> {
            try {
                if (w == 0) ind.remove(card); else ind.put(card, opts.get(w - 1));
                KxTraining.commit(repo);
                act.refresh();
            } catch (JSONException e) { act.toast(GameLabels.msg(e)); }
        }).setNegativeButton(Lang.t("Batal"), null).show();
    }

    private void growthNotes(LinearLayout p) throws JSONException {
        JSONObject g = repo.metaObject("iml_growth_v1");
        JSONArray ev = g == null ? null : g.optJSONArray("events");
        if (ev == null || ev.length() == 0) { p.addView(emptyPanel("Belum ada catatan perkembangan")); return; }
        Map<String, Integer> idx = new HashMap<>();
        for (int i = 0; i < repo.playerCount(); i++) idx.put(repo.cardAt(i), i);
        java.util.LinkedHashMap<String, List<JSONObject>> groups = new java.util.LinkedHashMap<>();
        for (int i = ev.length() - 1; i >= 0 && groups.size() < 80; i--) {
            JSONObject e = ev.optJSONObject(i);
            if (e == null) continue;
            String key = e.optString("card") + "|" + e.optInt("season") + "|" + e.optInt("fixture");
            List<JSONObject> l = groups.get(key);
            if (l == null) groups.put(key, l = new ArrayList<>());
            l.add(e);
        }
        int[] kit = kit();
        for (List<JSONObject> l : groups.values()) {
            JSONObject e0 = l.get(0);
            String card = e0.optString("card");
            Integer i = idx.get(card);
            String name = i == null ? "#" + card : repo.displayName(i);
            String pos = i == null ? "?" : GameData.positionName(NativeCareerRepository.param(repo.playerView(i), 0));
            int o = i == null ? 0 : repo.playerView(i).optInt("_overall");
            LinearLayout r = new LinearLayout(a);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(ui.dp(8), ui.dp(6), ui.dp(10), ui.dp(6));
            r.setBackground(rect(ui, panel2A(0.92f), 4, LINE));
            r.addView(playerCard(card, name, pos, o, kit, false, 40), new LinearLayout.LayoutParams(ui.dp(40), ui.dp(52)));
            LinearLayout mid = new LinearLayout(a);
            mid.setOrientation(LinearLayout.VERTICAL);
            mid.setPadding(ui.dp(10), 0, 0, 0);
            mid.addView(label(a, name, 13.5f, TXT, true));
            mid.addView(label(a, "Musim " + e0.optInt("season") + " · Pekan " + e0.optInt("fixture"), 10.5f, MUT, false), margins(0, 2, 0, 4));
            StringBuilder sb = new StringBuilder();
            boolean up = true;
            for (JSONObject e : l) {
                double dlt = e.optDouble("delta");
                if (dlt < 0) up = false;
                if (sb.length() > 0) sb.append("   ");
                if ("potential".equals(e.optString("kind"))) sb.append("Potensi ").append(dlt >= 0 ? "+" : "").append(String.format(Locale.US, "%.1f", dlt));
                else sb.append(attrLabel(e.optInt("index"))).append(' ').append(KxUi.signed(e.optInt("delta")));
                if ("training".equals(e.optString("reason"))) sb.append(" (latihan)");
            }
            TextView ch = label(a, sb.toString(), 11.5f, up ? 0xFF46E37A : 0xFFFF5A5A, true);
            ch.setSingleLine(false);
            ch.setMaxLines(3);
            mid.addView(ch);
            r.addView(mid, new LinearLayout.LayoutParams(0, -2, 1f));
            if (i != null) { final int ii = i; r.setOnClickListener(v -> showDetail(ii)); }
            p.addView(r, margins(0, 0, 0, 6));
        }
    }

    private void academy(LinearLayout p) throws JSONException {
        JSONObject y = repo.metaObject("iml_youth_v1");
        JSONObject seasons = y == null ? null : y.optJSONObject("seasons");
        if (seasons == null) { p.addView(emptyPanel("Data akademi belum ada di save")); return; }
        String latest = null;
        int ls = -1, total = 0;
        java.util.Iterator<String> it = seasons.keys();
        while (it.hasNext()) {
            String k = it.next();
            JSONObject s = seasons.optJSONObject(k);
            JSONArray dr = s == null ? null : s.optJSONArray("drawn");
            if (dr != null) total += dr.length();
            try {
                int n = Integer.parseInt(k.replaceAll("[^0-9].*$", ""));
                if (n > ls || (n == ls && k.length() > (latest == null ? 0 : latest.length()))) { ls = n; latest = k; }
            } catch (NumberFormatException ignored) { }
        }
        JSONObject cur = latest == null ? null : seasons.optJSONObject(latest);
        JSONArray drawn = cur == null ? null : cur.optJSONArray("drawn");
        if (drawn == null) drawn = new JSONArray();
        LinearLayout stats = new LinearLayout(a);
        String[][] kv = {{"Angkatan terbaru", String.valueOf(drawn.length())}, {"Total lulusan", String.valueOf(total)},
                {"Tanggal", cur == null ? "-" : cur.optString("date", "-")}};
        for (String[] k : kv) {
            LinearLayout c = new LinearLayout(a);
            c.setOrientation(LinearLayout.VERTICAL);
            c.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8));
            c.setBackground(rect(ui, panel2A(0.9f), 4, LINE));
            c.addView(label(a, k[0], 10.5f, MUT, false));
            c.addView(label(a, k[1], 15, TXT, true), margins(0, 3, 0, 0));
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, -2, 1f);
            if (stats.getChildCount() > 0) l.leftMargin = ui.dp(6);
            stats.addView(c, l);
        }
        p.addView(stats, margins(0, 0, 0, 10));
        if (drawn.length() == 0) { p.addView(emptyPanel("Belum ada pemain akademi")); return; }
        int[] kit = kit();
        for (int i = 0; i < drawn.length(); i++) {
            JSONObject d = drawn.optJSONObject(i);
            if (d == null) continue;
            String pos = d.optString("position", "?"), name = d.optString("name");
            LinearLayout r = new LinearLayout(a);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(ui.dp(8), ui.dp(6), ui.dp(10), ui.dp(6));
            r.setBackground(rect(ui, panel2A(0.92f), 4, LINE));
            r.addView(playerCard(d.optString("card"), name, pos, d.optInt("ovr", d.optInt("overall", 0)), kit, false, 44), new LinearLayout.LayoutParams(ui.dp(44), ui.dp(58)));
            LinearLayout mid = new LinearLayout(a);
            mid.setOrientation(LinearLayout.VERTICAL);
            mid.setPadding(ui.dp(10), 0, 0, 0);
            mid.addView(label(a, name, 14, TXT, true));
            JSONObject club = d.optJSONObject("club");
            mid.addView(label(a, pos + (club == null ? "" : "  ·  dari " + club.optString("name")), 11.5f, MUT, false), margins(0, 3, 0, 3));
            mid.addView(label(a, "Potensi " + d.optInt("pa") + "  ·  " + d.optString("tier_key", "-"), 12, YEL, true));
            r.addView(mid, new LinearLayout.LayoutParams(0, -2, 1f));
            String state = d.optString("state");
            TextView st = label(a, "joined".equals(state) ? "Bergabung" : "released".equals(state) ? "Dilepas" : state, 11, TXT, true);
            st.setPadding(ui.dp(8), ui.dp(4), ui.dp(8), ui.dp(4));
            st.setBackground(rect(ui, "joined".equals(state) ? 0xFF13A35A : panelA(0.8f), 3, 0));
            r.addView(st);
            p.addView(r, margins(0, 0, 0, 6));
        }
    }

    // ------------------------------------------------------------------ Jadwal

    private View schedule() throws JSONException {
        LinearLayout p = pageBox();
        p.addView(title("Jadwal"));
        JSONObject st = sd.myState();
        long me = sd.myTeam();
        if (st == null) { p.addView(emptyPanel("Jadwal liga belum ada di save")); return scroll(p); }
        List<SeasonData.Match> all = sd.teamMatches(st, me);
        int n = Math.max(1, sd.totalRounds(st));
        int cur = sd.currentRound(st);
        p.addView(agendaSummary(all, cur, n), margins(0, 0, 0, 10));
        SeasonData.Match sel = null;
        for (SeasonData.Match m : all) if (m.round == selRound) sel = m;
        if (sel == null) for (SeasonData.Match m : all) if (m.round >= cur) { sel = m; break; }
        if (sel == null && !all.isEmpty()) sel = all.get(all.size() - 1);

        LinearLayout months = new LinearLayout(a);
        months.setOrientation(LinearLayout.VERTICAL);
        // Empat kolom di landscape; tiga di portrait agar crest dan skor tidak terlalu sempit.
        int cols = land ? 4 : 3;
        int lastMonth = -1;
        LinearLayout row = null;
        int inRow = 0;
        for (SeasonData.Match m : all) {
            int mo = monthOfRound(m.round, n);
            if (mo != lastMonth) {
                if (row != null) padRow(row, inRow, cols);
                TextView h = label(a, MONTHS[mo], 13, TXT, true);
                h.setPadding(ui.dp(2), ui.dp(lastMonth < 0 ? 0 : 10), 0, ui.dp(5));
                months.addView(h);
                View line = new View(a);
                line.setBackgroundColor(mo == monthOfRound(cur, n) ? YEL : LINE);
                months.addView(line, new LinearLayout.LayoutParams(-1, ui.dp(2)));
                lastMonth = mo;
                row = null;
            }
            if (row == null || inRow == cols) {
                if (row != null) padRow(row, inRow, cols);
                row = new LinearLayout(a);
                months.addView(row, margins(0, 6, 0, 0));
                inRow = 0;
            }
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, ui.dp(land ? 70 : 66), 1f);
            if (inRow > 0) tl.leftMargin = ui.dp(6);
            row.addView(fixtureTile(m, me, sel != null && m.round == sel.round, m.round == cur), tl);
            inRow++;
        }
        if (row != null) padRow(row, inRow, cols);

        View panel = sel == null ? emptyPanel("Tidak ada laga") : matchPanel(sel, me);
        if (land) {
            LinearLayout r = new LinearLayout(a);
            ScrollView ms = new ScrollView(a);
            ms.addView(months);
            r.addView(ms, new LinearLayout.LayoutParams(0, -1, 1.25f));
            LinearLayout right = new LinearLayout(a);
            right.setOrientation(LinearLayout.VERTICAL);
            right.addView(panel);
            LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(0, -2, 1f);
            pl.leftMargin = ui.dp(12);
            r.addView(right, pl);
            p.addView(r, new LinearLayout.LayoutParams(-1, 0, 1f));
            return p;
        }
        p.addView(panel);
        p.addView(months, margins(0, 12, 0, 0));
        return scroll(p);
    }


    /** Ringkasan agenda musim dari fixture tim yang sudah ada di save. */
    private View agendaSummary(List<SeasonData.Match> matches, int currentRound, int totalRounds) {
        int played = 0;
        int remaining = 0;
        for (SeasonData.Match match : matches) {
            if (match.played()) played++;
            else remaining++;
        }
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        box.setBackground(rect(ui, panelA(0.96f), 12, LINE));
        TextView heading = label(a, "Agenda Musim", 13, TXT, true);
        box.addView(heading);
        LinearLayout stats = new LinearLayout(a);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        addAgendaStat(stats, "Pekan", Math.min(currentRound, Math.max(1, totalRounds)) + "/" + totalRounds);
        addAgendaStat(stats, "Dimainkan", String.valueOf(played));
        addAgendaStat(stats, "Tersisa", String.valueOf(remaining));
        box.addView(stats, margins(0, 8, 0, 0));
        return box;
    }

    private void addAgendaStat(LinearLayout row, String caption, String value) {
        LinearLayout cell = new LinearLayout(a);
        cell.setOrientation(LinearLayout.VERTICAL);
        TextView v = label(a, value, 18, BLUE_HI, true);
        TextView c = label(a, caption, 10, MUT, false);
        cell.addView(v);
        cell.addView(c, margins(0, 3, 0, 0));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        row.addView(cell, lp);
    }

    private void padRow(LinearLayout row, int inRow, int cols) {
        for (int k = inRow; k < cols; k++) {
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, 1, 1f);
            tl.leftMargin = ui.dp(6);
            row.addView(new View(a), tl);
        }
    }

    private View fixtureTile(SeasonData.Match m, long me, boolean selected, boolean current) {
        FrameLayout f = new FrameLayout(a);
        long opp = m.home == me ? m.away : m.home;
        f.setBackground(ui.ripple(rect(ui, selected ? CARD_HI : panel2A(0.9f), 4, current ? YEL : LINE), 4));
        CrestView c = new CrestView(a);
        ClubCrests.get(a).bind(c, opp, sd.clubName(opp));
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(ui.dp(40), ui.dp(40));
        cl.gravity = Gravity.CENTER;
        cl.bottomMargin = m.played() ? ui.dp(10) : 0;
        f.addView(c, cl);
        TextView ha = label(a, m.home == me ? "K" : "T", 9.5f, TXT, true);
        ha.setGravity(Gravity.CENTER);
        ha.setBackground(rect(ui, m.home == me ? BLUE : KxUi.mix(INK, 0xFFFFFFFF, 0.4f), 8, 0));
        FrameLayout.LayoutParams hl = new FrameLayout.LayoutParams(ui.dp(16), ui.dp(16));
        hl.gravity = Gravity.TOP | Gravity.END;
        hl.setMargins(0, ui.dp(4), ui.dp(4), 0);
        f.addView(ha, hl);
        if (m.played()) {
            char r = m.resultFor(me);
            int my = m.home == me ? m.hg : m.ag, ot = m.home == me ? m.ag : m.hg;
            TextView s = label(a, my + "-" + ot, 11, selected ? INK : TXT, true);
            s.setGravity(Gravity.CENTER);
            FrameLayout.LayoutParams sl = new FrameLayout.LayoutParams(-1, -2);
            sl.gravity = Gravity.BOTTOM;
            sl.bottomMargin = ui.dp(3);
            f.addView(s, sl);
            View bar = new View(a);
            bar.setBackgroundColor(r == 'M' ? 0xFF13A35A : r == 'K' ? RED : 0xFF7A8099);
            FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(ui.dp(4), -1);
            f.addView(bar, bl);
        }
        f.setContentDescription("Pekan " + m.round + " " + sd.clubName(opp));
        f.setOnClickListener(v -> { selRound = m.round; act.refresh(); });
        return f;
    }

    // ------------------------------------------------------------------ Klasemen

    private View table() throws JSONException {
        LinearLayout p = pageBox();
        p.addView(title("Klasemen"));
        JSONObject st = sd.myState();
        if (st == null) { p.addView(emptyPanel("Data liga belum ada di save")); return scroll(p); }
        long me = sd.myTeam();
        List<SeasonData.Row> rows = sd.standings(st, sd.competition());
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(rect(ui, CARD_HI, 4, 0));
        box.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8));
        TextView lg = label(a, sd.myLeagueName() + "  ·  Musim " + sd.season(), 13, BLUE, true);
        lg.setPadding(ui.dp(4), 0, 0, ui.dp(6));
        box.addView(lg);
        String[] hd = land ? new String[]{"Poin", "M", "S", "K", "GM", "GK", "SG"} : new String[]{"Poin", "M", "S", "K", "SG"};
        box.addView(tableRow(null, "#", "Tim", hd, false, true, -1));
        int i = 0;
        for (SeasonData.Row r : rows) {
            i++;
            String[] v = land
                    ? new String[]{String.valueOf(r.pts), String.valueOf(r.w), String.valueOf(r.d), String.valueOf(r.l), String.valueOf(r.gf), String.valueOf(r.ga), KxUi.signed(r.gd())}
                    : new String[]{String.valueOf(r.pts), String.valueOf(r.w), String.valueOf(r.d), String.valueOf(r.l), KxUi.signed(r.gd())};
            box.addView(tableRow(r, String.valueOf(i), sd.clubName(r.id), v, r.id == me, false, i % 2));
        }
        p.addView(box);
        return scroll(p);
    }

    private View tableRow(SeasonData.Row r, String rank, String team, String[] vals, boolean mine, boolean head, int zebra) {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(ui.dp(6), ui.dp(head ? 4 : 6), ui.dp(6), ui.dp(head ? 4 : 6));
        int bg = head ? BLUE : mine ? KxUi.mix(PANEL, BLUE_HI, 0.20f) : (zebra == 1 ? PANEL : BG_TOP);
        row.setBackgroundColor(bg);
        int fg = head ? ThemeManager.onColor(BLUE) : TXT;
        TextView rk = label(a, rank, 12.5f, mine ? BLUE : fg, true);
        rk.setGravity(Gravity.CENTER);
        row.addView(rk, new LinearLayout.LayoutParams(ui.dp(26), -2));
        if (r != null) {
            CrestView c = crest(r.id, 20);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ui.dp(20), ui.dp(20));
            cl.rightMargin = ui.dp(6);
            row.addView(c, cl);
        }
        TextView tn = label(a, head ? team : team.toUpperCase(Locale.ROOT), 12.5f, mine ? BLUE : fg, true);
        row.addView(tn, new LinearLayout.LayoutParams(0, -2, 1f));
        for (String v : vals) {
            TextView t = label(a, v, 12.5f, fg, head || mine);
            t.setGravity(Gravity.CENTER);
            row.addView(t, new LinearLayout.LayoutParams(ui.dp(land ? 44 : 34), -2));
        }
        return row;
    }

    // ------------------------------------------------------------------ Skuad

    private View squad() throws JSONException {
        LinearLayout p = pageBox();
        NativeCareerRepository.SquadView sv = repo.squad();
        Map<String, Integer> idxOf = new HashMap<>();
        for (int i = 0; i < repo.playerCount(); i++) idxOf.put(repo.cardAt(i), i);
        int[] kit = kit();
        Pct pitch = new Pct(a, land ? 1.0f : 1.18f);
        pitch.setBackground(new Pitch(ui.dp(1)));
        Set<String> starters = new HashSet<>();
        int sum = 0, cnt = 0;
        for (int s = 0; s < 11; s++) {
            JSONObject f = sv.formation.optJSONObject(s);
            double py = f == null ? 52 : f.optDouble("position_y", 52);
            double px = f == null ? 3 : f.optDouble("position_x", 3);
            float left = (float) (0.93 * py + 1.1), bottom = (float) (6.5 + 1.85 * px);
            int k = sv.listIndexOfSlot(s);
            String c = k < 0 ? null : sv.cardOf(k);
            Integer i = c == null ? null : idxOf.get(c);
            String role = f == null ? "?" : GameData.positionName(f.optInt("role", -1));
            View card;
            final int slot = s;
            if (i == null) {
                card = emptyCard(role);
                card.setContentDescription("kx-empty:" + slot);
                card.setOnClickListener(v -> tapSlot(slot, null));
                enableSquadDrag(card, null, pitch);
            } else {
                starters.add(c);
                JSONObject pl = repo.playerView(i);
                int o = pl.optInt("_overall", 0);
                sum += o; cnt++;
                card = playerCard(c, repo.displayName(i), role, o, kit, c.equals(selCard), land ? 54 : 50);
                final String cc = c;
                card.setContentDescription("kx-player:" + cc);
                card.setOnClickListener(v -> tapSlot(slot, cc));
                enableSquadDrag(card, cc, pitch);
                final int ii = i;
                card.setOnLongClickListener(v -> { showDetail(ii); return true; });
            }
            pitch.add(card, left, bottom, ui.dp(land ? 54 : 50), ui.dp(land ? 72 : 66));
        }
        // cadangan
        List<Integer> bench = new ArrayList<>();
        for (int i = 0; i < repo.playerCount(); i++) if (!starters.contains(repo.cardAt(i))) bench.add(i);
        final Map<Integer, Integer> ovr = new HashMap<>();
        for (int i : bench) ovr.put(i, repo.playerView(i).optInt("_overall", 0));
        Collections.sort(bench, (x, y) -> ovr.get(y) - ovr.get(x));
        LinearLayout subs = new LinearLayout(a);
        subs.setOrientation(LinearLayout.VERTICAL);
        subs.addView(label(a, "Cadangan", 17, YEL, true), margins(0, 0, 0, 8));
        int cols = land ? 2 : 5;
        LinearLayout row = null;
        int n = 0;
        for (int i : bench) {
            if (n % cols == 0) { row = new LinearLayout(a); subs.addView(row, margins(0, 0, 0, 6)); }
            String c = repo.cardAt(i);
            JSONObject pl = repo.playerView(i);
            String pos = GameData.positionName(NativeCareerRepository.param(pl, 0));
            View card = playerCard(c, repo.displayName(i), pos, ovr.get(i), kit, c.equals(selCard), 50);
            card.setContentDescription("kx-player:" + c);
            card.setOnClickListener(v -> tapBench(c));
            enableSquadDrag(card, c, pitch);
            final int ii = i;
            card.setOnLongClickListener(v -> { showDetail(ii); return true; });
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, ui.dp(66), 1f);
            if (n % cols > 0) cl.leftMargin = ui.dp(6);
            row.addView(card, cl);
            n++;
        }
        if (row != null && n % cols != 0) for (int k = n % cols; k < cols; k++) {
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, 1, 1f);
            cl.leftMargin = ui.dp(6);
            row.addView(new View(a), cl);
        }

        // kekuatan + pemain terpilih
        LinearLayout side = new LinearLayout(a);
        side.setOrientation(LinearLayout.VERTICAL);
        LinearLayout sb = new LinearLayout(a);
        sb.setOrientation(LinearLayout.VERTICAL);
        sb.setGravity(Gravity.CENTER);
        sb.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8));
        sb.setBackground(rect(ui, CARD_HI, 4, 0));
        sb.addView(label(a, "Kekuatan", 12, INK, true));
        TextView sn = label(a, cnt == 0 ? "-" : String.valueOf(Math.round(sum / (float) cnt)), 30, INK, true);
        sb.addView(sn);
        side.addView(sb);
        TextView hint = new TextView(a);
        hint.setText(Lang.t("Ketuk 2 pemain untuk tukar.\nTahan kartu = detail pemain."));
        hint.setTextColor(MUT);
        hint.setTextSize(11.5f);
        side.addView(hint, margins(0, 10, 0, 0));
        if (selCard != null && idxOf.containsKey(selCard)) {
            final int si = idxOf.get(selCard);
            TextView d = blueButton(a, ui, "Detail pemain", true);
            d.setOnClickListener(v -> showDetail(si));
            side.addView(d, new LinearLayout.LayoutParams(-1, ui.dp(40)));
            ((LinearLayout.LayoutParams) d.getLayoutParams()).topMargin = ui.dp(10);
        }

        if (land) {
            LinearLayout heading = new LinearLayout(a);
            heading.setGravity(Gravity.CENTER_VERTICAL);
            heading.addView(title("Susunan Pemain"), new LinearLayout.LayoutParams(0, -2, 1f));
            heading.addView(label(a, "FORMASI AKTIF", 10.5f, MUT, true));
            p.addView(heading);
            LinearLayout r = new LinearLayout(a);
            ScrollView ss = new ScrollView(a);
            ss.addView(subs);
            r.addView(ss, new LinearLayout.LayoutParams(ui.dp(160), -1));
            LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(0, -1, 1f);
            pl.leftMargin = ui.dp(10);
            pl.rightMargin = ui.dp(10);
            FrameLayout pf = new FrameLayout(a);
            FrameLayout.LayoutParams pfl = new FrameLayout.LayoutParams(-2, -1);
            pfl.gravity = Gravity.CENTER_HORIZONTAL;
            pf.addView(pitch, pfl);
            pitch.fitHeight = true;
            r.addView(pf, pl);
            r.addView(side, new LinearLayout.LayoutParams(ui.dp(130), -2));
            p.addView(r, new LinearLayout.LayoutParams(-1, 0, 1f));
            return p;
        }
        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(title("Susunan Pemain"), new LinearLayout.LayoutParams(0, -2, 1f));
        top.addView(sb, new LinearLayout.LayoutParams(ui.dp(96), -2));
        side.removeView(sb);
        p.addView(top);
        p.addView(pitch, new LinearLayout.LayoutParams(-1, -2));
        p.addView(side, margins(0, 10, 0, 12));
        p.addView(subs);
        return scroll(p);
    }

    private int[] kit() {
        List<String> sw = ThemeManager.clubSwatches(sd.myTeam());
        int k1 = sw.isEmpty() ? 0xFF8A1A2E : ThemeManager.hex(sw.get(0));
        int k2 = sw.size() > 1 ? ThemeManager.hex(sw.get(1)) : KxUi.mix(k1, 0xFFFFFFFF, 0.5f);
        return new int[]{k1, k2};
    }

    /** Drag halus pemain dari cadangan/lapangan ke slot; tap dan long-press tetap tersedia. */
    private void enableSquadDrag(View source, String sourceCard, Pct pitch) {
        final float[] down = new float[2];
        final float[] origin = new float[2];
        final long[] downAt = new long[1];
        final boolean[] dragging = new boolean[1];
        final int slop = ViewConfiguration.get(a).getScaledTouchSlop();
        final float baseElevation = source.getElevation();
        source.setOnTouchListener((v, ev) -> {
            final int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                down[0] = ev.getRawX(); down[1] = ev.getRawY();
                origin[0] = v.getTranslationX(); origin[1] = v.getTranslationY();
                downAt[0] = ev.getEventTime(); dragging[0] = false;
                return true;
            }
            if (action == MotionEvent.ACTION_MOVE) {
                float dx = ev.getRawX() - down[0], dy = ev.getRawY() - down[1];
                if (!dragging[0] && Math.hypot(dx, dy) > slop * 1.25f) {
                    dragging[0] = true;
                    KxHaptics.tick(v);
                    v.animate().cancel();
                    v.setScaleX(1.06f); v.setScaleY(1.06f);
                    v.setAlpha(0.88f); v.setElevation(ui.dp(14));
                }
                if (dragging[0]) {
                    v.setTranslationX(origin[0] + dx);
                    v.setTranslationY(origin[1] + dy);
                }
                return true;
            }
            if (action == MotionEvent.ACTION_UP && dragging[0]) {
                float x = ev.getRawX(), y = ev.getRawY();
                View target = null;
                for (int i = 0; i < pitch.getChildCount(); i++) {
                    View child = pitch.getChildAt(i);
                    int[] loc = new int[2]; child.getLocationOnScreen(loc);
                    if (x >= loc[0] && x <= loc[0] + child.getWidth()
                            && y >= loc[1] && y <= loc[1] + child.getHeight()) { target = child; break; }
                }
                v.animate().translationX(origin[0]).translationY(origin[1])
                        .scaleX(1f).scaleY(1f).alpha(1f).setDuration(110).start();
                v.setElevation(baseElevation);
                if (sourceCard != null && target != null && target != source) {
                    Object desc = target.getContentDescription();
                    String d = desc == null ? "" : desc.toString();
                    try {
                        String err = null;
                        if (d.startsWith("kx-player:")) {
                            String targetCard = d.substring("kx-player:".length());
                            if (!sourceCard.equals(targetCard)) err = repo.swapPlayers(sourceCard, targetCard);
                        } else if (d.startsWith("kx-empty:")) {
                            int slot = Integer.parseInt(d.substring("kx-empty:".length()));
                            err = repo.placePlayer(sourceCard, slot);
                        }
                        if (err != null) act.toast(err);
                        else if (d.startsWith("kx-player:") || d.startsWith("kx-empty:")) act.toast("Posisi pemain diperbarui");
                        act.refresh();
                    } catch (Exception ex) { act.toast(GameLabels.msg(ex)); }
                }
                dragging[0] = false;
                return true;
            }
            if (action == MotionEvent.ACTION_UP) {
                if (!dragging[0]) {
                    if (ev.getEventTime() - downAt[0] >= 500) v.performLongClick();
                    else v.performClick();
                }
                dragging[0] = false;
                return true;
            }
            if (action == MotionEvent.ACTION_CANCEL) {
                v.animate().translationX(origin[0]).translationY(origin[1])
                        .scaleX(1f).scaleY(1f).alpha(1f).setDuration(90).start();
                v.setElevation(baseElevation); dragging[0] = false;
            }
            return true;
        });
    }

    private void tapSlot(int slot, String card) {
        try {
            if (selCard == null) {
                if (card == null) { act.toast("Pilih pemain dulu, lalu ketuk slot kosong"); return; }
                selCard = card;
            } else if (card != null && card.equals(selCard)) {
                selCard = null;
            } else {
                String err = card == null ? repo.placePlayer(selCard, slot) : repo.swapPlayers(selCard, card);
                selCard = null;
                act.toast(err != null ? err : "Susunan diperbarui");
            }
            act.refresh();
        } catch (Exception e) { act.toast(GameLabels.msg(e)); }
    }

    private void tapBench(String card) {
        try {
            if (selCard == null || selCard.equals(card)) { selCard = card.equals(selCard) ? null : card; act.refresh(); return; }
            String err = repo.swapPlayers(selCard, card);
            selCard = null;
            act.toast(err != null ? err : "Susunan diperbarui");
            act.refresh();
        } catch (Exception e) { act.toast(GameLabels.msg(e)); }
    }

    /** Kartu pemain: wajah (otomatis dari pesdb), OVR, posisi, nama. */
    private View playerCard(String card, String name, String pos, int ovr, int[] kit, boolean sel, int wDp) {
        FrameLayout f = new FrameLayout(a);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{KxUi.mix(kit[0], 0xFFFFFFFF, 0.12f), KxUi.mix(kit[0], 0xFF000000, 0.55f)});
        g.setCornerRadius(ui.dp(4));
        if (sel) g.setStroke(ui.dp(2), YEL);
        else g.setStroke(Math.max(1, ui.dp(1)), 0x55FFFFFF);
        f.setBackground(g);
        PlayerPhotoView ph = new PlayerPhotoView(a);
        ph.setPlayer(name, pos);
        ph.setKit(kit[0], kit[1]);
        ph.setCard(card);
        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(ui.dp(wDp * 0.72f), ui.dp(wDp * 0.72f));
        pl.gravity = Gravity.CENTER_HORIZONTAL;
        pl.topMargin = ui.dp(10);
        f.addView(ph, pl);
        TextView o = label(a, String.valueOf(ovr), 13, TXT, true);
        o.setShadowLayer(ui.dp(2), 0, 0, 0xCC000000);
        FrameLayout.LayoutParams ol = new FrameLayout.LayoutParams(-2, -2);
        ol.setMargins(ui.dp(3), ui.dp(1), 0, 0);
        f.addView(o, ol);
        TextView ps = label(a, pos, 8.5f, YEL, true);
        FrameLayout.LayoutParams psl = new FrameLayout.LayoutParams(-2, -2);
        psl.setMargins(ui.dp(3), ui.dp(15), 0, 0);
        f.addView(ps, psl);
        TextView nm = label(a, KxUi.shortName(name), 9, TXT, true);
        nm.setGravity(Gravity.CENTER);
        nm.setBackgroundColor(KxUi.alpha(BG_BOT, 0.8f));
        nm.setPadding(ui.dp(2), ui.dp(2), ui.dp(2), ui.dp(2));
        FrameLayout.LayoutParams nl = new FrameLayout.LayoutParams(-1, -2);
        nl.gravity = Gravity.BOTTOM;
        f.addView(nm, nl);
        f.setContentDescription(name + " " + pos + " " + ovr);
        return f;
    }

    private View emptyCard(String role) {
        TextView t = label(a, role + "\n+", 12, MUT, true);
        t.setSingleLine(false);
        t.setMaxLines(2);
        t.setGravity(Gravity.CENTER);
        t.setBackground(rect(ui, 0x55000000, 4, 0x55FFFFFF));
        return t;
    }

    /** Menempatkan anak berdasarkan persen (kiri, bawah) dari ukuran; tinggi = lebar × aspek. */
    static final class Pct extends ViewGroup {
        private final float aspect;
        boolean fitHeight;
        Pct(android.content.Context c, float aspect) { super(c); this.aspect = aspect; setClipChildren(false); }
        void add(View v, float leftPct, float bottomPct, int w, int h) {
            v.setTag(R_TAG, new float[]{leftPct, bottomPct});
            addView(v, new LayoutParams(w, h));
        }
        @Override protected void onMeasure(int ws, int hs) {
            int w, h;
            if (fitHeight && MeasureSpec.getMode(hs) != MeasureSpec.UNSPECIFIED) {
                h = MeasureSpec.getSize(hs);
                w = Math.round(h / aspect);
                int maxW = MeasureSpec.getSize(ws);
                if (maxW > 0 && w > maxW) { w = maxW; h = Math.round(w * aspect); }
            } else {
                w = MeasureSpec.getSize(ws);
                h = Math.round(w * aspect);
            }
            for (int i = 0; i < getChildCount(); i++) {
                View c = getChildAt(i);
                LayoutParams lp = c.getLayoutParams();
                c.measure(MeasureSpec.makeMeasureSpec(lp.width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(lp.height, MeasureSpec.EXACTLY));
            }
            setMeasuredDimension(w, h);
        }
        @Override protected void onLayout(boolean ch, int l, int t, int r, int b) {
            int w = r - l, h = b - t;
            for (int i = 0; i < getChildCount(); i++) {
                View c = getChildAt(i);
                Object tag = c.getTag(R_TAG);
                float[] pc = tag instanceof float[] ? (float[]) tag : new float[]{50, 50};
                int cw = c.getMeasuredWidth(), chh = c.getMeasuredHeight();
                int cx = Math.round(w * pc[0] / 100f), cy = Math.round(h * (1f - pc[1] / 100f));
                int x = Math.max(0, Math.min(w - cw, cx - cw / 2)), y = Math.max(0, Math.min(h - chh, cy - chh / 2));
                c.layout(x, y, x + cw, y + chh);
            }
        }
    }

    private static final int R_TAG = 0x7f0b7001;

    /** Lapangan tegak: garis rumput, garis putih, kotak penalti atas & bawah. */
    static final class Pitch extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float u;
        Pitch(float px) { u = px; }
        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            float w = b.width(), h = b.height();
            int stripes = 10;
            for (int i = 0; i < stripes; i++) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(i % 2 == 0 ? 0xFF1F7A36 : 0xFF236F35);
                c.drawRect(b.left, b.top + h * i / stripes, b.right, b.top + h * (i + 1) / stripes, p);
            }
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1.5f, 1.5f * u));
            p.setColor(0xB3FFFFFF);
            float m = 6 * u;
            RectF f = new RectF(b.left + m, b.top + m, b.right - m, b.bottom - m);
            c.drawRect(f, p);
            c.drawLine(f.left, f.centerY(), f.right, f.centerY(), p);
            c.drawCircle(f.centerX(), f.centerY(), w * 0.14f, p);
            float bw = f.width() * 0.56f, bh = f.height() * 0.15f;
            c.drawRect(f.centerX() - bw / 2, f.top, f.centerX() + bw / 2, f.top + bh, p);
            c.drawRect(f.centerX() - bw / 2, f.bottom - bh, f.centerX() + bw / 2, f.bottom, p);
            float gw = f.width() * 0.26f, gh = f.height() * 0.055f;
            c.drawRect(f.centerX() - gw / 2, f.top, f.centerX() + gw / 2, f.top + gh, p);
            c.drawRect(f.centerX() - gw / 2, f.bottom - gh, f.centerX() + gw / 2, f.bottom, p);
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(0, b.top, 0, b.bottom, 0x33000000, 0x00000000, Shader.TileMode.CLAMP));
            c.drawRect(b, p);
            p.setShader(null);
        }
        @Override public void setAlpha(int alpha) { }
        @Override public void setColorFilter(ColorFilter cf) { }
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }

    // ------------------------------------------------------------------ Detail pemain

    public void showDetail(int index) {
        try { act.showSub(detail(index)); } catch (Exception e) { act.toast(GameLabels.msg(e)); }
    }

    private static final int[][] GROUPS = {
            {14, 18, 17, 19, 21, 22, 20, 23, 27, 28, 37},
            {15, 24, 25, 26},
            {34, 38, 36, 35, 39, 40},
            {16, 29, 30, 31, 32}};
    private static final String[] GROUP_NAMES = {"Menyerang", "Bertahan", "Fisik", "Kiper"};

    static String attrLabel(int idx) {
        switch (idx) {
            case 14: return "Naluri menyerang";
            case 15: return "Naluri bertahan";
            case 16: return "Naluri kiper";
            case 17: return "Dribel";
            case 18: return "Kontrol bola";
            case 19: return "Penguasaan rapat";
            case 20: return "Penyelesaian";
            case 21: return "Umpan bawah";
            case 22: return "Umpan lambung";
            case 23: return "Sundulan";
            case 24: return "Tekel";
            case 25: return "Agresi";
            case 26: return "Keterlibatan bertahan";
            case 27: return "Bola mati";
            case 28: return "Lengkungan";
            case 29: return "Menangkap";
            case 30: return "Menepis";
            case 31: return "Refleks";
            case 32: return "Jangkauan";
            case 34: return "Kecepatan";
            case 35: return "Kontak fisik";
            case 36: return "Keseimbangan";
            case 37: return "Kekuatan tendangan";
            case 38: return "Akselerasi";
            case 39: return "Lompatan";
            case 40: return "Stamina";
            default: return GameData.abilityName(idx);
        }
    }

    private static int avg(JSONObject p, int[] indexes) {
        if (indexes == null || indexes.length == 0) return 0;
        int sum=0; for (int i : indexes) sum += NativeCareerRepository.param(p, i);
        return Math.max(0, Math.min(100, Math.round(sum/(float)indexes.length)));
    }

    static int valueColor(int v) {
        if (v >= 90) return 0xFF3FE0FF;
        if (v >= 80) return 0xFF46E37A;
        if (v >= 70) return 0xFFE4F20F;
        if (v >= 60) return 0xFFFFA43A;
        return 0xFFFF5A5A;
    }

    private View detail(final int index) throws JSONException {
        JSONObject p = repo.playerView(index);
        final String card = repo.cardAt(index);
        String name = repo.displayName(index);
        String pos = GameData.positionName(NativeCareerRepository.param(p, 0));
        int ovr = p.optInt("_overall", 0);
        int[] kit = kit();
        int number = p.optInt("uniform_number", 0);
        try {
            NativeCareerRepository.SquadView sv = repo.squad();
            for (int k = 0; k < sv.list.length(); k++)
                if (card.equals(sv.cardOf(k))) { number = sv.list.getJSONObject(k).optInt("uniform_number", number); break; }
        } catch (Exception ignored) { }

        LinearLayout root = new LinearLayout(a);
        root.setOrientation(land ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        root.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(12));

        // figur pemain (wajah asli)
        FrameLayout figBox = new FrameLayout(a);
        figBox.setBackground(rect(ui, panelA(0.25f), 6, LINE));
        final KxPlayerFigure fig = new KxPlayerFigure(a);
        fig.setPlayer(name, number, "GK".equals(pos));
        fig.setTattoos(p.optBoolean("tattoos", p.optBoolean("has_tattoos", false)));
        fig.setKit(kit[0], kit[1]);
        fig.setCard(card);
        figBox.addView(fig, new FrameLayout.LayoutParams(-1, -1));
        // kartu kecil kiri atas
        View mini = playerCard(card, name, pos, ovr, kit, false, 64);
        FrameLayout.LayoutParams ml = new FrameLayout.LayoutParams(ui.dp(64), ui.dp(84));
        ml.setMargins(ui.dp(8), ui.dp(8), 0, 0);
        figBox.addView(mini, ml);
        TextView rot = blueButton(a, ui, "⟲  Putar", false);
        rot.setOnClickListener(v -> fig.flip());
        FrameLayout.LayoutParams rl = new FrameLayout.LayoutParams(ui.dp(96), ui.dp(34));
        rl.gravity = Gravity.BOTTOM | Gravity.START;
        rl.setMargins(ui.dp(8), 0, 0, ui.dp(8));
        figBox.addView(rot, rl);
        TextView drag = label(a, "Geser untuk memutar", 10.5f, MUT, false);
        FrameLayout.LayoutParams dl = new FrameLayout.LayoutParams(-2, -2);
        dl.gravity = Gravity.BOTTOM | Gravity.END;
        dl.setMargins(0, 0, ui.dp(10), ui.dp(16));
        figBox.addView(drag, dl);
        if (land) root.addView(figBox, new LinearLayout.LayoutParams(0, -1, 0.85f));
        else root.addView(figBox, new LinearLayout.LayoutParams(-1, ui.dp(330)));

        // info
        LinearLayout info = new LinearLayout(a);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(land ? ui.dp(14) : 0, land ? 0 : ui.dp(12), 0, 0);
        TextView nm = label(a, name, land ? 28 : 26, YEL, true);
        nm.setShadowLayer(ui.dp(6), 0, ui.dp(2), 0x99000000);
        info.addView(nm);
        JSONArray ps = p.optJSONArray("play_style");
        String style = ps == null ? null : GameData.PLAY_STYLE_ATTACK.get(ps.optInt(0, -1));
        if (style == null && ps != null) style = GameData.PLAY_STYLE_DEFENCE.get(ps.optInt(1, -1));
        info.addView(label(a, style == null ? "Gaya bermain: -" : style, 13, GRN, true), margins(0, 4, 0, 8));

        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView o = label(a, String.valueOf(ovr), 40, TXT, true);
        top.addView(o);
        TextView pp = label(a, pos, 18, TXT, true);
        pp.setPadding(ui.dp(10), 0, ui.dp(16), 0);
        top.addView(pp);
        String[][] bio = {
                {"Tinggi", NativeCareerRepository.param(p, 47) + " cm"},
                {"Berat", NativeCareerRepository.param(p, 48) + " kg"},
                {"Umur", String.valueOf(NativeCareerRepository.age(p))},
                {"Kaki", NativeCareerRepository.param(p, 43) == 1 ? "Kiri" : "Kanan"},
                {"Nomor", number > 0 ? String.valueOf(number) : "-"}};
        LinearLayout bioRow = new LinearLayout(a);
        for (String[] b : bio) {
            LinearLayout c = new LinearLayout(a);
            c.setOrientation(LinearLayout.VERTICAL);
            c.addView(label(a, b[0], 10.5f, MUT, false));
            c.addView(label(a, b[1], 15, TXT, true));
            bioRow.addView(c, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        top.addView(bioRow, new LinearLayout.LayoutParams(0, -2, 1f));
        info.addView(top);
        String nat = GameData.nationName(p.optInt("_nation_id", 0));
        boolean inj = repo.isInjured(card);
        info.addView(label(a, (nat == null || nat.isEmpty() ? "" : nat + "  ·  ") + (inj ? "Cedera" : "Fit")
                + "  ·  Lelah " + repo.fatigue(card), 12, inj ? RED : MUT, false), margins(0, 6, 0, 10));

        // Ringkasan kontribusi musim ini diambil dari ledger SeasonData yang sama dengan tabel liga.
        int seasonGoals = 0, seasonAssists = 0;
        try {
            for (SeasonData.Scorer sc : sd.scorers(false, 1000)) if (sc.mine && ("c" + card).equals(sc.key)) seasonGoals = sc.goals;
            for (SeasonData.Scorer sc : sd.scorers(true, 1000)) if (sc.mine && ("c" + card).equals(sc.key)) seasonAssists = sc.assists;
        } catch (Exception ignored) { }
        info.addView(label(a, "Kontribusi musim ini", 14, TXT, true), margins(0, 8, 0, 6));
        LinearLayout contribution = new LinearLayout(a);
        contribution.setOrientation(LinearLayout.HORIZONTAL);
        String[][] contributionItems = {{"Gol", String.valueOf(seasonGoals)}, {"Assist", String.valueOf(seasonAssists)},
                {"Kondisi", inj ? "Cedera" : "Fit"}, {"Kelelahan", String.valueOf(repo.fatigue(card))}};
        for (String[] item : contributionItems) {
            LinearLayout tile = new LinearLayout(a); tile.setOrientation(LinearLayout.VERTICAL);
            tile.setPadding(ui.dp(9), ui.dp(7), ui.dp(9), ui.dp(7)); tile.setBackground(cardSurface(ui));
            tile.addView(label(a, item[0], 10.5f, MUT, false));
            tile.addView(label(a, item[1], 15, TXT, true));
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (contribution.getChildCount() > 0) tp.leftMargin = ui.dp(5);
            contribution.addView(tile, tp);
        }
        info.addView(contribution);
        Object contractUntil = p.opt("contract_until");
        String contractText = contractUntil == null || contractUntil == JSONObject.NULL ? "Tidak tersedia" : "Musim " + String.valueOf(contractUntil);
        info.addView(label(a, "Kontrak berakhir: " + contractText, 11.5f, MUT, false), margins(0, 7, 0, 0));

        // kemampuan per kelompok — kartu atribut memakai permukaan kartu index.html
        info.addView(label(a, "Atribut pemain", 14, TXT, true), margins(0, 12, 0, 7));
        boolean gk = "GK".equals(pos);
        LinearLayout grid = new LinearLayout(a);
        grid.setOrientation(land ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        int[] order = gk ? new int[]{3, 2, 0, 1} : new int[]{0, 1, 2, 3};
        LinearLayout pair = null;
        int shown = 0;
        for (int gi : order) {
            LinearLayout g = new LinearLayout(a);
            g.setOrientation(LinearLayout.VERTICAL);
            g.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8));
            g.setBackground(cardSurface(ui));
            g.addView(label(a, GROUP_NAMES[gi], 12.5f, YEL, true), margins(0, 0, 0, 4));
            for (int idx : GROUPS[gi]) {
                int v = NativeCareerRepository.param(p, idx);
                LinearLayout r = new LinearLayout(a);
                r.setPadding(0, ui.dp(2), 0, ui.dp(2));
                r.addView(label(a, attrLabel(idx), 11.5f, KxUi.mix(TXT, MUT, 0.4f), false), new LinearLayout.LayoutParams(0, -2, 1f));
                TextView tv = label(a, String.valueOf(v), 12.5f, valueColor(v), true);
                r.addView(tv);
                g.addView(r);
            }
            if (land) {
                LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(0, -2, 1f);
                if (shown > 0) gl.leftMargin = ui.dp(6);
                grid.addView(g, gl);
            } else {
                if (shown % 2 == 0) { pair = new LinearLayout(a); grid.addView(pair, margins(0, 0, 0, 6)); }
                LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(0, -2, 1f);
                if (shown % 2 == 1) gl.leftMargin = ui.dp(6);
                pair.addView(g, gl);
            }
            shown++;
        }
        info.addView(grid);

        // Radar atribut native — ringkasan enam aspek dari data pemain yang sama.
        info.addView(label(a, "Radar atribut", 14, TXT, true), margins(0, 14, 0, 7));
        final int[] radarValues = new int[]{
                avg(p, new int[]{18,17,19,20,21,22,23,27,28,37}),
                avg(p, new int[]{15,24,25,26}),
                avg(p, new int[]{34,38,36,35,39,40}),
                avg(p, new int[]{16,29,30,31,32}),
                avg(p, new int[]{17,18,19,34,38}),
                avg(p, new int[]{20,21,22,23,37})};
        View radar = new View(a) {
            final Paint paint = new Paint(3);
            @Override protected void onDraw(Canvas c) {
                super.onDraw(c);
                float cx=getWidth()/2f, cy=getHeight()/2f, r=Math.min(getWidth(),getHeight())*.31f;
                String[] labels={"Teknik","Bertahan","Fisik","Kiper","Kontrol","Serangan"};
                for(int ring=1;ring<=4;ring++){
                    Path path=new Path();
                    for(int i=0;i<6;i++){ double ang=-Math.PI/2+i*Math.PI/3; float x=cx+(float)Math.cos(ang)*r*ring/4, y=cy+(float)Math.sin(ang)*r*ring/4; if(i==0)path.moveTo(x,y);else path.lineTo(x,y); }
                    path.close(); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(ui.dp(1)); paint.setColor(LINE); c.drawPath(path,paint);
                }
                Path poly=new Path();
                for(int i=0;i<6;i++){double ang=-Math.PI/2+i*Math.PI/3;float x=cx+(float)Math.cos(ang)*r*Math.max(0,Math.min(100,radarValues[i]))/100f;float y=cy+(float)Math.sin(ang)*r*Math.max(0,Math.min(100,radarValues[i]))/100f;if(i==0)poly.moveTo(x,y);else poly.lineTo(x,y);}
                poly.close(); paint.setStyle(Paint.Style.FILL); paint.setColor(KxUi.alpha(BLUE_HI,.22f)); c.drawPath(poly,paint); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(ui.dp(2)); paint.setColor(BLUE_HI); c.drawPath(poly,paint);
                paint.setStyle(Paint.Style.FILL); paint.setTextSize(ui.dp(10)); paint.setColor(MUT); paint.setTextAlign(Paint.Align.CENTER);
                for(int i=0;i<6;i++){double ang=-Math.PI/2+i*Math.PI/3;float x=cx+(float)Math.cos(ang)*(r+ui.dp(18));float y=cy+(float)Math.sin(ang)*(r+ui.dp(18))+ui.dp(4);c.drawText(labels[i],x,y,paint);}
            }
        };
        radar.setBackground(cardSurface(ui));
        info.addView(radar, new LinearLayout.LayoutParams(-1, ui.dp(220)));

        // Peta posisi native sederhana; menyorot posisi utama pemain pada lapangan.
        info.addView(label(a, "Peta posisi", 14, TXT, true), margins(0, 14, 0, 7));
        View pitch = new View(a) {
            final Paint paint = new Paint(3);
            @Override protected void onDraw(Canvas c) {
                super.onDraw(c); float w=getWidth(),h=getHeight(); RectF b=new RectF(ui.dp(14),ui.dp(10),w-ui.dp(14),h-ui.dp(10));
                paint.setStyle(Paint.Style.FILL); paint.setColor(KxUi.alpha(GRN,.10f)); c.drawRoundRect(b,ui.dp(8),ui.dp(8),paint);
                paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(ui.dp(1)); paint.setColor(KxUi.alpha(TXT,.55f)); c.drawRect(b,paint); c.drawLine(b.centerX(),b.top,b.centerX(),b.bottom,paint); c.drawCircle(b.centerX(),b.centerY(),ui.dp(25),paint);
                c.drawRect(b.left,b.centerY()-ui.dp(38),b.left+ui.dp(30),b.centerY()+ui.dp(38),paint); c.drawRect(b.right-ui.dp(30),b.centerY()-ui.dp(38),b.right,b.centerY()+ui.dp(38),paint);
                String q=pos.toUpperCase(Locale.ROOT); float px=b.centerX(), py=b.centerY();
                if(q.contains("GK")) {px=b.left+ui.dp(15);py=b.centerY();} else if(q.contains("CB")||q.contains("DF")) {px=b.left+w*.24f;py=b.centerY();} else if(q.contains("LB")||q.contains("RB")||q.contains("SB")){px=b.left+w*.24f;py=b.centerY()+(q.contains("LB")?-ui.dp(42):ui.dp(42));} else if(q.contains("DMF")||q.contains("CMF")){px=b.centerX();py=b.centerY();} else if(q.contains("AMF")||q.contains("SS")){px=b.left+w*.68f;py=b.centerY();} else if(q.contains("LWF")||q.contains("RWF")){px=b.right-ui.dp(38);py=b.centerY()+(q.contains("LWF")?-ui.dp(48):ui.dp(48));} else if(q.contains("CF")||q.contains("ST")){px=b.right-ui.dp(24);py=b.centerY();}
                paint.setStyle(Paint.Style.FILL); paint.setColor(BLUE_HI); c.drawCircle(px,py,ui.dp(9),paint); paint.setColor(TXT); paint.setTextSize(ui.dp(10)); paint.setTextAlign(Paint.Align.CENTER); c.drawText(pos,px,py-ui.dp(15),paint);
            }
        };
        pitch.setBackground(cardSurface(ui));
        info.addView(pitch, new LinearLayout.LayoutParams(-1, ui.dp(190)));

        // skill
        List<String> skills = NativeCareerRepository.skills(p);
        if (!skills.isEmpty()) {
            info.addView(label(a, "Skill pemain", 14, TXT, true), margins(0, 12, 0, 7));
            LinearLayout wrapRow = null;
            int k = 0, per = land ? 4 : 2;
            for (String s : skills) {
                if (k % per == 0) { wrapRow = new LinearLayout(a); info.addView(wrapRow, margins(0, 0, 0, 4)); }
                TextView t = label(a, GameData.skillName(s), 11.5f, TXT, false);
                t.setPadding(ui.dp(8), ui.dp(4), ui.dp(8), ui.dp(4));
                t.setBackground(rect(ui, panel2A(0.88f), 10, LINE));
                LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
                if (k % per > 0) tl.leftMargin = ui.dp(4);
                wrapRow.addView(t, tl);
                k++;
            }
            if (wrapRow != null && k % per != 0) for (int j = k % per; j < per; j++) {
                LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, 1, 1f);
                tl.leftMargin = ui.dp(4);
                wrapRow.addView(new View(a), tl);
            }
        }

        // aksi
        LinearLayout btns = new LinearLayout(a);
        TextView edit = whiteButton(a, ui, "Edit pemain");
        edit.setOnClickListener(v -> act.editPlayer(index));
        btns.addView(edit, new LinearLayout.LayoutParams(0, ui.dp(40), 1f));
        if (!KxFaces.has(a, card)) {
            TextView dl2 = blueButton(a, ui, "Unduh wajah", true);
            dl2.setOnClickListener(v -> {
                act.toast("Mengunduh wajah pemain…");
                KxFaces.ensure(a, card, ok -> a.runOnUiThread(() -> {
                    act.toast(ok ? "Wajah pemain terpasang" : "Wajah tidak ditemukan di pesdb (periksa internet)");
                    if (ok) fig.setCard(card);
                }));
            });
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(0, ui.dp(40), 1f);
            bl.leftMargin = ui.dp(8);
            btns.addView(dl2, bl);
        }
        info.addView(btns, margins(0, 12, 0, 0));

        // Susun ulang detail menjadi tab native. Semua view lama dipertahankan,
        // hanya dipindahkan ke kelompok sesuai fungsi; data tetap dari objek pemain yang sama.
        ArrayList<View> detailParts = new ArrayList<>();
        for (int i = 0; i < info.getChildCount(); i++) detailParts.add(info.getChildAt(i));
        info.removeAllViews();

        final String[] detailTabs = {"Overview", "Rating", "Position", "Skills", "Style"};
        final LinearLayout[] pages = new LinearLayout[detailTabs.length];
        for (int i = 0; i < pages.length; i++) {
            pages[i] = new LinearLayout(a);
            pages[i].setOrientation(LinearLayout.VERTICAL);
        }
        // Overview: identitas, kondisi, kontribusi, dan kontrak.
        int[] overviewParts = {0, 2, 3, 4, 5, 6};
        for (int part : overviewParts) if (part < detailParts.size()) pages[0].addView(detailParts.get(part));
        // Rating: seluruh kelompok atribut dan radar.
        for (int part = 7; part <= 10 && part < detailParts.size(); part++) pages[1].addView(detailParts.get(part));
        // Position: peta posisi lapangan.
        for (int part = 11; part <= 12 && part < detailParts.size(); part++) pages[2].addView(detailParts.get(part));
        // Skills: daftar skill pemain jika tersedia.
        int actionIndex = detailParts.size() - 1;
        for (int part = 13; part < actionIndex; part++) pages[3].addView(detailParts.get(part));
        if (pages[3].getChildCount() == 0) {
            pages[3].addView(emptyPanel("Data skill pemain belum tersedia"));
        }
        // Style: tampilkan gaya bermain aktif dan keadaan kosong secara eksplisit.
        if (detailParts.size() > 1) pages[4].addView(detailParts.get(1));
        pages[4].addView(label(a, "Gaya bermain pemain", 12, MUT, false), margins(0, 4, 0, 0));

        HorizontalScrollView tabScroll = new HorizontalScrollView(a);
        tabScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout tabRow = new LinearLayout(a);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        final TextView[] tabButtons = new TextView[detailTabs.length];
        FrameLayout tabContent = new FrameLayout(a);
        final int selectedTabBg = KxUi.mix(PANEL, YEL, 0.20f);
        for (int i = 0; i < detailTabs.length; i++) {
            final int tabIndex = i;
            TextView tab = label(a, detailTabs[i], 12, MUT, true);
            tab.setGravity(Gravity.CENTER);
            tab.setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(10));
            tab.setBackground(rect(ui, panel2A(0.72f), 8, LINE));
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, ui.dp(40));
            if (i > 0) tl.leftMargin = ui.dp(6);
            tabRow.addView(tab, tl);
            tabButtons[i] = tab;
            pages[i].setVisibility(i == 0 ? View.VISIBLE : View.GONE);
            tabContent.addView(pages[i], new FrameLayout.LayoutParams(-1, -2));
            tab.setOnClickListener(v -> {
                for (int k = 0; k < pages.length; k++) {
                    boolean active = k == tabIndex;
                    pages[k].setVisibility(active ? View.VISIBLE : View.GONE);
                    tabButtons[k].setTextColor(active ? YEL : MUT);
                    tabButtons[k].setBackground(rect(ui, active ? selectedTabBg : panel2A(0.72f), 8, active ? YEL : LINE));
                }
            });
        }
        for (int i = 0; i < tabButtons.length; i++) {
            boolean active = i == 0;
            tabButtons[i].setTextColor(active ? YEL : MUT);
            tabButtons[i].setBackground(rect(ui, active ? selectedTabBg : panel2A(0.72f), 8, active ? YEL : LINE));
        }
        tabScroll.addView(tabRow);
        info.addView(tabScroll, margins(0, 0, 0, 10));
        info.addView(tabContent, new LinearLayout.LayoutParams(-1, -2));
        // Aksi edit dan unduh wajah tetap tersedia di bawah konten tab.
        if (actionIndex >= 0 && actionIndex < detailParts.size())
            info.addView(detailParts.get(actionIndex), margins(0, 12, 0, 0));

        if (land) {
            ScrollView s = new ScrollView(a);
            s.addView(info);
            root.addView(s, new LinearLayout.LayoutParams(0, -1, 1.6f));
            return root;
        }
        root.addView(info);
        return scroll(root);
    }

    LinearLayout.LayoutParams margins(int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(ui.dp(l), ui.dp(t), ui.dp(r), ui.dp(b));
        return p;
    }
}
