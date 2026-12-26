package com.keey.x;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.RadialGradient;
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
    // ---- palet: tata letak referensi PC, warna mengikuti tema UI (logo klub / warna pilihan sendiri)
    // Struktur visual mengikuti video referensi Master League PES 2018.
    // Seluruh warna tetap berasal dari tema aktif KeeyX, termasuk brand/warna klub.
    static int BG_TOP = 0xFF0B1020, BG_BOT = 0xFF060A12, BAND = 0xFF1B2C9C;
    static int PANEL = 0xFF18233B, PANEL2 = 0xFF202D44, LINE = 0x2EFFFFFF;
    static int YEL = 0xFFE4F20F, BLUE = 0xFF1E2BD4, BLUE_HI = 0xFF3D4CFF, BLUE_DK = 0xFF141C8E, RED = 0xFFE3182E;
    static int TXT = 0xFFFFFFFF, MUT = 0xFF9AA3C4, GRN = 0xFF2EE58A, ON_BTN = 0xFFFFFFFF;
    /** Teks kontras di atas seleksi aksen tema aktif. */
    static int INK = 0xFF0B0F2E, CARD_HI = 0xFFF6F7FF, SOFT = 0xFFDDE2FF;

    /** Tema Master League mengambil token KeeyX yang sama dengan seluruh aplikasi. */
    static void applyTheme(KxUi ui) {
        if (ui == null) return;
        int acc = ui.BRAND ? ui.LG_R : ui.ACCENT;
        int acc2 = ui.BRAND ? ui.LG_B : ui.ACCENT2;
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
        RED = KxUi.mix(0xFFE3182E, ui.BG, 0.05f);
        TXT = ui.TEXT;
        MUT = ui.MUTED;
        GRN = KxUi.mix(0xFF2EE58A, acc, 0.12f);
        ON_BTN = ThemeManager.onColor(acc);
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

    public static final String[][] MENU = {
            {"Beranda", "home"}, {"Klub", "club"}, {"Jadwal", "calendar"},
            {"Skuad", "pitch"}, {"Pemain", "person"}, {"Taktik", "tactics"}, {"Kontrak", "contract"},
            {"Penghargaan", "star"}, {"Klasemen", "trophy"}, {"Transfer", "transfer"},
            {"Perkembangan", "dev"}, {"Keuangan", "finance"}, {"Pelatih", "coach"},
            {"Musim", "season"}, {"Laporan", "chart"},
            {"Dewan direksi", "contract"}, {"Riwayat lama", "chart"}, {"Berita", "calendar"},
            {"Kotak masuk", "calendar"}};

    /** Menu samping seperti ml.zip: 6 bagian; tiap bagian punya sub-tab. Semua 15 layar lama tetap terjangkau. */
    static final String[][] SECTIONS = {
            {"Beranda", "home", "Beranda", "Klub", "Laporan", "Berita", "Kotak masuk"},
            {"Transfer", "transfer", "Transfer", "Kontrak"},
            {"Perkembangan", "dev", "Perkembangan", "Skuad", "Pemain", "Taktik", "Pelatih"},
            {"Keuangan", "finance", "Keuangan", "Riwayat lama"},
            {"Me", "person", "Penghargaan", "Dewan direksi"},
            {"Musim", "trophy", "Klasemen", "Jadwal", "Musim"}};

    static int sectionOf(String tab) {
        if ("Riwayat lama".equals(tab)) return 3; // Arsip save lama tetap berada di kelompok Keuangan.
        for (int i = 0; i < SECTIONS.length; i++)
            for (int j = 2; j < SECTIONS[i].length; j++) if (SECTIONS[i][j].equals(tab)) return i;
        return 0;
    }

    public static String[] tabs() {
        String[] t = new String[MENU.length];
        for (int i = 0; i < MENU.length; i++) t[i] = MENU[i][0];
        return t;
    }

    static final String[] MONTHS = {"Agustus", "September", "Oktober", "November", "Desember", "Januari",
            "Februari", "Maret", "April", "Mei"};

    static String groupOf(String pos) { return GameLabels.group(pos); }

    static Typeface heavy() { return Typeface.create("sans-serif-condensed", Typeface.BOLD); }

    // =================================================================== kerangka

    /** Aksi dari kerangka ke layar (Lanjut = mainkan pekan berikutnya). */
    public interface Chrome {
        void open(String tab);
        void back();
        void next();
    }

    /** Rel samping ml.zip: ikon di atas label, bagian aktif diberi garis aksen di kiri; Kembali di dasar. */
    /** Sub-tab teks di atas konten (seperti Ikhtisar/Kotak masuk di ml.zip); null bila bagian hanya punya satu layar. */
    private static View subTabs(Activity a, KxUi ui, String tab, Chrome ch) {
        final String[] sec = SECTIONS[sectionOf(tab)];
        if (sec.length <= 3) return null;
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(ui.dp(12), 0, ui.dp(12), 0);
        for (int j = 2; j < sec.length; j++) {
            final String name = sec[j];
            boolean on = name.equals(tab);
            LinearLayout cell = new LinearLayout(a);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView t = label(a, name, 13.5f, on ? TXT : MUT, on);
            t.setGravity(Gravity.CENTER);
            t.setPadding(ui.dp(14), 0, ui.dp(14), 0);
            cell.addView(t, new LinearLayout.LayoutParams(-2, 0, 1f));
            View line = new View(a);
            line.setBackgroundColor(on ? BLUE_HI : 0x00000000);
            cell.addView(line, new LinearLayout.LayoutParams(-1, ui.dp(2)));
            cell.setOnClickListener(v -> ch.open(name));
            row.addView(cell, new LinearLayout.LayoutParams(-2, -1));
        }
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(row, new FrameLayout.LayoutParams(-2, -1));
        return hs;
    }

    /** Surface kartu mengikuti .card pada index.html: --card, --line, radius 14dp. */
    static GradientDrawable cardSurface(KxUi ui) {
        return rect(ui, panelA(0.97f), KxDesignSystem.CARD_RADIUS, LINE);
    }

    static TextView blueButton(Activity a, KxUi ui, String s, boolean strong) {
        TextView button = label(a, s, 12.5f, strong ? ON_BTN : TXT, true);
        button.setGravity(Gravity.CENTER);
        button.setPadding(ui.dp(14), ui.dp(8), ui.dp(14), ui.dp(8));
        button.setMinHeight(ui.dp(38));
        button.setBackground(ui.ripple(rect(ui, strong ? BLUE_HI : PANEL2, 4,
                strong ? KxUi.alpha(BLUE_HI, 0.82f) : LINE), 4));
        button.setFocusable(true);
        button.setClickable(true);
        return button;
    }

    static TextView whiteButton(Activity a, KxUi ui, String s) {
        TextView button = label(a, s, 12.5f, TXT, true);
        button.setGravity(Gravity.CENTER);
        button.setPadding(ui.dp(14), ui.dp(8), ui.dp(14), ui.dp(8));
        button.setMinHeight(ui.dp(38));
        button.setBackground(ui.ripple(rect(ui, PANEL2, 4, LINE), 4));
        button.setFocusable(true);
        button.setClickable(true);
        return button;
    }

    static TextView label(Activity a, String s, float sp, int color, boolean bold) {
        KxUi ui = KxUi.current();
        TextView label = ui != null && ui.a == a
                ? ui.text(s, sp, color, bold)
                : new KxDesignSystem(new KxUi(a, KxUi.lastColors(a))).text(s, sp, color, bold);
        return KxUi.oneLine(label);
    }

    static GradientDrawable rect(KxUi ui, int fill, float r, int stroke) {
        return ui.rect(fill, r, stroke);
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

    /** Latar native mengikuti permukaan dasar index.html; tanpa pita dekoratif lama. */
    static final class Bg extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final float px;
        Bg(float px) { this.px = px; }
        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            float w = b.width(), h = b.height();
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(0, b.top, 0, b.bottom,
                    new int[]{BG_TOP, BG_BOT, KxUi.mix(BG_BOT, 0xFF000000, 0.22f)},
                    new float[]{0f, 0.62f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(b, p);
            p.setShader(new RadialGradient(b.left + w * 0.14f, b.top + h * 0.08f,
                    Math.max(w, h) * 0.62f,
                    new int[]{KxUi.alpha(BLUE_HI, 0.08f), KxUi.alpha(BLUE, 0.025f), 0x00000000},
                    new float[]{0f, 0.48f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(b, p);
            p.setShader(new RadialGradient(b.left + w * 0.88f, b.top + h * 0.08f,
                    Math.max(w, h) * 0.54f,
                    new int[]{KxUi.alpha(BLUE_HI, 0.045f), 0x00000000},
                    new float[]{0f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(b, p);
            p.setShader(null);

            // Original abstract stadium bowl: roof arch, upper tier and low-contrast crowd bands.
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(px, Math.min(w, h) * 0.0018f));
            p.setColor(KxUi.alpha(BLUE_HI, 0.08f));
            path.reset();
            path.moveTo(b.left + w * 0.025f, b.top + h * 0.29f);
            path.cubicTo(b.left + w * 0.20f, b.top - h * 0.02f,
                    b.left + w * 0.80f, b.top - h * 0.02f,
                    b.left + w * 0.975f, b.top + h * 0.29f);
            c.drawPath(path, p);
            p.setColor(KxUi.alpha(0xFFB7D0D5, 0.075f));
            path.reset();
            path.moveTo(b.left + w * 0.015f, b.top + h * 0.42f);
            path.cubicTo(b.left + w * 0.24f, b.top + h * 0.22f,
                    b.left + w * 0.76f, b.top + h * 0.22f,
                    b.left + w * 0.985f, b.top + h * 0.42f);
            c.drawPath(path, p);
            for (int i = 0; i < 4; i++) {
                float y = b.top + h * (0.48f + i * 0.055f);
                p.setColor(KxUi.alpha(0xFF9CB5BC, 0.035f + i * 0.006f));
                c.drawLine(b.left + w * 0.035f, y, b.right - w * 0.035f, y, p);
            }
            p.setStyle(Paint.Style.FILL);
            p.setShader(null);
            p.setColorFilter(null);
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
        void editContract(int index);
        /** Isi tab lama (Transfer, Perkembangan, Keuangan) di dalam kerangka Master League. */
        View delegate(String section, String tab);
        void refresh();
        void showSub(View v);
        void toast(String m);
        SaveFileCodec.SaveDocument doc();
        void buy(String worldId, String name, boolean free);
        void sell(String worldId, String name, long club, double value);
        /** Buka editor pelatih (nama, kemampuan). */
        void editCoach();
        /** Buka dialog ubah saldo dompet pelatih. */
        void editWallet();
        /** Buka tab Master League lain (mis. dari Kotak masuk). */
        void openTab(String tab);
        /** Buka alur pindah klub yang sama dengan dashboard karier, termasuk backup. */
        void showClubSwitch();
    }

    private final Activity a;
    private final KxUi ui;
    private final NativeCareerRepository repo;
    private final SeasonData sd;
    private final Actions act;
    private static int selRound = -1;
    private static String selCard;
    private Map<Long, Integer> strengthCache;

    public KxMasterLeague(Activity a, KxUi ui, NativeCareerRepository repo, SeasonData sd, Actions act) {
        this.a = a;
        this.ui = ui;
        this.repo = repo;
        this.sd = sd;
        this.act = act;
        applyTheme(ui);
    }

    void showClubSwitch() { act.showClubSwitch(); }

    public View page(String tab) throws JSONException {
        final View content;
        switch (tab == null ? "Beranda" : tab) {
            case "Jadwal": content = schedule(); break;
            case "Skuad": content = squad(); break;
            case "Klasemen": content = table(); break;
            case "Transfer": content = transfer(); break;
            case "Perkembangan": content = development(); break;
            case "Keuangan": content = new KxMlPages(this, a, ui, repo, sd, act).finance(); break;
            case "Musim": content = new KxMlPages(this, a, ui, repo, sd, act).season(); break;
            case "Liga": content = liga(); break;
            case "Statistik": case "Eropa":
                content = new KxMlPages(this, a, ui, repo, sd, act).seasonSection(tab); break;
            case "Klub": content = new KxMlClub(this, a, ui, repo, sd).page(); break;
            case "Pemain": content = new KxMlPages(this, a, ui, repo, sd, act).players(); break;
            case "Taktik": content = act.delegate("club", "Taktik"); break;
            case "Kontrak": content = new KxMlPages(this, a, ui, repo, sd, act).contracts(); break;
            case "Penghargaan": content = new KxMlHonors(this, a, ui, repo, sd, act).page(); break;
            case "Pelatih": content = new KxMlCoach(this, a, ui, repo, sd, act).profile(); break;
            case "Dompet": content = new KxMlCoach(this, a, ui, repo, sd, act).wallet(); break;
            case "Kursus": content = new KxMlPages(this, a, ui, repo, sd, act).courses(); break;
            case "Dewan direksi": content = new KxMlMe(this, a, ui, repo, sd).board(); break;
            case "Riwayat lama": content = new KxMlMe(this, a, ui, repo, sd).bets(); break;
            case "Berita": content = new KxMlNews(this, a, ui, repo, sd, act).page(); break;
            case "Kotak masuk": content = new KxMlInbox(this, a, ui, repo, sd, act).page(); break;
            case "Editor": content = act.delegate("editor", "Aksi cepat"); break;
            case "Laporan": content = act.delegate("season", "Statistik"); break;
            default: content = home(); break;
        }
        // Transisi halaman native yang ringan; tidak mengubah state atau listener layar.
        content.setAlpha(0f);
        content.setTranslationY(ui.dp(5));
        content.animate().alpha(1f).translationY(0f).setDuration(170L).start();
        return content;
    }

    LinearLayout pageBox() {
        return ui.design().page(true);
    }

    View scroll(View v) {
        return ui.design().scroll(v, true);
    }

    TextView title(String s) {
        return ui.design().title(s);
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
                        if (l == null) by.put(c, l = new ArrayList<>(11));
                        // Simpan hanya 11 OVR tertinggi per klub. Kekuatan tim hanya
                        // memakai starting XI terbaik; menyimpan seluruh pemain lalu
                        // mengurutkannya setiap membuka Beranda memboroskan alokasi.
                        if (l.size() < 11) {
                            l.add(o);
                        } else {
                            int minAt = 0;
                            for (int i = 1; i < l.size(); i++) {
                                if (l.get(i) < l.get(minAt)) minAt = i;
                            }
                            if (o > l.get(minAt)) l.set(minAt, o);
                        }
                    }
                }
                for (Map.Entry<Long, List<Integer>> e : by.entrySet()) {
                    List<Integer> best = e.getValue();
                    int sum = 0;
                    for (int o : best) sum += o;
                    strengthCache.put(e.getKey(), Math.round(sum / (float) best.size()));
                }
            } catch (Exception ignored) { }
        }
        Integer v = strengthCache.get(club);
        return v == null ? 0 : v;
    }

    // ------------------------------------------------------------------ Beranda

    private View home() throws JSONException {
        LinearLayout p = pageBox();
        long me = sd.myTeam();
        SeasonData.Match next = sd.nextMatch();
        LinearLayout main = new LinearLayout(a);
        main.setOrientation(LinearLayout.VERTICAL);
        main.addView(next != null ? heroPanel(next, me) : emptyPanel("Musim liga selesai"));
        main.addView(statTiles(me), margins(0, 10, 0, 0));
        View fx = fixtureStrip(me);
        if (fx != null) main.addView(fx, margins(0, 10, 0, 0));
        LinearLayout side = new LinearLayout(a);
        side.setOrientation(LinearLayout.VERTICAL);
        side.addView(recent(me));
        try { side.addView(new KxMlFans(this, a, ui, repo, sd, act).card(), margins(0, 10, 0, 0)); }
        catch (RuntimeException ignored) { }
        boolean wideDashboard = MusicPanelLayoutPolicy.useWideDashboardColumns(
                availableContentWidthPx(), availableContentHeightPx(),
                a.getResources().getDisplayMetrics().density);
        if (wideDashboard) {
            // Tablet / workspace lebar: dua kolom hanya saat kartu utama dan panel samping tetap lega.
            LinearLayout r = new LinearLayout(a);
            r.setGravity(Gravity.TOP);
            r.addView(main, new LinearLayout.LayoutParams(0, -2, 2.1f));
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, -2, 1f);
            sl.leftMargin = ui.dp(12);
            r.addView(side, sl);
            p.addView(r);
        } else {
            // Potret: susun vertikal; kolom samping tidak dipaksa menyempit di layar HP.
            p.addView(main);
            p.addView(side, margins(0, 12, 0, 0));
        }
        return scroll(p);
    }

    /** Identitas klub yang selalu terlihat sebelum kartu laga, dengan hierarki ringkas di kedua orientasi. */
    private View clubIdentityHeader(long me) {
        LinearLayout card = new LinearLayout(a);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        card.setBackground(rect(ui, PANEL, 8, LINE));
        card.addView(crest(me, land() ? 54 : 48));

        LinearLayout info = new LinearLayout(a);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(ui.dp(12), 0, ui.dp(8), 0);
        info.addView(label(a, "MASTER LEAGUE · KARIER OFFLINE", 9.5f, BLUE_HI, true));
        TextView club = label(a, sd.clubName(me), land() ? 18 : 16, TXT, true);
        club.setSingleLine(true);
        club.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.addView(club);
        TextView meta = label(a, sd.myLeagueName() + " · Musim " + sd.season(), 11, MUT, false);
        meta.setSingleLine(true);
        meta.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.addView(meta);
        card.addView(info, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView mode = label(a, "OFFLINE", 9.5f, ON_BTN, true);
        mode.setPadding(ui.dp(9), ui.dp(5), ui.dp(9), ui.dp(5));
        mode.setBackground(rect(ui, BLUE_DK, 12, BLUE_HI));
        card.addView(mode);
        return card;
    }

    /** Kartu laga berikutnya: dua klub di sisi, tengah berisi tanggal, bawah peluang dan tombol Lanjut. */
    private View heroPanel(SeasonData.Match m, long me) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(rect(ui, PANEL, 6, LINE));
        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(8));
        head.addView(label(a, "Pekan " + m.round, 15, TXT, true), new LinearLayout.LayoutParams(0, -2, 1f));
        head.addView(label(a, sd.myLeagueName(), 11.5f, MUT, false));
        box.addView(head);

        LinearLayout stage = new LinearLayout(a);
        stage.setGravity(Gravity.CENTER);
        stage.setPadding(ui.dp(land() ? 10 : 6), ui.dp(land() ? 26 : 16),
                ui.dp(land() ? 10 : 6), ui.dp(land() ? 26 : 16));
        stage.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{KxUi.mix(BLUE, BG_BOT, 0.55f), BG_BOT, KxUi.mix(BLUE_HI, BG_BOT, 0.62f)}));
        stage.addView(heroTeam(m.home, me), new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout mid = new LinearLayout(a);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.setGravity(Gravity.CENTER_HORIZONTAL);
        mid.setPadding(ui.dp(6), 0, ui.dp(6), 0);
        String when = m.date == null || m.date.isEmpty() ? "Pekan " + m.round : m.date;
        mid.addView(label(a, m.played() ? m.hg + " - " + m.ag : when, land() ? 20 : 17, TXT, true));
        TextView ven = label(a, m.home == me ? "Kandang" : m.away == me ? "Tandang" : "Liga", 11.5f, MUT, false);
        ven.setLetterSpacing(0.2f);
        ven.setPadding(0, ui.dp(3), 0, ui.dp(5));
        mid.addView(ven);
        TextView left = label(a, "Pekan " + m.round + " dari " + sd.rounds(), 11, TXT, true);
        left.setPadding(ui.dp(10), ui.dp(3), ui.dp(10), ui.dp(3));
        left.setBackground(rect(ui, KxUi.alpha(TXT, 0.08f), 12, LINE));
        mid.addView(left);
        stage.addView(mid, new LinearLayout.LayoutParams(0, -2,0.9f));
        stage.addView(heroTeam(m.away, me), new LinearLayout.LayoutParams(0, -2, 1f));
        box.addView(stage);

        // peluang (Elo sederhana dari selisih kekuatan + keuntungan kandang)
        int sh = strength(m.home), sa = strength(m.away);
        double d = (sh > 0 && sa > 0 ? sh - sa : 0) + 2;
        double ph = 1 / (1 + Math.pow(10, -d / 10.0));
        double draw = Math.max(0.12, 0.28 - Math.abs(ph - 0.5) * 0.3);
        int pH = (int) Math.round(ph * (1 - draw) * 100), pD = (int) Math.round(draw * 100), pA = Math.max(0, 100 - pH - pD);
        LinearLayout strip = new LinearLayout(a);
        strip.setGravity(Gravity.CENTER_VERTICAL);
        strip.setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(12));
        strip.setBackgroundColor(KxUi.alpha(BG_BOT, 0.6f));
        String[] names = {"Menang kandang", "Seri", "Menang tandang"};
        int[] vals = {pH, pD, pA};
        for (int i = 0; i < 3; i++) {
            LinearLayout c = new LinearLayout(a);
            c.setOrientation(LinearLayout.VERTICAL);
            LinearLayout lr = new LinearLayout(a);
            lr.addView(label(a, names[i] + " ", 10.5f, MUT, false));
            lr.addView(label(a, vals[i] + "%", 12.5f, TXT, true));
            c.addView(lr);
            android.widget.ProgressBar bar = new android.widget.ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
            bar.setMax(100);
            bar.setProgress(vals[i]);
            bar.setProgressTintList(android.content.res.ColorStateList.valueOf(i == 1 ? MUT : BLUE_HI));
            bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(LINE));
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, ui.dp(5));
            bl.topMargin = ui.dp(4);
            c.addView(bar, bl);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i > 0) cl.leftMargin = ui.dp(10);
            strip.addView(c, cl);
        }
        TextView go = label(a, "Lanjut", 13, ON_BTN, true);
        go.setLetterSpacing(0.1f);
        go.setGravity(Gravity.CENTER);
        go.setPadding(ui.dp(18), ui.dp(9), ui.dp(18), ui.dp(9));
        go.setBackground(ui.ripple(rect(ui, BLUE_HI, 4, 0), 4));
        go.setOnClickListener(v -> { GameShell sh2 = shellRef; if (sh2 != null && sh2.mlNext != null) sh2.mlNext.run(); });
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(-2, -2);
        gl.leftMargin = ui.dp(12);
        strip.addView(go, gl);
        box.addView(strip);
        return box;
    }

    private View heroTeam(long id, long me) {
        LinearLayout t = new LinearLayout(a);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.addView(crest(id, land() ? 76 : 62));
        TextView nm = label(a, sd.clubName(id), land() ? 15 : 13, id == me ? YEL : TXT, true);
        nm.setGravity(Gravity.CENTER);
        nm.setMaxLines(2);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nm.setPadding(0, ui.dp(8), 0, 0);
        t.addView(nm, new LinearLayout.LayoutParams(-1, -2));
        int st = strength(id);
        TextView sv = label(a, "Kekuatan " + (st > 0 ? st : "-"), 11.5f, MUT, false);
        sv.setGravity(Gravity.CENTER);
        sv.setPadding(0, ui.dp(2), 0, ui.dp(6));
        t.addView(sv, new LinearLayout.LayoutParams(-1, -2));
        t.addView(formDots(sd.form(id, 5)));
        return t;
    }

    private View formDots(String form) {
        LinearLayout r = new LinearLayout(a);
        String f = form == null ? "" : form;
        for (int i = 0; i < 5; i++) {
            char c = i < f.length() ? f.charAt(i) : 0;
            View dot = new View(a);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(c == 'M' ? 0xFF2EE58A : c == 'S' ? 0xFFE4B93A : c == 'K' ? RED : KxUi.alpha(TXT, 0.18f));
            dot.setBackground(g);
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(ui.dp(11), ui.dp(11));
            l.leftMargin = ui.dp(2);
            l.rightMargin = ui.dp(2);
            r.addView(dot, l);
        }
        return r;
    }

    private View statTile(String icon, String value, String name, int ring) {
        LinearLayout t = new LinearLayout(a);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(ui.dp(10), ui.dp(10), ui.dp(10), ui.dp(10));
        t.setBackground(rect(ui, KxUi.alpha(PANEL, 0.9f), 6, LINE));
        FrameLayout ic = new FrameLayout(a);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(0);
        g.setStroke(Math.max(2, ui.dp(3)), ring);
        ic.setBackground(g);
        KxIconView iv = new KxIconView(a, icon, ring);
        FrameLayout.LayoutParams il = new FrameLayout.LayoutParams(ui.dp(20), ui.dp(20));
        il.gravity = Gravity.CENTER;
        ic.addView(iv, il);
        t.addView(ic, new LinearLayout.LayoutParams(ui.dp(42), ui.dp(42)));
        LinearLayout tx = new LinearLayout(a);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.setPadding(ui.dp(10), 0, 0, 0);
        TextView v = label(a, value, 18, TXT, true);
        v.setSingleLine(true);
        v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tx.addView(v);
        TextView n = label(a, name, 11, MUT, false);
        n.setPadding(0, ui.dp(2), 0, 0);
        tx.addView(n);
        t.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));
        return t;
    }

    private View statTiles(long me) throws JSONException {
        JSONObject s = repo.summary();
        int cur = Math.min(sd.rounds(), Math.max(1, sd.currentRound(sd.myState())));
        View[] tiles = {
                statTile("trophy", sd.displayRank() > 0 ? String.valueOf(sd.displayRank()) : "-", "Peringkat", 0xFF2EE58A),
                statTile("star", s.optString("points", "0"), "Poin", 0xFFE4B93A),
                statTile("chart", s.optInt("won") + "-" + s.optInt("drawn") + "-" + s.optInt("lost"), "Rekor", BLUE_HI),
                statTile("finance", KxUi.money(repo.budget()), "Dana klub", RED),
                statTile("person", String.valueOf(repo.playerCount()), "Pemain", 0xFF3D9BFF),
                statTile("calendar", String.valueOf(Math.max(0, sd.rounds() - cur + 1)), "Laga tersisa", 0xFFB06BFF)};
        // Three columns only when the Master League dashboard's wider split breakpoint fits.
        int cols = MusicPanelLayoutPolicy.useWideDashboardColumns(
                availableContentWidthPx(), availableContentHeightPx(),
                a.getResources().getDisplayMetrics().density) ? 3 : 2;
        LinearLayout grid = new LinearLayout(a);
        grid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = null;
        for (int i = 0; i < tiles.length; i++) {
            if (i % cols == 0) {
                row = new LinearLayout(a);
                grid.addView(row, margins(0, i == 0 ? 0 : 8, 0, 0));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i % cols > 0) lp.leftMargin = ui.dp(8);
            row.addView(tiles[i], lp);
        }
        if (tiles.length % cols != 0) {
            View spacer = new View(a);
            row.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
        }
        return grid;
    }

    /** Tiga laga mendatang setelah laga berikutnya. */
    private View fixtureStrip(long me) {
        JSONObject st = sd.myState();
        if (st == null) return null;
        List<SeasonData.Match> up = new ArrayList<>();
        for (SeasonData.Match m : sd.teamMatches(st, me)) if (!m.played()) up.add(m);
        if (up.size() < 2) return null;
        LinearLayout box = new LinearLayout(a);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        box.setBackground(rect(ui, KxUi.alpha(PANEL, 0.9f), 6, LINE));
        box.addView(new KxIconView(a, "calendar", MUT), new LinearLayout.LayoutParams(ui.dp(22), ui.dp(22)));
        for (int i = 1; i < Math.min(4, up.size()); i++) {
            SeasonData.Match m = up.get(i);
            long opp = m.home == me ? m.away : m.home;
            LinearLayout chip = new LinearLayout(a);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setPadding(ui.dp(8), ui.dp(5), ui.dp(10), ui.dp(5));
            chip.setBackground(rect(ui, PANEL2, 16, 0));
            chip.addView(crestSmall(opp));
            TextView ha = label(a, m.home == me ? "K" : "T", 10.5f, TXT, true);
            ha.setPadding(ui.dp(6), 0, ui.dp(6), 0);
            chip.addView(ha);
            chip.addView(label(a, "P" + m.round, 12, MUT, true));
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
            cl.leftMargin = ui.dp(8);
            box.addView(chip, cl);
        }
        return box;
    }

    /** Buka layar di luar Master League (mis. editor dana). */
    void open(String section, String tab) {
        GameShell sh = shellRef;
        if (sh != null) sh.open(section, tab);
    }

    private static GameShell shellRef;
    public static void bindShell(GameShell s) { shellRef = s; }

    /** Use the shell's measured layout when available; fall back to the actual viewport otherwise. */
    boolean isLandscapeLayout() {
        GameShell bound = shellRef;
        if (bound != null) return bound.isLandscape();
        android.util.DisplayMetrics dm = a.getResources().getDisplayMetrics();
        boolean configuredLandscape = a.getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        return ViewportOrientationPolicy.isLandscape(dm.widthPixels, dm.heightPixels, configuredLandscape);
    }

    int availableContentWidthPx() {
        GameShell bound = shellRef;
        if (bound != null) return bound.availableContentWidthPx();
        android.view.View decor = a.getWindow() == null ? null : a.getWindow().getDecorView();
        int width = decor == null ? 0 : decor.getWidth();
        return Math.max(1, width > 0 ? width : a.getResources().getDisplayMetrics().widthPixels);
    }

    int availableContentHeightPx() {
        GameShell bound = shellRef;
        if (bound != null) return bound.availableContentHeightPx();
        android.view.View decor = a.getWindow() == null ? null : a.getWindow().getDecorView();
        int height = decor == null ? 0 : decor.getHeight();
        return Math.max(1, height > 0 ? height : a.getResources().getDisplayMetrics().heightPixels);
    }

    boolean useLandscapeColumns() {
        if (!isLandscapeLayout()) return false;
        return MusicPanelLayoutPolicy.useLandscapeColumns(
                availableContentWidthPx(), availableContentHeightPx(),
                a.getResources().getDisplayMetrics().density);
    }

    View emptyPanel(String s) {
        LinearLayout b = new LinearLayout(a);
        b.setGravity(Gravity.CENTER);
        b.setBackground(cardSurface(ui));
        b.addView(label(a, s, 14, MUT, true));
        b.setMinimumHeight(ui.dp(150));
        return b;
    }

    /** Panel laga seperti referensi Matchday: logo besar, V, nama, kekuatan di pita hijau. */
    private View matchPanel(SeasonData.Match m, long me) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(rect(ui, PANEL, 14, LINE));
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
            CrestView c = crest(id,72);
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
            if (s == 0) { View d = new View(a); d.setBackgroundColor(KxUi.alpha(TXT, 0.22f)); str.addView(d, new LinearLayout.LayoutParams(ui.dp(1), -1)); }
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
        box.setBackground(cardSurface(ui));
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

    static final String[] TR_TABS = {"Pasar", "Scouting", "Tawaran", "Daftar jual", "Pemain liga", "Pemain bebas", "Riwayat"};
    private static String trTab = "Pasar", trPos = "Semua", trQuery = "";
    private static int trStars = 0;
    private static boolean trByValue;

    /** Bintang pasar dari OVR. */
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

    /** Umur pemain dari tanggal lahir di data pasar; 0 bila tidak ada. */
    int ageOf(JSONObject o) { return ageFromBorn(o.optString("born", "")); }

    /** Laporan scout pemain (dipakai KxMlTransfer). */
    View scoutView(JSONObject o, boolean mine) { return new KxMlTransferDetail(this, a, ui, sd, act).view(o, mine); }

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
        // sub-tab dipindah ke bilah atas (GameShell), seperti referensi
        JSONObject win = tr.getWindowStatus();
        boolean open = transferWindow(sd);
        TextView ws = label(a, (open ? "■ Jendela transfer terbuka" : "■ Jendela transfer tutup — tawaran diproses saat jendela buka")
                + (win.optString("to", "").isEmpty() ? "" : "  ·  sampai " + win.optString("to")), 11.5f, open ? YEL : MUT, true);
        p.addView(ws, margins(0, 0, 0, 8));
        long me = sd.myTeam();
        switch (trTab) {
            case "Scouting": scouting(p, tr, me); break;
            case "Tawaran": new KxMlTransferMore(this, a, ui, repo, sd, act).offers(p); break;
            case "Pemain liga": new KxMlTransferMore(this, a, ui, repo, sd, act).leaguePlayers(p); break;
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
        new KxMlTransfer(this, a, ui, sd, act).list(p, rows, false);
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
        if (!young.isEmpty()) new KxMlTransfer(this, a, ui, sd, act).list(p, young.subList(0, Math.min(40, young.size())), false);
    }

    private void sellList(LinearLayout p, NativeTransferRepository tr, long me) throws JSONException {
        JSONArray own = tr.listClubPlayers(me);
        List<JSONObject> l = new ArrayList<>();
        for (int i = 0; i < own.length(); i++) if (own.optJSONObject(i) != null) l.add(own.optJSONObject(i));
        Collections.sort(l, (x, y) -> Double.compare(y.optDouble("value"), x.optDouble("value")));
        p.addView(label(a, "Ketuk pemain untuk laporan & jual", 11.5f, MUT, false), margins(0, 0, 0, 6));
        if (l.isEmpty()) p.addView(emptyPanel("Tidak ada pemain klub"));
        if (!l.isEmpty()) new KxMlTransfer(this, a, ui, sd, act).list(p, l, true);
    }

    private void freeList(LinearLayout p, NativeTransferRepository tr) throws JSONException {
        JSONArray fa = tr.listFreeAgents(150);
        p.addView(label(a, fa.length() + " pemain bebas kontrak · tanpa biaya transfer", 11.5f, MUT, false), margins(0, 0, 0, 6));
        if (fa.length() == 0) p.addView(emptyPanel("Tidak ada pemain bebas"));
        List<JSONObject> faRows = new ArrayList<>();
        for (int i = 0; i < fa.length(); i++) if (fa.optJSONObject(i) != null) faRows.add(fa.optJSONObject(i));
        if (!faRows.isEmpty()) new KxMlTransfer(this, a, ui, sd, act).list(p, faRows, false);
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

    // ------------------------------------------------------------------ Perkembangan

    static final String[] DEV_TABS = {"Rencana mingguan", "Latihan individu", "Catatan", "Akademi"};
    private static String devTab = "Rencana mingguan";

    /** Sub-tab yang ditampilkan di bilah atas untuk halaman ini; null bila halaman tak punya sub-tab. */
    static String[] topSubTabs(String tab) {
        if ("Transfer".equals(tab)) return TR_TABS;
        if ("Perkembangan".equals(tab)) return DEV_TABS;
        if ("Keuangan".equals(tab)) return KxMlPages.FIN_TABS;
        return null;
    }

    static String topSubCur(String tab) {
        if ("Transfer".equals(tab)) return trTab;
        if ("Perkembangan".equals(tab)) return devTab;
        if ("Keuangan".equals(tab)) return KxMlPages.finTab;
        return null;
    }

    static void topSubSet(String tab, String v) {
        if ("Transfer".equals(tab)) trTab = v;
        else if ("Perkembangan".equals(tab)) devTab = v;
        else if ("Keuangan".equals(tab)) KxMlPages.finTab = v;
    }

    static String topSubLabel(String v) {
        switch (v) {
            case "Pemain bebas": return "Pemain bebas transfer";
            case "Catatan": return "Catatan perkembangan";
            default: return v;
        }
    }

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
        switch (devTab) {
            case "Latihan individu": new KxMlDev(this, a, ui, repo, act).individual(p); break;
            case "Catatan": new KxMlDev(this, a, ui, repo, act).notes(p); break;
            case "Akademi": new KxMlDev(this, a, ui, repo, act).academy(p, sd); break;
            default: weeklyPlan(p);
        }
        return scroll(p);
    }

    static String dayLabel(String d) {
        switch (d == null ? "" : d) {
            case "intense": case "hard": case "high": return "Intens";
            case "normal": return "Normal";
            case "recovery": return "Pemulihan";
            default: return "Libur";
        }
    }

    static int dayColor(String d) {
        switch (d == null ? "" : d) {
            case "intense": case "hard": case "high": return 0xFFFF5A5A;
            case "normal": return 0xFF46E37A;
            case "recovery": return 0xFF3FB8FF;
            default: return 0xFF7A8099;
        }
    }

    private static String presetSel;

    /** Pilihan preset rencana: Persiapan seimbang / Rotasi pemulihan / Fokus pengembangan + Pakai / Pulihkan yang terakhir. */
    private View planPresets(final JSONObject plan, final JSONArray days, int roster, int injured, int tired) {
        final String suggested = TrainingPresets.suggest(roster, injured, tired);
        if (presetSel == null) presetSel = suggested;
        final String sel = presetSel;
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout cards = new LinearLayout(a);
        for (final String id : TrainingPresets.IDS) {
            boolean on = id.equals(sel);
            LinearLayout c = new LinearLayout(a);
            c.setOrientation(LinearLayout.VERTICAL);
            c.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
            c.setBackground(ui.ripple(rect(ui, on ? CARD_HI : panel2A(0.9f), 4, on ? 0 : LINE), 4));
            c.setContentDescription("kx-preset:" + id);
            LinearLayout head = new LinearLayout(a);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.addView(label(a, TrainingPresets.title(id), 13.5f, on ? INK : TXT, true), new LinearLayout.LayoutParams(0, -2, 1f));
            if (id.equals(suggested)) head.addView(label(a, "Saran", 10, on ? INK : GRN, true));
            c.addView(head);
            c.addView(label(a, TrainingPresets.desc(id), 11, on ? KxUi.mix(INK, 0xFFFFFFFF, 0.4f) : MUT, false), margins(0, 3, 0, 0));
            c.setOnClickListener(v -> { presetSel = id; act.refresh(); });
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, -2, 1f);
            if (cards.getChildCount() > 0) l.leftMargin = ui.dp(6);
            cards.addView(c, l);
        }
        box.addView(cards);
        LinearLayout acts = new LinearLayout(a);
        acts.setGravity(Gravity.CENTER_VERTICAL);
        TextView use = blueButton(a, ui, "Pakai " + TrainingPresets.title(sel), true);
        use.setOnClickListener(v -> {
            if (repo.readOnlyReason() != null) { act.toast(repo.readOnlyReason()); return; }
            try {
                String[] nd = TrainingPresets.days(sel);
                plan.put("prev_days", new JSONArray(days.toString()));
                for (int i = 0; i < 5; i++) days.put(i, nd[i]);
                plan.put("auto", false);
                KxTraining.commit(repo);
                act.toast("Rencana dipakai: " + TrainingPresets.title(sel));
                act.refresh();
            } catch (JSONException e) { act.toast(GameLabels.msg(e)); }
        });
        acts.addView(use, new LinearLayout.LayoutParams(-2, ui.dp(36)));
        final JSONArray prev = plan.optJSONArray("prev_days");
        if (prev != null && prev.length() >= 5) {
            TextView back = blueButton(a, ui, "Pulihkan yang terakhir", false);
            back.setOnClickListener(v -> {
                if (repo.readOnlyReason() != null) { act.toast(repo.readOnlyReason()); return; }
                try {
                    JSONArray cur = new JSONArray(days.toString());
                    for (int i = 0; i < 5; i++) days.put(i, prev.optString(i, "normal"));
                    plan.put("prev_days", cur);
                    plan.put("auto", false);
                    KxTraining.commit(repo);
                    act.refresh();
                } catch (JSONException e) { act.toast(GameLabels.msg(e)); }
            });
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, ui.dp(36));
            bl.leftMargin = ui.dp(8);
            acts.addView(back, bl);
        }
        box.addView(acts, margins(0, 8, 0, 0));
        box.addView(label(a, "Saran dihitung KeeyX dari jumlah pemain lelah/cedera; isi preset adalah rancangan KeeyX, bukan data game.", 10.5f, MUT, false), margins(0, 6, 0, 0));
        return box;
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
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ui.dp(34), ui.dp(Math.max(1, h)));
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
        p.addView(planPresets(plan, days, roster, injured, tired), margins(0, 0, 0, 12));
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
        fr.setOrientation(LinearLayout.HORIZONTAL);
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
            LinearLayout.LayoutParams l =new LinearLayout.LayoutParams(0, -2, 1f);
            if (fr.getChildCount() > 0) { l.leftMargin = ui.dp(6); }
            fr.addView(c, l);
        }
        p.addView(fr);
        TextView note = new TextView(a);
        note.setText(Lang.t("Latihan dihitung tiap pekan dimainkan. Muatan berat mempercepat latihan individu."));
        note.setTextColor(MUT);
        note.setTextSize(11.5f);
        p.addView(note, margins(0, 10, 0, 0));
    }

    void pickTraining(String card, String name, JSONObject pl, JSONObject ind) {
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

    // ------------------------------------------------------------------ Jadwal

    /** Usable landscape viewport after the shared 360dp breakpoint. */
    private boolean land() {
        return useLandscapeColumns();
    }

    private View schedule() throws JSONException {
        LinearLayout p = pageBox();
        p.addView(title("Jadwal"));
        JSONObject st = sd.myState();
        long me = sd.myTeam();
        if (st == null) { p.addView(emptyPanel("Jadwal liga belum ada di save")); return scroll(p); }
        List<SeasonData.Match> all = sd.teamMatches(st, me);
        int n = Math.max(1, sd.totalRounds(st));
        int cur = sd.currentRound(st);
        p.addView(subTabs(JAD_SEGS, jadSeg, t -> { jadSeg = t; act.refresh(); }), margins(0, 0, 0, 10));
        if ("Hasil".equals(jadSeg)) return hasil(p, st, me, all);
        if ("Laporan".equals(jadSeg)) return new KxMlReport(this, a, ui, repo, sd, act).page(p, me, all);
        p.addView(agendaSummary(all, cur, n), margins(0, 0, 0, 10));
        SeasonData.Match sel = null;
        for (SeasonData.Match m : all) if (m.round == selRound) sel = m;
        if (sel == null) for (SeasonData.Match m : all) if (m.round >= cur) { sel = m; break; }
        if (sel == null && !all.isEmpty()) sel = all.get(all.size() - 1);

        LinearLayout months = new LinearLayout(a);
        months.setOrientation(LinearLayout.VERTICAL);
        int cols =4;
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
                line.setBackgroundColor(mo == monthOfRound(cur, n) ? BLUE_HI : LINE);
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
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, ui.dp(70), 1f);
            if (inRow > 0) tl.leftMargin = ui.dp(6);
            row.addView(fixtureTile(m, me, sel != null && m.round == sel.round, m.round == cur), tl);
            inRow++;
        }
        if (row != null) padRow(row, inRow, cols);

        View panel = sel == null ? emptyPanel("Tidak ada laga") : matchPanel(sel, me);
        boolean calendarSidePanel = MusicPanelLayoutPolicy.useScheduleSidePanel(
                availableContentWidthPx(), availableContentHeightPx(),
                a.getResources().getDisplayMetrics().density);
        if (calendarSidePanel) {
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


    private static final String[] JAD_SEGS = {"Hasil", "Kalender", "Laporan"};
    private static String jadSeg = "Hasil";
    private static int hasilRound = -1;

    /** Hasil: daftar pekan yang sudah dimainkan (kiri) dan seluruh skor liga di pekan itu (kanan). */
    private View hasil(LinearLayout p, JSONObject st, long me, List<SeasonData.Match> mine) {
        List<SeasonData.Match> played = new ArrayList<>();
        for (SeasonData.Match m : mine) if (m.played()) played.add(m);
        if (played.isEmpty()) { p.addView(emptyPanel("Belum ada pertandingan yang dimainkan")); return scroll(p); }
        java.util.Collections.sort(played, (x, y) -> y.round - x.round);
        boolean found = false;
        for (SeasonData.Match m : played) if (m.round == hasilRound) found = true;
        if (!found) hasilRound = played.get(0).round;

        LinearLayout list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        for (SeasonData.Match m : played) {
            boolean on = m.round == hasilRound;
            char r = m.resultFor(me);
            LinearLayout it = new LinearLayout(a);
            it.setGravity(Gravity.CENTER_VERTICAL);
            it.setPadding(ui.dp(12), 0, ui.dp(10), 0);
            it.setBackground(ui.ripple(rect(ui, on ? KxUi.alpha(RED, 0.22f) : 0x00000000, 4, 0), 4));
            TextView t = label(a, "Pekan " + m.round, 13, on ? TXT : MUT, on);
            it.addView(t, new LinearLayout.LayoutParams(0, -2,1f));
            TextView bd = label(a, String.valueOf(r), 10.5f, 0xFF0B0F18, true);
            bd.setGravity(Gravity.CENTER);
            bd.setBackground(rect(ui, r == 'M' ? 0xFF3DDC97 : r == 'K' ? 0xFFFF5A6E : 0xFFE4B43A, 3, 0));
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ui.dp(20), ui.dp(18));
            bl.leftMargin = ui.dp(8);
            it.addView(bd, bl);
            it.setOnClickListener(v -> { hasilRound = m.round; act.refresh(); });
            list.addView(it, new LinearLayout.LayoutParams(-1, ui.dp(36)));
        }

        LinearLayout panel = new LinearLayout(a);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(rect(ui, panelA(0.92f), 4, LINE));
        TextView hd = label(a, "Pekan " + hasilRound + " · Semua liga", 12, MUT, true);
        hd.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(8));
        panel.addView(hd);
        for (SeasonData.Match m : sd.round(st, hasilRound)) {
            boolean mineRow = m.home == me || m.away == me;
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6));
            if (mineRow) row.setBackgroundColor(KxUi.alpha(RED, 0.22f));
            TextView hn = label(a, sd.clubName(m.home), 13, TXT, mineRow);
            hn.setGravity(Gravity.END);
            hn.setSingleLine(true);
            row.addView(hn, new LinearLayout.LayoutParams(0, -2, 1f));
            LinearLayout.LayoutParams c1 = new LinearLayout.LayoutParams(ui.dp(24), ui.dp(24));
            c1.leftMargin = ui.dp(8);
            row.addView(crest(m.home, 24), c1);
            TextView sc = label(a, m.played() ? m.hg + " - " + m.ag : "v", 15, TXT, true);
            sc.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ui.dp(64), -2);
            row.addView(sc, sl);
            LinearLayout.LayoutParams c2 = new LinearLayout.LayoutParams(ui.dp(24), ui.dp(24));
            c2.rightMargin = ui.dp(8);
            row.addView(crest(m.away, 24), c2);
            TextView an = label(a, sd.clubName(m.away), 13, TXT, mineRow);
            an.setSingleLine(true);
            row.addView(an, new LinearLayout.LayoutParams(0, -2, 1f));
            panel.addView(row);
        }
        boolean resultsSidePanel = MusicPanelLayoutPolicy.useResultsSidePanel(
                availableContentWidthPx(), availableContentHeightPx(),
                a.getResources().getDisplayMetrics().density);
        if (resultsSidePanel) {
        LinearLayout r = new LinearLayout(a);
        ScrollView ls = new ScrollView(a);
        ls.setVerticalScrollBarEnabled(false);
        ls.addView(list);
        r.addView(ls, new LinearLayout.LayoutParams(ui.dp(150), -1));
        ScrollView ps = new ScrollView(a);
        ps.addView(panel);
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(0, -1, 1f);
        pl.leftMargin = ui.dp(12);
        r.addView(ps, pl);
        p.addView(r, new LinearLayout.LayoutParams(-1, 0, 1f));
        return p;
        }
        // Portrait: daftar pekan memakai lebar halaman penuh; tidak perlu scroll horizontal.
        p.addView(list, margins(0, 0, 0, 10));
        p.addView(panel);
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

    private static final int FORM_M = 0xFF3DDC97, FORM_S = 0xFFE4B43A, FORM_K = 0xFFFF5A6E;

    private int zoneColorOf(long comp, int pos, int teams) {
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

    /** Kotak performa: lima laga terakhir (lama → baru), M hijau, S kuning, K merah. */
    private View formBoxes(String form, int sizeDp) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        String f = form == null ? "" : form.length() > 5 ? form.substring(form.length() - 5) : form;
        for (int i = 0; i < f.length(); i++) {
            char c = f.charAt(i);
            TextView b = label(a, String.valueOf(c), sizeDp >= 16 ? 10.5f : 8.5f, 0xFF0B0F18, true);
            b.setGravity(Gravity.CENTER);
            b.setIncludeFontPadding(false);
            b.setBackground(rect(ui, c == 'M' ? FORM_M : c == 'K' ? FORM_K : FORM_S, 2, 0));
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(ui.dp(sizeDp), ui.dp(sizeDp));
            if (i > 0) l.leftMargin = ui.dp(3);
            r.addView(b, l);
        }
        return r;
    }

    private TextView cell(String s, int widthDp, boolean bold, int color) {
        TextView t = label(a, s, 12.5f, color, bold);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(widthDp), -2));
        return t;
    }

    private View table() throws JSONException {
        LinearLayout p = pageBox();
        p.addView(title("Klasemen"));
        JSONObject st = sd.myState();
        if (st == null) { p.addView(emptyPanel("Data liga belum ada di save")); return scroll(p); }
        long me = sd.myTeam();
        long comp = sd.competition();
        List<SeasonData.Row> rows = sd.standings(st, comp);

        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(rect(ui, panelA(0.92f), 4, LINE));
        TextView lg = label(a, sd.myLeagueName() + "  ·  Musim " + sd.season(), 12, MUT, true);
        lg.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(4));
        box.addView(lg);

        // header
        LinearLayout hd = new LinearLayout(a);
        hd.setGravity(Gravity.CENTER_VERTICAL);
        hd.setPadding(ui.dp(14), ui.dp(6), ui.dp(8), ui.dp(6));
        hd.addView(cell("#",30, true, MUT));
        TextView ht = label(a, "Tim", 11.5f, MUT, true);
        hd.addView(ht, new LinearLayout.LayoutParams(0, -2, 1f));
        hd.addView(cell("Main",44, true, MUT));
        hd.addView(cell("M", 34, true, MUT)); hd.addView(cell("S", 34, true, MUT)); hd.addView(cell("K", 34, true, MUT)); hd.addView(cell("GM:GK", 64, true, MUT));
        hd.addView(cell("SG",44, true, MUT));
        hd.addView(cell("Poin",48, true, MUT));
        TextView hp = label(a, "Performa", 11.5f, MUT, true);
        hp.setPadding(ui.dp(12), 0, 0, 0);
        hd.addView(hp, new LinearLayout.LayoutParams(ui.dp(130), -2));
        box.addView(hd);
        // The table and its fixed 250dp matchday panel need a genuinely wide viewport.
        // Narrow landscapes keep the table scrollable and place the matchday panel below.
        boolean sidePanel = MusicPanelLayoutPolicy.useStandingsSidePanel(
                availableContentWidthPx(), availableContentHeightPx(),
                a.getResources().getDisplayMetrics().density);
        if (!sidePanel) box.setMinimumWidth(ui.dp(590));

        int i = 0;
        for (SeasonData.Row r : rows) {
            i++;
            boolean mine = r.id == me;
            int zone = zoneColorOf(comp, i, rows.size());
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, 0, ui.dp(8), 0);
            if (mine) row.setBackgroundColor(KxUi.alpha(RED, 0.22f));
            else if (zone != 0) row.setBackgroundColor(KxUi.alpha(zone, 0.08f));
            View bar = new View(a);
            bar.setBackgroundColor(zone != 0 ? zone : 0x00000000);
            row.addView(bar, new LinearLayout.LayoutParams(ui.dp(3), -1));
            LinearLayout.LayoutParams rk = new LinearLayout.LayoutParams(ui.dp(27), -2);
            rk.leftMargin = ui.dp(8);
            TextView rn = label(a, String.valueOf(i), 12.5f, zone != 0 ? zone : MUT, true);
            rn.setGravity(Gravity.CENTER);
            row.addView(rn, rk);
            LinearLayout tm = new LinearLayout(a);
            tm.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ui.dp(24), ui.dp(24));
            cl.rightMargin = ui.dp(8);
            tm.addView(crest(r.id,24), cl);
            TextView nm = label(a, sd.clubName(r.id), 13, TXT, mine);
            nm.setSingleLine(true);
            nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tm.addView(nm, new LinearLayout.LayoutParams(0, -2, 1f));
            row.addView(tm, new LinearLayout.LayoutParams(0, -2, 1f));
            row.addView(cell(String.valueOf(r.p),44, false, TXT));
            row.addView(cell(String.valueOf(r.w), 34, false, TXT));
            row.addView(cell(String.valueOf(r.d), 34, false, TXT));
            row.addView(cell(String.valueOf(r.l), 34, false, TXT));
            row.addView(cell(r.gf + ":" + r.ga, 64, false, TXT));
            row.addView(cell(KxUi.signed(r.gd()),44, false, TXT));
            row.addView(cell(String.valueOf(r.pts),48, true, TXT));
            LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(ui.dp(130), -2);
            fl.leftMargin = ui.dp(12);
            row.addView(formBoxes(r.form,18), fl);
            box.addView(row, new LinearLayout.LayoutParams(-1, ui.dp(42)));
        }
        box.addView(tableLegend(comp), margins(12, 8, 12, 10));

        View mineP = jadwalku(st, me);
        if (!sidePanel) {
            HorizontalScrollView standingsScroll = new HorizontalScrollView(a);
            standingsScroll.setHorizontalScrollBarEnabled(false);
            standingsScroll.setFillViewport(false);
            standingsScroll.addView(box, new FrameLayout.LayoutParams(-2, -2));
            p.addView(standingsScroll);
            p.addView(mineP, margins(0, 10, 0, 0));
        } else {
            LinearLayout r = new LinearLayout(a);
            r.setGravity(Gravity.TOP);
            r.addView(box, new LinearLayout.LayoutParams(0, -2, 1f));
            LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(ui.dp(250), -2);
            pl.leftMargin = ui.dp(12);
            r.addView(mineP, pl);
            p.addView(r);
        }
        return scroll(p);
    }

    private View tableLegend(long comp) {
        LinearLayout l = new LinearLayout(a);
        l.setGravity(Gravity.CENTER_VERTICAL);
        boolean top = comp == 113 || comp == 119 || comp == 116 || comp == 122 || comp == 900307;
        String[] names = top ? new String[]{"Liga Champions", "Liga Europa", "Degradasi"} : new String[]{"Promosi", "Degradasi"};
        int[] cols = top ? new int[]{KxUi.BLUE, 0xFFFF9F43, KxUi.RED} : new int[]{KxUi.GREEN, KxUi.RED};
        for (int k = 0; k < names.length; k++) {
            View sw = new View(a);
            sw.setBackgroundColor(cols[k]);
            l.addView(sw, new LinearLayout.LayoutParams(ui.dp(10), ui.dp(10)));
            TextView t = label(a, names[k], 11, MUT, false);
            t.setPadding(ui.dp(6), 0, ui.dp(14), 0);
            l.addView(t);
        }
        return l;
    }

    /** Panel Jadwalku: laga klub Anda di sekitar pekan berjalan. */
    private View jadwalku(JSONObject st, long me) {
        LinearLayout panel = new LinearLayout(a);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(rect(ui, panelA(0.92f), 4, LINE));
        int cur = sd.currentRound(st);
        LinearLayout hd = new LinearLayout(a);
        hd.setGravity(Gravity.CENTER_VERTICAL);
        hd.setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(8));
        View bar = new View(a);
        bar.setBackgroundColor(RED);
        hd.addView(bar, new LinearLayout.LayoutParams(ui.dp(3), ui.dp(14)));
        TextView h = label(a, "Jadwalku", 13, TXT, true);
        h.setPadding(ui.dp(8), 0, 0, 0);
        hd.addView(h, new LinearLayout.LayoutParams(0, -2, 1f));
        hd.addView(label(a, "Pekan " + cur + " / " + sd.totalRounds(st), 12, MUT, false));
        panel.addView(hd);
        for (SeasonData.Match m : sd.teamMatches(st, me)) {
            if (m.round < cur - 4 || m.round > cur + 3) continue;
            boolean now = m.round == cur;
            long opp = m.home == me ? m.away : m.home;
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(ui.dp(12), 0, ui.dp(12), 0);
            if (now) row.setBackgroundColor(KxUi.alpha(RED, 0.22f));
            TextView rd = label(a, "Pekan " + m.round, 12.5f, now ? TXT : MUT, now);
            row.addView(rd, new LinearLayout.LayoutParams(ui.dp(62), -2));
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ui.dp(22), ui.dp(22));
            cl.rightMargin = ui.dp(8);
            row.addView(crest(opp, 22), cl);
            TextView nm = label(a, sd.clubName(opp), 13, TXT, now);
            nm.setSingleLine(true);
            nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
            row.addView(nm, new LinearLayout.LayoutParams(0, -2, 1f));
            if (m.played()) {
                char res = m.resultFor(me);
                int my = m.home == me ? m.hg : m.ag, ot = m.home == me ? m.ag : m.hg;
                TextView sc = label(a, my + ":" + ot, 13, res == 'M' ? FORM_M : res == 'K' ? FORM_K : FORM_S, true);
                sc.setGravity(Gravity.END);
                row.addView(sc);
            } else {
                TextView ha = label(a, m.home == me ? "K" : "T", 11, TXT, true);
                ha.setGravity(Gravity.CENTER);
                ha.setBackground(rect(ui, 0x00000000, 4, LINE));
                row.addView(ha, new LinearLayout.LayoutParams(ui.dp(26), ui.dp(22)));
            }
            panel.addView(row, new LinearLayout.LayoutParams(-1, ui.dp(40)));
        }
        return panel;
    }

    // ------------------------------------------------------------------ Liga (pilih divisi)

    private static long ligaSel = -1;
    private static int ligaRound = -1;
    private static String ligaStat = "Pencetak gol";
    private static final long[] DIV_TOP = {113, 119, 116, 900307, 122};

    private static boolean isTopDivision(long comp) {
        for (long t : DIV_TOP) if (t == comp) return true;
        return false;
    }

    private View liga() throws JSONException {
        LinearLayout p = pageBox();
        p.addView(title("Liga"));
        List<Long> leagues = sd.availableLeagues();
        if (leagues.isEmpty()) { p.addView(emptyPanel("Data liga belum ada di save")); return scroll(p); }
        if (!leagues.contains(ligaSel)) { ligaSel = leagues.contains(sd.competition()) ? sd.competition() : leagues.get(0); ligaRound = -1; }
        final JSONObject st = sd.otherState(ligaSel);

        // pemilih divisi
        LinearLayout strip = new LinearLayout(a);
        strip.setGravity(Gravity.CENTER_VERTICAL);
        for (int grp = 0; grp < 2; grp++) {
            boolean top = grp == 0;
            boolean any = false;
            for (long id : leagues) if (isTopDivision(id) == top) any = true;
            if (!any) continue;
            TextView gl = label(a, top ? "Divisi teratas" : "Divisi kedua", 11.5f, MUT, true);
            gl.setPadding(ui.dp(4), 0, ui.dp(10), 0);
            strip.addView(gl);
            for (long id : leagues) {
                if (isTopDivision(id) != top) continue;
                boolean on = id == ligaSel;
                JSONObject ls = sd.otherState(id);
                LinearLayout card = new LinearLayout(a);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setGravity(Gravity.CENTER_VERTICAL);
                card.setPadding(ui.dp(12), ui.dp(4), ui.dp(14), ui.dp(4));
                card.setBackground(ui.ripple(rect(ui, on ? KxUi.alpha(RED, 0.18f) : panelA(0.7f), 4, on ? RED : LINE), 4));
                card.addView(label(a, SeasonData.leagueName(id), 13, TXT, true));
                int tr = sd.totalRounds(ls);
                card.addView(label(a, "Pekan " + sd.currentRound(ls) + (tr > 0 ? " / " + tr : ""), 11, MUT, false));
                card.setOnClickListener(v -> { ligaSel = id; ligaRound = -1; act.refresh(); });
                LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, ui.dp(50));
                cl.rightMargin = ui.dp(8);
                strip.addView(card, cl);
            }
            View gap = new View(a);
            strip.addView(gap, new LinearLayout.LayoutParams(ui.dp(8), 1));
        }
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(strip);
        p.addView(hs, margins(0, 0, 0, 10));

        long me = sd.myTeam();
        List<SeasonData.Row> rows = sd.standings(st, ligaSel);
        int total = sd.totalRounds(st);
        if (ligaRound < 1 || (total > 0 && ligaRound > total)) {
            int last = 0;
            for (int r : SeasonData.playedRounds(st).keySet()) last = Math.max(last, r);
            ligaRound = last > 0 ? last : sd.currentRound(st);
        }
        View left = ligaStandings(rows, ligaSel, me);
        View mid = ligaRoundPanel(st, me, total);
        View right = ligaStatsPanel();
        LinearLayout r = new LinearLayout(a);
        r.setBaselineAligned(false);
        r.addView(left, new LinearLayout.LayoutParams(0, -2, 1.15f));
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(0, -2, 1f);
        ml.leftMargin = ui.dp(12);
        r.addView(mid, ml);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(0, -2, 0.85f);
        rl.leftMargin = ui.dp(12);
        r.addView(right, rl);
        r.setGravity(Gravity.TOP);
        p.addView(r);
        return scroll(p);
    }

    private View panelHead(String title, String right) {
        return ui.header(title, right);
    }

    private LinearLayout panelBox() {
        return ui.panel();
    }

    private View ligaStandings(List<SeasonData.Row> rows, long comp, long me) {
        LinearLayout box = panelBox();
        box.addView(panelHead("Klasemen " + SeasonData.leagueName(comp), "Musim " + sd.season()));
        LinearLayout hd = new LinearLayout(a);
        hd.setGravity(Gravity.CENTER_VERTICAL);
        hd.setPadding(ui.dp(11), ui.dp(4), ui.dp(8), ui.dp(6));
        hd.addView(cell("#", 24, true, MUT));
        hd.addView(label(a, "Tim", 11.5f, MUT, true), new LinearLayout.LayoutParams(0, -2, 1f));
        hd.addView(cell("Main", 36, true, MUT));
        hd.addView(cell("M", 28, true, MUT)); hd.addView(cell("S", 28, true, MUT)); hd.addView(cell("K", 28, true, MUT));
        hd.addView(cell("SG", 38, true, MUT));
        hd.addView(cell("Poin", 38, true, MUT));
        box.addView(hd);
        int i = 0;
        for (SeasonData.Row r : rows) {
            i++;
            boolean mine = r.id == me;
            int zone = zoneColorOf(comp, i, rows.size());
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, 0, ui.dp(8), 0);
            if (mine) row.setBackgroundColor(KxUi.alpha(RED, 0.22f));
            else if (zone != 0) row.setBackgroundColor(KxUi.alpha(zone, 0.08f));
            View bar = new View(a);
            bar.setBackgroundColor(zone != 0 ? zone : 0x00000000);
            row.addView(bar, new LinearLayout.LayoutParams(ui.dp(3), -1));
            LinearLayout.LayoutParams rk = new LinearLayout.LayoutParams(ui.dp(21), -2);
            rk.leftMargin = ui.dp(4);
            TextView rn = label(a, String.valueOf(i), 12.5f, zone != 0 ? zone : MUT, true);
            rn.setGravity(Gravity.CENTER);
            row.addView(rn, rk);
            LinearLayout tm = new LinearLayout(a);
            tm.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ui.dp(20), ui.dp(20));
            cl.rightMargin = ui.dp(8);
            tm.addView(crest(r.id, 20), cl);
            TextView nm = label(a, sd.clubName(r.id), 12.5f, TXT, mine);
            nm.setSingleLine(true);
            nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tm.addView(nm, new LinearLayout.LayoutParams(0, -2, 1f));
            row.addView(tm, new LinearLayout.LayoutParams(0, -2, 1f));
            row.addView(cell(String.valueOf(r.p), 36, false, TXT));
            row.addView(cell(String.valueOf(r.w), 28, false, TXT));
            row.addView(cell(String.valueOf(r.d), 28, false, TXT));
            row.addView(cell(String.valueOf(r.l), 28, false, TXT));
            row.addView(cell(KxUi.signed(r.gd()), 38, false, TXT));
            row.addView(cell(String.valueOf(r.pts), 38, true, TXT));
            box.addView(row, new LinearLayout.LayoutParams(-1, ui.dp(36)));
        }
        if (rows.isEmpty()) box.addView(note2("Belum ada klub di divisi ini"));
        box.addView(tableLegend(comp), margins(12, 8, 12, 10));
        return box;
    }

    private TextView note2(String s) {
        TextView t = label(a, s, 12.5f, MUT, false);
        t.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(12));
        return t;
    }

    private View ligaRoundPanel(JSONObject st, long me, int total) {
        LinearLayout panel = panelBox();
        LinearLayout nav = new LinearLayout(a);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        nav.setPadding(ui.dp(10), ui.dp(10), ui.dp(12), ui.dp(8));
        TextView prev = label(a, "‹", 18, TXT, true);
        prev.setGravity(Gravity.CENTER);
        prev.setBackground(ui.ripple(rect(ui, panelA(0.6f), 4, LINE), 4));
        prev.setEnabled(ligaRound > 1);
        prev.setAlpha(ligaRound > 1 ? 1f : 0.35f);
        prev.setOnClickListener(v -> { if (ligaRound > 1) { ligaRound--; act.refresh(); } });
        nav.addView(prev, new LinearLayout.LayoutParams(ui.dp(34), ui.dp(34)));
        TextView t = label(a, "Pekan " + ligaRound, 15, TXT, true);
        t.setGravity(Gravity.CENTER);
        nav.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView next = label(a, "›", 18, TXT, true);
        next.setGravity(Gravity.CENTER);
        next.setBackground(ui.ripple(rect(ui, panelA(0.6f), 4, LINE), 4));
        boolean canNext = total > 0 && ligaRound < total;
        next.setAlpha(canNext ? 1f : 0.35f);
        next.setOnClickListener(v -> { if (total > 0 && ligaRound < total) { ligaRound++; act.refresh(); } });
        nav.addView(next, new LinearLayout.LayoutParams(ui.dp(34), ui.dp(34)));
        panel.addView(nav);
        List<SeasonData.Match> ms = sd.round(st, ligaRound);
        if (ms.isEmpty()) panel.addView(note2("Tidak ada laga di pekan ini"));
        for (SeasonData.Match m : ms) {
            boolean mineRow = m.home == me || m.away == me;
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(6));
            if (mineRow) row.setBackgroundColor(KxUi.alpha(RED, 0.22f));
            TextView hn = label(a, sd.clubName(m.home), 12.5f, TXT, mineRow);
            hn.setGravity(Gravity.END);
            hn.setSingleLine(true);
            hn.setEllipsize(android.text.TextUtils.TruncateAt.END);
            row.addView(hn, new LinearLayout.LayoutParams(0, -2, 1f));
            LinearLayout.LayoutParams c1 = new LinearLayout.LayoutParams(ui.dp(22), ui.dp(22));
            c1.leftMargin = ui.dp(6);
            row.addView(crest(m.home, 22), c1);
            TextView sc = label(a, m.played() ? m.hg + " - " + m.ag : "v", 14, TXT, true);
            sc.setGravity(Gravity.CENTER);
            row.addView(sc, new LinearLayout.LayoutParams(ui.dp(52), -2));
            LinearLayout.LayoutParams c2 = new LinearLayout.LayoutParams(ui.dp(22), ui.dp(22));
            c2.rightMargin = ui.dp(6);
            row.addView(crest(m.away, 22), c2);
            TextView an = label(a, sd.clubName(m.away), 12.5f, TXT, mineRow);
            an.setSingleLine(true);
            an.setEllipsize(android.text.TextUtils.TruncateAt.END);
            row.addView(an, new LinearLayout.LayoutParams(0, -2, 1f));
            panel.addView(row);
        }
        View pad = new View(a);
        panel.addView(pad, new LinearLayout.LayoutParams(1, ui.dp(8)));
        return panel;
    }

    /** Pencetak gol / assist: datanya hanya ada untuk liga klub Anda sendiri di save. */
    private View ligaStatsPanel() {
        LinearLayout panel = panelBox();
        panel.addView(panelHead(ligaStat, null));
        if (ligaSel != sd.competition()) {
            panel.addView(note2("Statistik pemain hanya tersedia untuk liga klub Anda (" + sd.myLeagueName() + ")."));
            return panel;
        }
        LinearLayout tabs = new LinearLayout(a);
        tabs.setPadding(ui.dp(10), 0, ui.dp(10), ui.dp(8));
        for (String s : new String[]{"Pencetak gol", "Assist"}) {
            boolean on = s.equals(ligaStat);
            TextView b = label(a, s, 12, TXT, true);
            b.setGravity(Gravity.CENTER);
            b.setPadding(ui.dp(12), 0, ui.dp(12), 0);
            b.setBackground(ui.ripple(rect(ui, on ? KxUi.alpha(RED, 0.22f) : 0x00000000, 3, on ? RED : LINE), 3));
            b.setOnClickListener(v -> { ligaStat = s; act.refresh(); });
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, ui.dp(30));
            l.rightMargin = ui.dp(6);
            tabs.addView(b, l);
        }
        panel.addView(tabs);
        boolean assists = "Assist".equals(ligaStat);
        List<SeasonData.Scorer> list;
        try { list = sd.scorers(assists, 10); } catch (JSONException e) { list = new ArrayList<>(); }
        if (list.isEmpty()) panel.addView(note2("Belum ada data"));
        int n = 0;
        for (SeasonData.Scorer s : list) {
            n++;
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(ui.dp(10), 0, ui.dp(12), 0);
            if (s.mine) row.setBackgroundColor(KxUi.alpha(RED, 0.22f));
            TextView rn = label(a, String.valueOf(n), 12, n <= 3 ? YEL : MUT, true);
            rn.setGravity(Gravity.CENTER);
            row.addView(rn, new LinearLayout.LayoutParams(ui.dp(22), -2));
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ui.dp(20), ui.dp(20));
            cl.rightMargin = ui.dp(8);
            row.addView(crest(s.team, 20), cl);
            LinearLayout nm = new LinearLayout(a);
            nm.setOrientation(LinearLayout.VERTICAL);
            TextView pn = label(a, s.name, 12.5f, TXT, true);
            pn.setSingleLine(true);
            pn.setEllipsize(android.text.TextUtils.TruncateAt.END);
            nm.addView(pn);
            nm.addView(label(a, sd.clubName(s.team), 10.5f, MUT, false));
            row.addView(nm, new LinearLayout.LayoutParams(0, -2, 1f));
            row.addView(label(a, String.valueOf(assists ? s.assists : s.goals), 16, TXT, true));
            panel.addView(row, new LinearLayout.LayoutParams(-1, ui.dp(44)));
        }
        View pad = new View(a);
        panel.addView(pad, new LinearLayout.LayoutParams(1, ui.dp(8)));
        return panel;
    }

    // ------------------------------------------------------------------ Skuad

    private static String squadMode = "Skuad";

    /** Pengalih Skuad | Kedalaman di atas halaman Skuad (di referensi berada di bilah atas). */
    private View squadModeBar() {
        LinearLayout seg = new LinearLayout(a);
        seg.setGravity(Gravity.CENTER_VERTICAL);
        for (final String m : new String[]{"Skuad", "Kedalaman", "Lawan"}) {
            boolean on = m.equals(squadMode);
            TextView b = label(a, m, 12.5f, on ? INK : TXT, true);
            b.setGravity(Gravity.CENTER);
            b.setPadding(ui.dp(16), 0, ui.dp(16), 0);
            b.setBackground(ui.ripple(rect(ui, on ? CARD_HI : panelA(0.6f), 3, on ? 0 : LINE), 3));
            b.setContentDescription("kx-squadmode:" + m);
            b.setOnClickListener(v -> { squadMode = m; act.refresh(); });
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, ui.dp(32));
            l.rightMargin = ui.dp(6);
            seg.addView(b, l);
        }
        return seg;
    }

    /** Bagan kedalaman: per posisi, pemain yang bisa memainkannya (alami dulu, lalu bisa dimainkan), urut OVR. */
    private View depthView() throws JSONException {
        NativeCareerRepository.SquadView sv = repo.squad();
        Map<String, Integer> slotOf = new HashMap<>();
        for (int k = 0; k < sv.list.length(); k++) {
            String c = sv.cardOf(k);
            if (c != null) slotOf.put(c, sv.slotOf(k));
        }
        List<SquadDepth.Entry> es = new ArrayList<>();
        for (int i = 0; i < repo.playerCount(); i++) {
            String c = repo.cardAt(i);
            JSONObject pl = repo.playerView(i);
            int[] fit = new int[GameData.POS.length];
            for (int q = 0; q < fit.length; q++) fit[q] = NativeCareerRepository.positionFit(pl, GameData.POS[q]);
            Integer sl = slotOf.get(c);
            es.add(new SquadDepth.Entry(c, repo.displayName(i), pl.optInt("_overall", 0), sl == null ? 255 : sl, fit));
        }
        Map<String, SquadDepth.Line> lines = SquadDepth.build(es);
        List<String> thin = SquadDepth.thinPositions(lines);

        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView note = new TextView(a);
        note.setTextColor(MUT);
        note.setTextSize(11.5f);
        note.setText(Lang.t("Urutan: posisi alami dulu, lalu pemain yang bisa memainkannya; sama-sama diurut OVR. OVR ditampilkan apa adanya, tanpa penalti posisi.")
                + (thin.isEmpty() ? "" : "\n" + Lang.t("Kurang dari 2 pemain alami: ") + android.text.TextUtils.join(", ", thin)));
        col.addView(note, margins(0, 0, 0, 8));
        for (String[] g : SquadDepth.GROUPS) {
            col.addView(label(a, g[0], 13, TXT, true), margins(0, 8, 0, 4));
            LinearLayout rowBox = new LinearLayout(a);
            rowBox.setOrientation(LinearLayout.VERTICAL);
            for (int k = 1; k < g.length; k++) {
                SquadDepth.Line ln = lines.get(g[k]);
                LinearLayout line = new LinearLayout(a);
                line.setGravity(Gravity.CENTER_VERTICAL);
                line.setPadding(ui.dp(8), ui.dp(5), ui.dp(8), ui.dp(5));
                line.setBackground(rect(ui, panelA(0.9f), 4, ln.thin() ? RED : LINE));
                line.addView(ui.posChip(ln.pos), new LinearLayout.LayoutParams(ui.dp(48), -2));
                LinearLayout chips = new LinearLayout(a);
                chips.setGravity(Gravity.CENTER_VERTICAL);
                List<SquadDepth.Entry> all = ln.all();
                int shown = 0;
                for (SquadDepth.Entry e : all) {
                    if (shown >= 8) break;
                    boolean nat = ln.natural.contains(e);
                    TextView t = label(a, KxUi.shortName(e.name) + "  " + e.ovr, 11.5f, e.starter() ? INK : (nat ? TXT : MUT), e.starter());
                    t.setSingleLine(true);
                    t.setPadding(ui.dp(8), ui.dp(4), ui.dp(8), ui.dp(4));
                    t.setBackground(rect(ui, e.starter() ? CARD_HI : KxUi.alpha(TXT, nat ? 0.10f : 0.04f), 3, nat ? 0 : LINE));
                    t.setContentDescription("kx-depth:" + ln.pos + ":" + e.card);
                    LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
                    cl.rightMargin = ui.dp(5);
                    chips.addView(t, cl);
                    shown++;
                }
                if (all.isEmpty()) chips.addView(label(a, Lang.t("Tidak ada pemain"), 11.5f, RED, true));
                if (all.size() > shown) chips.addView(label(a, "+" + (all.size() - shown), 11.5f, MUT, true));
                HorizontalScrollView hs = new HorizontalScrollView(a);
                hs.setHorizontalScrollBarEnabled(false);
                hs.addView(chips);
                line.addView(hs, new LinearLayout.LayoutParams(0, -2, 1f));
                rowBox.addView(line, margins(0, 0, 0, 4));
            }
            col.addView(rowBox);
        }
        col.addView(label(a, Lang.t("Terang = starter. Samar = hanya bisa dimainkan (bukan posisi alami). Bingkai merah = kurang dari 2 pemain alami."), 10.5f, MUT, false), margins(0, 8, 0, 0));
        ScrollView sc = new ScrollView(a);
        sc.addView(col);
        return sc;
    }

    private View squad() throws JSONException {
        LinearLayout p = pageBox();
        p.addView(squadModeBar(), margins(0, 0, 0, 8));
        if ("Kedalaman".equals(squadMode)) {
            p.addView(depthView(), new LinearLayout.LayoutParams(-1, 0, 1f));
            return p;
        }
        if ("Lawan".equals(squadMode)) {
            p.addView(new KxMlLineupCompare(this, a, ui, repo, sd).view(),
                    new LinearLayout.LayoutParams(-1, 0, 1f));
            return p;
        }
        NativeCareerRepository.SquadView sv = repo.squad();
        Map<String, Integer> idxOf = new HashMap<>();
        for (int i = 0; i < repo.playerCount(); i++) idxOf.put(repo.cardAt(i), i);
        int[] kit = kit();
        Pct pitch = new Pct(a,1.0f);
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
                card = playerCard(c, repo.displayName(i), role, o, kit, c.equals(selCard),54);
                final String cc = c;
                card.setContentDescription("kx-player:" + cc);
                card.setOnClickListener(v -> tapSlot(slot, cc));
                enableSquadDrag(card, cc, pitch);
                final int ii = i;
                card.setOnLongClickListener(v -> { showDetail(ii); return true; });
            }
            pitch.add(card, left, bottom, ui.dp(54), ui.dp(72));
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
        int cols =2;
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

        // Side-by-side squad layout needs width for both the pitch and substitutes table.
        boolean squadSidePanel = MusicPanelLayoutPolicy.useSquadSidePanel(
                availableContentWidthPx(), availableContentHeightPx(),
                a.getResources().getDisplayMetrics().density);
        if (!squadSidePanel) {
            FrameLayout portraitPitch = new FrameLayout(a);
            pitch.fitHeight = false;
            portraitPitch.addView(pitch, new FrameLayout.LayoutParams(-1, -2));
            p.addView(portraitPitch, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout.LayoutParams sideLp = new LinearLayout.LayoutParams(-1, -2);
            sideLp.topMargin = ui.dp(8);
            p.addView(side, sideLp);
            LinearLayout reservePanel = new LinearLayout(a);
            reservePanel.setOrientation(LinearLayout.VERTICAL);
            reservePanel.setPadding(ui.dp(10), ui.dp(10), ui.dp(10), ui.dp(10));
            reservePanel.setBackground(rect(ui, panelA(0.9f), 6, LINE));
            reservePanel.addView(label(a, "Cadangan  " + bench.size(), 14, TXT, true), margins(0, 0, 0, 8));
            reservePanel.addView(subs);
            LinearLayout.LayoutParams reserveLp = new LinearLayout.LayoutParams(-1, -2);
            reserveLp.topMargin = ui.dp(8);
            p.addView(reservePanel, reserveLp);
            return p;
        }

        // lanskap: lapangan di kiri, tabel cadangan (Posisi · Pemain · OVR) di kanan
        LinearLayout r = new LinearLayout(a);
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(0, -1, 1.15f);
        FrameLayout pf = new FrameLayout(a);
        FrameLayout.LayoutParams pfl = new FrameLayout.LayoutParams(-2, -1);
        pfl.gravity = Gravity.CENTER_HORIZONTAL;
        pf.addView(pitch, pfl);
        pitch.fitHeight = true;
        TextView avg = label(a, "Rata-rata rating  " + (cnt == 0 ? "-" : String.valueOf(Math.round(sum / (float) cnt))), 12.5f, TXT, true);
        avg.setPadding(ui.dp(10), ui.dp(5), ui.dp(10), ui.dp(5));
        avg.setBackground(rect(ui, KxUi.alpha(BG_BOT, 0.75f), 3, LINE));
        FrameLayout.LayoutParams al = new FrameLayout.LayoutParams(-2, -2);
        al.gravity = Gravity.TOP | Gravity.START;
        al.setMargins(ui.dp(8), ui.dp(8), 0, 0);
        pf.addView(avg, al);
        r.addView(pf, pl);

        LinearLayout table = new LinearLayout(a);
        table.setOrientation(LinearLayout.VERTICAL);
        table.setBackground(rect(ui, panelA(0.9f), 6, LINE));
        table.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(8));
        LinearLayout hd = new LinearLayout(a);
        hd.setGravity(Gravity.CENTER_VERTICAL);
        TextView h1 = label(a, "Posisi", 10.5f, MUT, true);
        h1.setLetterSpacing(0.15f);
        hd.addView(h1, new LinearLayout.LayoutParams(ui.dp(56), -2));
        TextView h2 = label(a, "Pemain", 10.5f, MUT, true);
        h2.setLetterSpacing(0.15f);
        hd.addView(h2, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView h3 = label(a, "OVR", 10.5f, MUT, true);
        h3.setLetterSpacing(0.15f);
        h3.setGravity(Gravity.CENTER);
        hd.addView(h3, new LinearLayout.LayoutParams(ui.dp(52), -2));
        table.addView(hd, margins(0, 0, 0, 6));
        table.addView(label(a, "Cadangan  " + bench.size(), 13, TXT, true), margins(0, 2, 0, 6));
        LinearLayout rows = new LinearLayout(a);
        rows.setOrientation(LinearLayout.VERTICAL);
        for (int bi : bench) {
            final String c = repo.cardAt(bi);
            final int ii = bi;
            JSONObject pl2 = repo.playerView(bi);
            String pos = GameData.positionName(NativeCareerRepository.param(pl2, 0));
            LinearLayout row2 = new LinearLayout(a);
            row2.setGravity(Gravity.CENTER_VERTICAL);
            row2.setPadding(0, ui.dp(5), 0, ui.dp(5));
            row2.setBackground(c.equals(selCard) ? rect(ui, KxUi.alpha(BLUE_HI, 0.2f), 4, 0) : null);
            row2.setContentDescription("kx-player:" + c);
            TextView pc = ui.posChip(pos);
            row2.addView(pc, new LinearLayout.LayoutParams(ui.dp(48), -2));
            PlayerPhotoView face = new PlayerPhotoView(a);
            face.setPlayer(repo.displayName(bi), pos);
            face.setKit(kit[0], kit[1]);
            // Identitas provider harus dipasang sebelum ID kartu internal memulai pemuatan foto.
            face.setPesdbCard(pl2.optString("_pesdb_card_id", ""));
            face.setCard(c);
            LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(ui.dp(40), ui.dp(40));
            fl.leftMargin = ui.dp(4);
            fl.rightMargin = ui.dp(10);
            row2.addView(face, fl);
            TextView nm = label(a, repo.displayName(bi), 14, TXT, true);
            nm.setSingleLine(true);
            nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
            row2.addView(nm, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView ob = label(a, String.valueOf(ovr.get(bi)), 16, 0xFF15171F, true);
            ob.setGravity(Gravity.CENTER);
            ob.setBackground(rect(ui, KxUi.tierColor(ovr.get(bi)), 3, 0));
            row2.addView(ob, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(30)));
            row2.setOnClickListener(v -> tapBench(c));
            row2.setOnLongClickListener(v -> { showDetail(ii); return true; });
            enableSquadDrag(row2, c, pitch);
            rows.addView(row2, new LinearLayout.LayoutParams(-1, ui.dp(52)));
        }
        ScrollView rs = new ScrollView(a);
        rs.addView(rows);
        table.addView(rs, new LinearLayout.LayoutParams(-1, 0, 1f));
        TextView hint2 = new TextView(a);
        hint2.setText(Lang.t("Ketuk 2 pemain untuk tukar. Tahan = detail."));
        hint2.setTextColor(MUT);
        hint2.setTextSize(11);
        hint2.setPadding(0, ui.dp(6), 0, 0);
        table.addView(hint2);
        if (selCard != null && idxOf.containsKey(selCard)) {
            final int si2 = idxOf.get(selCard);
            TextView d2 = blueButton(a, ui, "Detail pemain", true);
            d2.setOnClickListener(v -> showDetail(si2));
            LinearLayout.LayoutParams dl2 = new LinearLayout.LayoutParams(-1, ui.dp(40));
            dl2.topMargin = ui.dp(8);
            table.addView(d2, dl2);
        }
        LinearLayout.LayoutParams tl2 = new LinearLayout.LayoutParams(0, -1, 1f);
        tl2.leftMargin = ui.dp(12);
        r.addView(table, tl2);
        p.addView(r, new LinearLayout.LayoutParams(-1, 0, 1f));
        return p;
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
        final float[] last = new float[2];
        final long[] downAt = new long[1];
        final boolean[] dragging = new boolean[1];
        final int slop = ViewConfiguration.get(a).getScaledTouchSlop();
        final float baseElevation = source.getElevation();
        final ViewGroup root = (ViewGroup) a.findViewById(android.R.id.content);
        final Runnable[] autoScroll = new Runnable[1];

        autoScroll[0] = new Runnable() {
            @Override public void run() {
                if (!dragging[0] || root == null) return;
                ScrollView scroll = findSquadScrollTarget(root, last[0], last[1]);
                if (scroll != null) {
                    Rect visible = new Rect();
                    if (scroll.getGlobalVisibleRect(visible)) {
                        int edge = ui.dp(64);
                        int amount = 0;
                        if (last[1] < visible.top + edge) amount = -Math.max(ui.dp(4), ui.dp(18));
                        else if (last[1] > visible.bottom - edge) amount = Math.max(ui.dp(4), ui.dp(18));
                        if (amount != 0 && scroll.canScrollVertically(amount > 0 ? 1 : -1)) {
                            scroll.scrollBy(0, amount);
                            keepSquadDragUnderFinger(source, last[0], last[1]);
                        }
                    }
                }
                source.postDelayed(this, 16);
            }
        };

        source.setOnTouchListener((v, ev) -> {
            final int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                down[0] = last[0] = ev.getRawX();
                down[1] = last[1] = ev.getRawY();
                origin[0] = v.getTranslationX();
                origin[1] = v.getTranslationY();
                downAt[0] = ev.getEventTime();
                dragging[0] = false;
                return true;
            }
            if (action == MotionEvent.ACTION_MOVE) {
                last[0] = ev.getRawX();
                last[1] = ev.getRawY();
                float dx = last[0] - down[0], dy = last[1] - down[1];
                if (sourceCard != null && !dragging[0] && Math.hypot(dx, dy) > slop * 1.25f) {
                    dragging[0] = true;
                    KxHaptics.tick(v);
                    v.animate().cancel();
                    v.setScaleX(1.06f);
                    v.setScaleY(1.06f);
                    v.setAlpha(0.35f);
                    v.setElevation(ui.dp(14));
                    keepSquadDragUnderFinger(v, last[0], last[1]);
                    v.removeCallbacks(autoScroll[0]);
                    v.postDelayed(autoScroll[0], 16);
                }
                if (dragging[0]) keepSquadDragUnderFinger(v, last[0], last[1]);
                return true;
            }
            if (action == MotionEvent.ACTION_UP && dragging[0]) {
                last[0] = ev.getRawX();
                last[1] = ev.getRawY();
                View target = root == null ? null : findSquadDropTarget(root, last[0], last[1], v);
                v.removeCallbacks(autoScroll[0]);
                v.animate().scaleX(1f).scaleY(1f).alpha(1f)
                        .translationX(origin[0]).translationY(origin[1]).setDuration(110).start();
                v.setElevation(baseElevation);

                if (target != null && sourceCard != null) {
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
                        else if (d.startsWith("kx-player:") || d.startsWith("kx-empty:"))
                            act.toast("Posisi pemain diperbarui");
                        act.refresh();
                    } catch (Exception ex) {
                        act.toast(GameLabels.msg(ex));
                    }
                }
                dragging[0] = false;
                return true;
            }
            if (action == MotionEvent.ACTION_UP) {
                v.removeCallbacks(autoScroll[0]);
                if (!dragging[0]) {
                    if (ev.getEventTime() - downAt[0] >= 500) v.performLongClick();
                    else v.performClick();
                }
                dragging[0] = false;
                return true;
            }
            if (action == MotionEvent.ACTION_CANCEL) {
                v.removeCallbacks(autoScroll[0]);
                v.animate().scaleX(1f).scaleY(1f).alpha(1f)
                        .translationX(origin[0]).translationY(origin[1]).setDuration(90).start();
                v.setElevation(baseElevation);
                dragging[0] = false;
                return true;
            }
            return true;
        });
    }

    /** Menjaga kartu yang sedang diseret tetap tepat di bawah jari, termasuk saat ScrollView bergerak. */
    private void keepSquadDragUnderFinger(View dragged, float rawX, float rawY) {
        int[] at = new int[2];
        dragged.getLocationOnScreen(at);
        dragged.setTranslationX(dragged.getTranslationX() + rawX - (at[0] + dragged.getWidth() / 2f));
        dragged.setTranslationY(dragged.getTranslationY() + rawY - (at[1] + dragged.getHeight() / 2f));
    }

    /** Cari target drop berdasarkan koordinat layar; mencakup lapangan dan seluruh daftar cadangan. */
    private View findSquadDropTarget(View node, float rawX, float rawY, View source) {
        if (node == null || node == source || node.getVisibility() != View.VISIBLE) return null;
        CharSequence description = node.getContentDescription();
        if (description != null) {
            String d = description.toString();
            if (d.startsWith("kx-player:") || d.startsWith("kx-empty:")) {
                Rect visible = new Rect();
                if (node.getGlobalVisibleRect(visible) && visible.contains((int) rawX, (int) rawY)) return node;
            }
        }
        if (node instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) node;
            for (int i = group.getChildCount() - 1; i >= 0; i--) {
                View found = findSquadDropTarget(group.getChildAt(i), rawX, rawY, source);
                if (found != null) return found;
            }
        }
        return null;
    }

    /** ScrollView terdalam yang berada di bawah jari, agar auto-scroll tidak menggeser panel yang salah. */
    private ScrollView findSquadScrollTarget(View node, float rawX, float rawY) {
        if (node == null || node.getVisibility() != View.VISIBLE) return null;
        ScrollView found = null;
        if (node instanceof ScrollView) {
            Rect visible = new Rect();
            if (((ScrollView) node).getGlobalVisibleRect(visible)
                    && visible.contains((int) rawX, (int) rawY)) found = (ScrollView) node;
        }
        if (node instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) node;
            for (int i = 0; i < group.getChildCount(); i++) {
                ScrollView nested = findSquadScrollTarget(group.getChildAt(i), rawX, rawY);
                if (nested != null) found = nested;
            }
        }
        return found;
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
        else g.setStroke(Math.max(1, ui.dp(1)), KxUi.alpha(TXT, 0.34f));
        f.setBackground(g);
        PlayerPhotoView ph = new PlayerPhotoView(a);
        ph.setPlayer(name, pos);
        ph.setKit(kit[0], kit[1]);
        // Pasang identitas PESDB SEBELUM setCard(), karena setCard() memulai pemuatan async.
        // Dengan urutan ini pemuatan pertama langsung mengetahui ID foto wajah pemain.
        try {
            for (int pi = 0; pi < repo.playerCount(); pi++) {
                if (card.equals(repo.cardAt(pi))) {
                    JSONObject playerData = repo.playerView(pi);
                    ph.setPesdbCard(playerData.optString("_pesdb_card_id", ""));
                    break;
                }
            }
        } catch (JSONException ignored) {
            // Identitas PESDB opsional; kartu tetap dirender dengan fallback PlayerPhotoView.
        }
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
        t.setBackground(rect(ui, panelA(0.72f), 4, LINE));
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
        try { act.showSub(new KxMlPlayer(this, a, ui, repo, sd, act).page(index)); }
        catch (Exception e) { act.toast(GameLabels.msg(e)); }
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

    LinearLayout.LayoutParams margins(int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(ui.dp(l), ui.dp(t), ui.dp(r), ui.dp(b));
        return p;
    }
}
