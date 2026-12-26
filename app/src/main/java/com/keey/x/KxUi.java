package com.keey.x;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.content.res.ColorStateList;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;

/**
 * Kit tampilan KeeyX bergaya broadcast football: panel informasi rapat, daftar seleksi tegas,
 * papan skor dan hierarki menu ala konsol sepak bola. Palet tetap milik tema aktif KeeyX/klub.
 * Di mode ringan semua efek visual berat dimatikan.
 */
public final class KxUi {
    public final Activity a;
    public final float density;
    /** Mode ringan: tanpa gradasi, bayangan, glow. */
    public final boolean lite;
    public int BG, BG2, PANEL, PANEL2, LINE, TEXT, MUTED, DIM, ACCENT, ACCENT2, ON_ACCENT;
    public static final int GOLD = 0xFFE9C46A, GOLD_DARK = 0xFFB8862B, GREEN = 0xFF3ECF8E, YELLOW = 0xFFFFB454,
            RED = 0xFFFF6B6B, BLUE = 0xFFC5C9CE, WHITE = 0xFFFFFFFF, INK = 0xFF0A0E17, LED = 0xFFFFB238;
    public final Typeface COND, COND_LIGHT, BOLD, MONO;
    /** Mode "brand" index.html (html.brand): diisi MainActivity dari ThemeManager.brandFor(klub). */
    public static volatile int[] brandColors;
    public final boolean BRAND;
    public final int LG_R, LG_RT, LG_B, LG_BT;

    public KxUi(Activity a, int[] colors) {
        this.a = a;
        this.density = a.getResources().getDisplayMetrics().density;
        this.lite = KxPerf.lite(a);
        Lang.refresh(a);
        // Persis index.html applyTheme(): SELURUH palet (--ac --ac2 --bg --bg2 --card --line --mut --tx) ikut klub
        // dari ThemeManager.forClub; tanpa save = :root bawaan. colors = {bg, card, tx, mut, ac, ac2, line}.
        ACCENT = colors[4];
        ACCENT2 = colors[5];
        ON_ACCENT = ThemeManager.onColor(ACCENT);
        BG = colors[0];
        PANEL = colors[1];
        TEXT = colors[2];
        MUTED = colors[3];
        LINE = colors[6];
        // --bg2 / --inp2 berada di antara --bg (7 %) dan --card (14 %), seperti hsl(H,30%,10%)
        BG2 = (BG == 0xFF0B1020 && PANEL == 0xFF18233B) ? 0xFF121A2E : mix(PANEL, BG, 0.43f);
        PANEL2 = BG2;
        int[] br = brandColors;
        BRAND = br != null && br.length == 4;
        LG_R = BRAND ? br[0] : ACCENT2; LG_RT = BRAND ? br[1] : ACCENT;
        LG_B = BRAND ? br[2] : ACCENT2; LG_BT = BRAND ? br[3] : ACCENT;
        DIM = mix(MUTED, BG, 0.45f);
        // Ikut font sistem HP: tidak memaksa keluarga font tertentu.
        COND = Typeface.DEFAULT_BOLD;
        COND_LIGHT = Typeface.DEFAULT;
        BOLD = Typeface.DEFAULT_BOLD;
        // Papan skor memakai monospace sistem (bukan font bundel) agar angka rata.
        MONO = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD);
        KxTheme.apply(this, a);
        current = new java.lang.ref.WeakReference<>(this);
        StringBuilder saved = new StringBuilder();
        for (int color : colors) saved.append(color).append(',');
        a.getSharedPreferences("kx_ui_colors", 0).edit().putString("last", saved.toString()).apply();
    }

    private static java.lang.ref.WeakReference<KxUi> current;

    /** Warna tema terakhir, untuk jendela yang dibuka tanpa MainActivity. {bg, card, tx, mut, ac, ac2, line} */
    static int[] lastColors(android.content.Context c) {
        String[] s = c.getSharedPreferences("kx_ui_colors", 0).getString("last", "").split(",");
        int[] out = {0xFF0B1020, 0xFF18233B, 0xFFEEF3FF, 0xFF93A4C6, 0xFF5AA2FF, 0xFF2F6FD6, 0xFF2A3A5C};
        if (s.length >= out.length) {
            try { for (int i = 0; i < out.length; i++) out[i] = Integer.parseInt(s[i]); }
            catch (NumberFormatException ignored) { }
        }
        return out;
    }

    /** Palet UI terakhir yang dibuat (warna index.html + tema pilihan). Null bila belum ada. */
    public static KxUi current() { return current == null ? null : current.get(); }

    public int dp(float v) { return (int) (v * density + 0.5f); }

    /** Ukuran teks, jarak, dan radius harus mempertahankan nilai desain index.html.
     * Jangan membulatkan ukuran pecahan atau mengubah radius/spacing karena itu
     * menyebabkan seluruh komponen native bergeser dari referensi visual. */
    public static final float MIN_SP = 1f;
    public static int snapGap(int valueDp) { return valueDp; }
    public static float snapSp(float valueSp) { return valueSp; }
    public static float snapRadius(float radiusDp) { return radiusDp; }

    // ------------------------------------------------------------------ teks

    public TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(a);
        t.setText(s == null ? "" : Lang.t(s));
        t.setTextSize(snapSp(Math.max(sp, MIN_SP)));
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        if (bold) t.setTypeface(BOLD);
        return t;
    }

    /** Label kecil huruf besar berjarak. */
    public TextView caps(String s, float sp, int color) {
        TextView t = text(s == null ? "" : Lang.t(s).toUpperCase(Locale.ROOT), sp, color, true);
        t.setLetterSpacing(0.12f);
        return t;
    }

    /** Angka besar condensed. */
    public TextView num(String s, float sp, int color) {
        TextView t = new TextView(a);
        t.setText(s == null ? "" : Lang.t(s));
        t.setTextSize(snapSp(sp));
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        t.setTypeface(COND);
        return oneLine(t);
    }

    /** Teks papan LED stadion (monospace tebal, kuning-amber, menyala kecuali mode ringan). */
    public TextView led(String s, float sp, int color) {
        TextView t = text(s, sp, color, false);
        t.setTypeface(MONO);
        t.setLetterSpacing(0.06f);
        if (!lite) t.setShadowLayer(dp(7), 0, 0, alpha(color, 0.7f));
        return t;
    }

    /** Paksa satu baris (lencana, chip, angka tidak boleh patah/menumpuk); terlalu panjang dipotong dengan "…". */
    public static <T extends TextView> T oneLine(T t) {
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    /** Kolom isian mengikuti --inp dari index.html: warna dihitung dari hue/tema klub aktif. */
    public void styleInput(android.widget.EditText in) {
        in.setTextColor(TEXT);
        in.setHintTextColor(MUTED);
        in.setTextSize(15);
        in.setMinHeight(dp(48));
        in.setMinimumHeight(dp(48));
        in.setHighlightColor(mix(ACCENT, BG, 0.35f));
        // Jangan gunakan biru statis: index.html membentuk --inp dari hue tema aktif.
        // Campuran BG/PANEL menghasilkan bidang marun untuk tema Barcelona dan tetap adaptif
        // ketika pengguna mengganti klub/tema.
        final int fill = mix(BG, PANEL, 0.28f);
        GradientDrawable idle = new GradientDrawable();
        idle.setColor(fill);
        idle.setStroke(dp(1), LINE);
        idle.setCornerRadius(dp(snapRadius(12)));
        GradientDrawable focus = new GradientDrawable();
        focus.setColor(mix(ACCENT, fill, 0.06f));
        focus.setStroke(dp(2), ACCENT);
        focus.setCornerRadius(dp(snapRadius(12)));
        android.graphics.drawable.StateListDrawable sl = new android.graphics.drawable.StateListDrawable();
        sl.addState(new int[]{android.R.attr.state_focused}, focus);
        sl.addState(new int[]{}, idle);
        in.setBackground(sl);
        in.setPadding(dp(12), dp(9), dp(12), dp(9));
    }

    /** Tombol kecil di atas lapangan/papan skor: latar gelap transparan, satu baris, tidak menutupi permainan. */
    public static <B extends Button> B overlayButton(B b) {
        float d = b.getResources().getDisplayMetrics().density;
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xCC0B1020);
        g.setStroke(Math.max(1, (int) d), 0xFF2A3A5C);
        g.setCornerRadius(10f * d);
        b.setBackground(g);
        b.setAllCaps(false);
        b.setTextColor(0xFFEEF3FF);
        b.setTextSize(12);
        b.setSingleLine(true);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding((int) (12 * d), (int) (6 * d), (int) (12 * d), (int) (6 * d));
        b.setAlpha(0.9f);
        return b;
    }

    public TextView single(String s, float sp, int color, boolean bold) {
        TextView t = text(s, sp, color, bold);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    // ------------------------------------------------------------------ permukaan

    public GradientDrawable rect(int fill, float radiusDp, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        // PES-style surfaces are disciplined and rectangular; preserve a small radius for touch affordance.
        g.setCornerRadius(dp(Math.max(4f, Math.min(radiusDp, 20f))));
        if (stroke != 0) g.setStroke(Math.max(1, dp(1)), stroke);
        return g;
    }

    /** Beri efek riak sentuh pada latar yang sudah ada (tanpa efek di mode ringan). */
    public Drawable ripple(Drawable content, float radiusDp) {
        if (lite) return content;
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(0xFFFFFFFF);
        mask.setCornerRadius(dp(snapRadius(radiusDp)));
        return new RippleDrawable(ColorStateList.valueOf(alpha(0xFFFFFFFF, 0.20f)), content, mask);
    }

    /** Kartu KeeyX neon-glass: gradasi navy, tepi aksen lembut, tetap solid di mode ringan. */
    public Drawable card(int fill, float radiusDp) {
        int top = mix(fill, BG2, lite ? 0f : 0.30f);
        int bottom = mix(fill, BG, lite ? 0f : 0.10f);
        GradientDrawable g = lite
                ? new GradientDrawable()
                : new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{top, fill, bottom});
        if (lite) g.setColor(fill);
        g.setCornerRadius(dp(Math.max(10f, Math.min(radiusDp, 18f))));
        int edge = mix(LINE, alpha(ACCENT, 0.44f), 0.34f);
        g.setStroke(Math.max(1, dp(1)), edge);
        return g;
    }

    /** Latar halaman mengikuti mode tampilan index: transparan di atas wallpaper bila Glass aktif. */
    public Drawable pageBackground() {
        // Samakan kontrol Glass dengan index.html: transparansi = opacity, gelap = campuran hitam.
        android.content.SharedPreferences p = a.getSharedPreferences(GameShell.PREFS, 0);
        if (!VipStatus.active(a) || !p.getBoolean("glass", false)) {
            if (lite) return new ColorDrawable(BG);
            return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{mix(BG2, ACCENT2, 0.10f), BG, mix(BG, BG2, 0.10f)});
        }
        int transparency = Math.max(0, Math.min(85, p.getInt("glass_t", 45)));
        int darkness = Math.max(0, Math.min(90, p.getInt("glass_d", 0)));
        int base = mix(0xFF000000, BG, darkness / 100f);
        return new ColorDrawable(alpha(base, 1f - transparency / 100f));
    }

    /** Status Glass disimpan bersama preferensi shell dan dibaca ulang saat kerangka dibangun. */
    public static boolean glass(android.content.Context c) {
        return VipStatus.active(c) && c.getSharedPreferences(GameShell.PREFS, 0).getBoolean("glass", false);
    }

    /** Papan LED: hitam dengan grid titik halus (tanpa grid di mode ringan). */
    public Drawable ledBoard(float radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                lite ? new int[]{0xFF05070C, 0xFF05070C} : new int[]{0xFF0B0F18, 0xFF04060A});
        g.setCornerRadius(dp(snapRadius(radiusDp)));
        g.setStroke(Math.max(1, dp(1)), mix(LED, 0xFF05070C, 0.18f));
        return g;
    }

    public LinearLayout vbox() {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public LinearLayout hbox() {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public LinearLayout panel() {
        LinearLayout p = vbox();
        p.setBackground(card(PANEL, 14));
        p.setPadding(dp(14), dp(13), dp(14), dp(13));
        return p;
    }

    /** Tag siaran: pil berwarna klub berisi judul, keterangan abu di kanan. */
    public LinearLayout header(String title, String right) {
        LinearLayout h = hbox();

        // KeeyX signature: a narrow club-colour rail anchors section titles across every native page.
        GradientDrawable rail = new GradientDrawable();
        rail.setColor(BRAND ? LG_RT : ACCENT);
        rail.setCornerRadius(dp(2));
        View mark = new View(a);
        mark.setBackground(rail);
        h.addView(mark, new LinearLayout.LayoutParams(dp(3), dp(13)));

        TextView t = caps(title, 12.5f, BRAND ? LG_RT : ACCENT);
        t.setLetterSpacing(0.09f);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setMaxWidth(dp(280));
        t.setPadding(0, dp(2), 0, dp(2));
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-2, -2);
        titleLp.leftMargin = dp(8);
        h.addView(t, titleLp);

        TextView r = single(right == null ? "" : right, 11, MUTED, false);
        r.setGravity(Gravity.END);
        r.setPadding(dp(10), 0, 0, 0);
        h.addView(r, new LinearLayout.LayoutParams(0, -2, 1f));
        h.setPadding(0, 0, 0, dp(12));
        return h;
    }

    public LinearLayout section(String title, String right) {
        LinearLayout p = panel();
        p.addView(header(title, right));
        return p;
    }

    public View divider() {
        View v = new View(a);
        v.setBackgroundColor(LINE);
        v.setLayoutParams(new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));
        return v;
    }

    public View space(float dp) {
        View v = new View(a);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(dp), dp(dp)));
        return v;
    }

    public ScrollView scroller(LinearLayout content) {
        ScrollView s = new ScrollView(a);
        s.setFillViewport(true);
        s.setVerticalScrollBarEnabled(false);
        s.addView(content, new ScrollView.LayoutParams(-1, -2));
        return s;
    }

    public HorizontalScrollView hscroll(View content) {
        HorizontalScrollView s = new HorizontalScrollView(a);
        s.setHorizontalScrollBarEnabled(false);
        s.addView(content);
        return s;
    }

    // ------------------------------------------------------------------ elemen sepak bola

    /** Chip posisi: pil bergaris warna peran. */
    public TextView posChip(String pos) {
        int c = GameData.roleColor(pos);
        TextView t = text(pos, 11, c, false);
        t.setTypeface(COND);
        t.setGravity(Gravity.CENTER);
        t.setBackground(rect(alpha(c, 0.14f), 99, alpha(c, 0.55f)));
        t.setPadding(dp(10), dp(4), dp(10), dp(4));
        t.setMinWidth(dp(40));
        return oneLine(t);
    }

    public static int tierColor(int rating) {
        if (rating >= 88) return 0xFFB9F0FF;
        if (rating >= 80) return GOLD;
        if (rating >= 70) return 0xFFC5CDD9;
        return 0xFFD08C5B;
    }

    /** Lencana rating bulat bercincin warna tingkat (perunggu, perak, emas, platinum). */
    public TextView rating(int value, float sp) {
        TextView t = num(String.valueOf(value), sp, TEXT);
        t.setGravity(Gravity.CENTER);
        int tier = tierColor(value);
        t.setBackground(new Badge(mix(tier, INK, 0.16f), tier, Math.max(1.5f, dp(2))));
        int s = dp(sp * 2.2f);
        t.setMinWidth(s);
        t.setMinHeight(s);
        return t;
    }

    /** Titik hasil laga: M hijau, S kuning, K merah. */
    public TextView formBox(char r, float size) {
        int bg = r == 'M' ? GREEN : r == 'S' ? YELLOW : r == 'K' ? RED : DIM;
        TextView t = num(String.valueOf(r), Math.max(9f, size * 0.55f), INK);
        t.setGravity(Gravity.CENTER);
        t.setBackground(new Badge(bg, 0, 0));
        t.setLayoutParams(new LinearLayout.LayoutParams(dp(size), dp(size)));
        return t;
    }

    public TextView chip(String s, int fg, int bg) {
        TextView t = text(s, 11, fg, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(rect(bg, 99, 0));
        t.setPadding(dp(10), dp(4), dp(10), dp(4));
        return oneLine(t);
    }

    public TextView outlineChip(String s, int color) {
        TextView t = text(s, 11, color, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(rect(0x00000000, 99, alpha(color, 0.5f)));
        t.setPadding(dp(10), dp(4), dp(10), dp(4));
        return oneLine(t);
    }

    /** Kotak statistik: label kecil, angka besar. */
    public LinearLayout stat(String label, String value, int valueColor) {
        LinearLayout s = vbox();
        s.setBackground(card(PANEL2, 12));
        s.setPadding(dp(11), dp(9), dp(11), dp(9));
        s.addView(caps(label, 9.5f, MUTED));
        TextView v = num(value, 20, valueColor);
        v.setPadding(0, dp(6), 0, 0);
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        s.addView(v);
        return s;
    }

    /** Tombol pil. Utama = warna klub; biasa = garis tipis. */
    public Button button(String label, boolean primary) {
        Button b = new Button(a);
        b.setText(Lang.t(label));
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTypeface(primary ? BOLD : Typeface.DEFAULT);
        b.setMinHeight(dp(44));
        b.setMinimumHeight(dp(44));
        b.setPadding(dp(14), dp(9), dp(14), dp(9));
        b.setStateListAnimator(null);
        if (primary) {
            // A steady club accent reads more like a polished native action than a loud gradient.
            android.graphics.drawable.GradientDrawable g = lite
                    ? new android.graphics.drawable.GradientDrawable()
                    : new android.graphics.drawable.GradientDrawable(
                            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                            new int[]{mix(ACCENT, 0xFFFFFFFF, 0.10f), ACCENT, mix(ACCENT, ACCENT2, 0.42f)});
            if (lite) g.setColor(ACCENT);
            g.setCornerRadius(dp(11));
            g.setStroke(Math.max(1, dp(1)), KxUi.mix(ACCENT, 0xFFFFFFFF, 0.28f));
            b.setBackground(g);
            b.setTextColor(ON_ACCENT);
        } else {
            b.setBackground(card(BG2, 11));
            b.setTextColor(TEXT);
        }
        b.setBackground(ripple(b.getBackground(), 11));
        return b;
    }

    public Button accentButton(String label) {
        return button(label, true);
    }

    // ------------------------------------------------------------------ tata letak

    public LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w, h); }

    public LinearLayout.LayoutParams match() { return new LinearLayout.LayoutParams(-1, -2); }

    public LinearLayout.LayoutParams margins(int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(dp(snapGap(l)), dp(snapGap(t)), dp(snapGap(r)), dp(snapGap(b)));
        return p;
    }

    public LinearLayout.LayoutParams weight(float w, int leftMarginDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, w);
        p.leftMargin = dp(snapGap(leftMarginDp));
        return p;
    }

    public LinearLayout.LayoutParams weightFill(float w, int leftMarginDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, w);
        p.leftMargin = dp(snapGap(leftMarginDp));
        return p;
    }

    /** Grid adaptif: panel tidak dipaksa menjadi kolom sempit pada layar yang tidak cukup lebar. */
    public LinearLayout columns(boolean landscape, float[] weights, View... views) {
        java.util.ArrayList<View> items = new java.util.ArrayList<>();
        java.util.ArrayList<Float> itemWeights = new java.util.ArrayList<>();
        for (int i = 0; i < views.length; i++) {
            if (views[i] == null) continue;
            items.add(views[i]);
            itemWeights.add(weights != null && i < weights.length ? weights[i] : 1f);
        }
        int count = items.size();
        int widthPx = a.getResources().getDisplayMetrics().widthPixels;
        int gridCols = UiLayoutPolicy.gridColumns(widthPx, density, landscape);
        if (landscape && count > 2 && gridCols > 1) {
            LinearLayout grid = vbox();
            for (int start = 0; start < count; start += gridCols) {
                LinearLayout row = hbox();
                row.setGravity(Gravity.TOP);
                for (int col = 0; col < gridCols; col++) {
                    int index = start + col;
                    View child;
                    float w;
                    if (index < count) {
                        child = items.get(index);
                        w = itemWeights.get(index);
                        if (child.getParent() instanceof ViewGroup) {
                            ((ViewGroup) child.getParent()).removeView(child);
                        }
                    } else {
                        child = new View(a);
                        child.setVisibility(View.INVISIBLE);
                        w = 1f;
                    }
                    row.addView(child, weight(w, col == 0 ? 0 : 12));
                }
                grid.addView(row, margins(0, start == 0 ? 0 : 12, 0, 0));
            }
            return grid;
        }

        boolean sideBySide = landscape && count == 2
                && UiLayoutPolicy.useColumns(widthPx, density, count);
        LinearLayout row = sideBySide ? hbox() : vbox();
        if (sideBySide) row.setGravity(Gravity.TOP);
        for (int i = 0; i < count; i++) {
            View child = items.get(i);
            if (child.getParent() instanceof ViewGroup) {
                ((ViewGroup) child.getParent()).removeView(child);
            }
            if (sideBySide) row.addView(child, weight(itemWeights.get(i), i == 0 ? 0 : 12));
            else row.addView(child, margins(0, i == 0 ? 0 : 12, 0, 0));
        }
        return row;
    }

    // ------------------------------------------------------------------ format

    /** Uang dalam euro mentah → €24.0M, €850K, €1,250. */
    public static String money(double eur) {
        double abs = Math.abs(eur);
        String sign = eur < 0 ? "-" : "";
        if (abs >= 1e6) return sign + "€" + String.format(Locale.US, "%,.1fM", abs / 1e6);
        if (abs >= 1e4) return sign + "€" + String.format(Locale.US, "%,.0fK", abs / 1e3);
        return sign + "€" + String.format(Locale.US, "%,.0f", abs);
    }

    /** Nilai yang disimpan dalam ribuan euro (gaji mingguan). */
    public static String moneyK(double k) { return money(k * 1000.0); }

    /** Nilai yang disimpan dalam juta euro (nilai pasar, ledger). */
    public static String moneyM(double m) { return money(m * 1e6); }

    public static String plain(long v) { return String.format(Locale.US, "%,d", v); }

    public static String signed(int v) { return v > 0 ? "+" + v : String.valueOf(v); }

    public static int mix(int a, int b, float t) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        int r = (int) (br + (ar - br) * t), g = (int) (bg + (ag - bg) * t), bl = (int) (bb + (ab - bb) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    public static int alpha(int color, float alpha) {
        return ((int) (Math.max(0f, Math.min(1f, alpha)) * 255) << 24) | (color & 0x00FFFFFF);
    }

    public static double luminance(int c) {
        return (0.299 * ((c >> 16) & 255) + 0.587 * ((c >> 8) & 255) + 0.114 * (c & 255)) / 255.0;
    }

    public static String initials(String name) {
        if (name == null) return "?";
        String[] parts = name.trim().split("\\s+");
        StringBuilder b = new StringBuilder();
        for (String w : parts) {
            if (w.isEmpty() || w.startsWith("#")) continue;
            char c = w.charAt(0);
            if (Character.isLetterOrDigit(c)) b.append(Character.toUpperCase(c));
            if (b.length() >= 2) break;
        }
        return b.length() == 0 ? "?" : b.toString();
    }

    /** "Lionel Messi" → "Messi"; nama satu kata tetap. */
    public static String shortName(String name) {
        if (name == null) return "";
        String[] w = name.trim().split("\\s+");
        return w.length == 0 ? name : w[w.length - 1];
    }

    /** Lingkaran berisi warna + cincin, selalu bulat walau view-nya melebar. */
    static final class Badge extends Drawable {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float stroke;

        Badge(int fillColor, int ringColor, float stroke) {
            this.stroke = ringColor == 0 ? 0 : stroke;
            fill.setColor(fillColor);
            ring.setColor(ringColor);
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(this.stroke);
        }

        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            float r = Math.min(b.width(), b.height()) / 2f - stroke / 2f;
            if (r <= 0) return;
            c.drawCircle(b.exactCenterX(), b.exactCenterY(), r, fill);
            if (stroke > 0) c.drawCircle(b.exactCenterX(), b.exactCenterY(), r, ring);
        }

        @Override public void setAlpha(int alpha) { fill.setAlpha(alpha); ring.setAlpha(alpha); }

        @Override public void setColorFilter(ColorFilter cf) { fill.setColorFilter(cf); ring.setColorFilter(cf); }

        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
