package com.keey.x;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Port Java dari sistem tema klub di baseline hybrid (applyTheme, clubTheme, hexHSL, thPick).
 * Kelas ini murni Java (tanpa API Android) supaya logikanya bisa diuji terpisah.
 *
 * Aturan yang dipertahankan dari baseline:
 *  - Warna dasar = warna klub dari tabel CLUB_COL, atau warna pilihan pengguna per klub (kx_thc).
 *  - Warna otomatis = warna klub pertama yang cukup jenuh (s>=.3) dan tidak terlalu gelap/terang (l .18-.85),
 *    cadangan warna pertama dengan s>=.12, selain itu palet abu-abu bawaan.
 *  - Klub 108 memakai aksen persis dari CLUB_ACC.
 */
public final class ThemeManager {
    private ThemeManager() {}

    /** Satu set warna tema (ARGB). Nama field mengikuti variabel CSS pada baseline. */
    public static final class Palette {
        public int ac, ac2, bg, bg2, card, line, hdr, inp, inp2, sf, mut, tx, tagc, kit1, kit2, kitt;
        /** true jika palet berasal dari klub/pilihan, false jika tampilan bawaan KeeyX native. */
        public boolean themed;
    }

    /** Warna lain pada pemilih tema (PRE di baseline). */
    public static final String[] PRESETS = {
        "#d6ad58", "#c5c9ce", "#7c858d", "#43a47a", "#c65b5b", "#eeeeee"
    };

    private static final Pattern HEX6 = Pattern.compile("^#?([0-9a-fA-F]{6})$");
    private static final Pattern HEX6_STRICT = Pattern.compile("^#[0-9a-fA-F]{6}$");

    private static Map<String, String[]> clubCol;
    private static Map<String, String[]> clubAcc;
    private static Map<String, String[]> clubExtra;

    private static synchronized void load() {
        if (clubCol != null) return;
        clubCol = parse(ThemeData.CLUB_COL);
        clubAcc = parse(ThemeData.CLUB_ACC);
        clubExtra = parse(ThemeData.CLUB_EXTRA);
    }

    private static Map<String, String[]> parse(String rows) {
        Map<String, String[]> out = new HashMap<>();
        for (String row : rows.split(";")) {
            if (row.isEmpty()) continue;
            String[] p = row.split("\\|");
            String[] colors = new String[p.length - 1];
            System.arraycopy(p, 1, colors, 0, colors.length);
            out.put(p[0], colors);
        }
        return out;
    }

    // ---------------------------------------------------------------- publik

    /** Tampilan bawaan KeeyX native (dipakai saat belum ada save / klub tidak diketahui). */
    public static Palette defaultPalette() {
        Palette p = new Palette();
        // Sama dengan :root di index.html (UI asli): --bg --bg2 --card --line --inp --inp2 --sf --tx --mut
        // KeeyX Black Titanium: solid graphite surfaces, platinum text, champagne-gold accents.
        p.bg = rgb(12, 14, 16);
        p.bg2 = rgb(20, 23, 26);
        p.card = rgb(29, 33, 37);
        p.line = rgb(58, 63, 68);
        p.hdr = p.bg;
        p.inp = rgb(17, 20, 23);
        p.inp2 = rgb(25, 29, 33);
        p.sf = rgb(39, 44, 49);
        p.tx = rgb(239, 240, 241);
        p.mut = rgb(164, 169, 173);
        p.tagc = rgb(211, 214, 216);
        p.ac = 0xFFD6AD58;
        p.ac2 = 0xFF9D7838;
        p.kit1 = p.ac2;
        p.kit2 = p.bg;
        p.kitt = 0xFFFFFFFF;
        p.themed = false;
        return p;
    }

    /** Palet abu-abu bawaan baseline saat warna klub tidak bisa dipakai. */
    private static Palette grayPalette() {
        Palette p = new Palette();
        p.ac = hex("#cfd6e6");
        p.ac2 = hex("#4a5370");
        p.bg = hex("#0d0f14");
        p.bg2 = hex("#14171f");
        p.card = hex("#1c2029");
        p.line = hex("#323847");
        p.hdr = argb(.92, 13, 15, 20);
        p.inp = hex("#11141b");
        p.inp2 = hex("#191d26");
        p.sf = hex("#262b36");
        p.mut = hex("#a0a6b4");
        p.tx = hex("#eef0f4");
        p.tagc = hex("#d3d8e3");
        p.kit1 = p.ac2;
        p.kit2 = p.bg;
        p.kitt = 0xFFFFFFFF;
        p.themed = true;
        return p;
    }

    public static boolean isHex(String c) {
        return c != null && HEX6_STRICT.matcher(c).matches();
    }

    /** Warna klub (hex) untuk pemilih; kosong jika klub tidak ada di tabel (sama seperti baseline). */
    public static List<String> clubSwatches(long team) {
        load();
        List<String> out = new ArrayList<>();
        String key = String.valueOf(team);
        String[] col = clubCol.get(key);
        if (col != null) addUnique(out, col);
        String[] extra = clubExtra.get(key);
        if (extra != null) addUnique(out, extra);
        return out;
    }

    /** Warna lain (preset) yang belum muncul di daftar klub. */
    public static List<String> otherSwatches(long team) {
        List<String> club = clubSwatches(team);
        List<String> out = new ArrayList<>();
        for (String c : PRESETS) if (!club.contains(c)) out.add(c);
        return out;
    }

    /** Palet lengkap untuk klub. pickedHex kosong/null = otomatis. */
    public static Palette forClub(long team, String pickedHex) {
        load();
        String key = String.valueOf(team);
        String pk = isHex(pickedHex) ? pickedHex : "";
        String[] t = clubCol.get(key);

        double[] h = null;
        if (!pk.isEmpty()) {
            double[] x = hexHsl(pk);
            if (x != null && x[1] >= .12) h = x;
        } else if (t != null) {
            for (String c : t) {
                double[] x = hexHsl(c);
                if (x != null && x[1] >= .3 && x[2] >= .18 && x[2] <= .85) { h = x; break; }
            }
            if (h == null) {
                double[] x = hexHsl(t[0]);
                if (x != null && x[1] >= .12) h = x;
            }
        }
        if (h == null) return grayPalette();

        Palette p = new Palette();
        p.themed = true;
        double hue = h[0];
        boolean red = hue >= 300 || hue <= 15;
        double H = (hue >= 300 && hue < 352) ? 352 : hue;
        double s1 = Math.min(70, Math.max(40, Math.round(h[1] * 100)));
        p.ac = hsl(H, Math.max(s1, red ? 72 : 55), red ? 60 : 68);
        p.ac2 = hsl(H, s1, 38);
        p.bg = hsl(H, 35, 7);
        p.bg2 = hsl(H, 30, 10);
        p.card = hsl(H, 28, 14);
        p.line = hsl(H, 25, 25);
        p.hdr = hsla(H, 35, 7, .92);
        p.inp = hsl(H, 32, 9);
        p.inp2 = hsl(H, 30, 12);
        p.sf = hsl(H, 30, 20);
        p.mut = hsl(H, 16, 70);
        p.tx = hsl(H, 40, 95);
        p.tagc = hsl(H, 38, 84);

        // kostum klub (kit1/kit2/kitt)
        int c1, c2;
        double[] c1h = null;
        if (t != null) {
            c1 = hex(t[0]);
            c2 = hex(t.length > 1 ? t[1] : t[0]);
            c1h = hexHsl(t[0]);
        } else {
            double hh = (Math.abs(team) * 137) % 360;
            c1 = hsl(hh, 55, 38);
            c2 = hsl((hh + 30) % 360, 55, 18);
        }
        p.kit1 = c1;
        p.kit2 = c2;
        p.kitt = (c1h != null && c1h[2] > .62) ? 0xFF111111 : 0xFFFFFFFF;

        // aksen persis (CLUB_ACC) hanya jika warna otomatis / sama dengan warna pertama klub
        String[] xa = (pk.isEmpty() || (t != null && pk.equalsIgnoreCase(t[0]))) ? clubAcc.get(key) : null;
        if (xa != null) {
            p.ac = hex(xa[0]);
            p.ac2 = hex(xa[1]);
            double[] q = hexHsl(xa[1]);
            double hq = q != null ? q[0] : 346;
            p.bg = hsl(hq, 28, 7);
            p.bg2 = hsl(hq, 26, 10);
            p.card = hsl(hq, 24, 14);
            p.line = hsl(hq, 20, 25);
            p.hdr = hsla(hq, 28, 7, .92);
            p.inp = hsl(hq, 26, 9);
            p.inp2 = hsl(hq, 24, 12);
            p.sf = hsl(hq, 22, 19);
            p.mut = hsl(hq, 18, 72);
            p.tx = hsl(hq, 30, 96);
            p.tagc = hsl(hq, 40, 86);
        }
        return p;
    }

    /** index.html CLUB_BRAND (mode "brand"): {lg-r, lg-rt, lg-b, lg-bt}; null bila klub tidak punya. */
    public static int[] brandFor(long team) {
        if (team == 108) return new int[]{0xFF6E1224, 0xFFCC5A60, 0xFF8A1A2E, 0xFFCC5A60}; // FC Barcelona
        return null;
    }

    /** Warna teks yang terbaca di atas warna aksen (tombol). */
    public static int onColor(int color) {
        double r = lin(((color >> 16) & 255) / 255.0);
        double g = lin(((color >> 8) & 255) / 255.0);
        double b = lin((color & 255) / 255.0);
        double lum = 0.2126 * r + 0.7152 * g + 0.0722 * b;
        return lum > 0.40 ? 0xFF111111 : 0xFFFFFFFF;
    }

    // --------------------------------------------------------------- helper

    private static double lin(double c) {
        return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    private static void addUnique(List<String> out, String[] colors) {
        for (String c : colors) {
            String k = c.toLowerCase(Locale.ROOT);
            if (isHex(k) && !out.contains(k)) out.add(k);
        }
    }

    private static int rgb(int r, int g, int b) {
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static int argb(double a, int r, int g, int b) {
        return ((int) Math.round(a * 255) << 24) | (r << 16) | (g << 8) | b;
    }

    /** "#rrggbb" -> ARGB. */
    public static int hex(String c) {
        java.util.regex.Matcher m = HEX6.matcher(c);
        if (!m.matches()) return 0xFF000000;
        return 0xFF000000 | Integer.parseInt(m.group(1), 16);
    }

    /** Port hexHSL: {h (0-360, bulat), s (0-1), l (0-1)} atau null jika bukan hex. */
    static double[] hexHsl(String c) {
        if (c == null) return null;
        java.util.regex.Matcher m = HEX6.matcher(c);
        if (!m.matches()) return null;
        int n = Integer.parseInt(m.group(1), 16);
        double r = ((n >> 16) & 255) / 255.0, g = ((n >> 8) & 255) / 255.0, b = (n & 255) / 255.0;
        double mx = Math.max(r, Math.max(g, b)), mn = Math.min(r, Math.min(g, b));
        double l = (mx + mn) / 2, d = mx - mn;
        double H = 0, S = 0;
        if (d != 0) {
            S = d / (1 - Math.abs(2 * l - 1));
            if (mx == r) H = ((g - b) / d) % 6;
            else if (mx == g) H = (b - r) / d + 2;
            else H = (r - g) / d + 4;
            H = Math.round(H * 60);
            if (H < 0) H += 360;
        }
        return new double[] {H, S, l};
    }

    /** CSS hsl(h, s%, l%) -> ARGB opak. */
    static int hsl(double h, double s, double l) {
        return hsla(h, s, l, 1.0);
    }

    static int hsla(double h, double s, double l, double a) {
        double S = s / 100.0, L = l / 100.0;
        double hh = ((h % 360) + 360) % 360;
        double c = (1 - Math.abs(2 * L - 1)) * S;
        double x = c * (1 - Math.abs((hh / 60.0) % 2 - 1));
        double m = L - c / 2;
        double r, g, b;
        if (hh < 60) { r = c; g = x; b = 0; }
        else if (hh < 120) { r = x; g = c; b = 0; }
        else if (hh < 180) { r = 0; g = c; b = x; }
        else if (hh < 240) { r = 0; g = x; b = c; }
        else if (hh < 300) { r = x; g = 0; b = c; }
        else { r = c; g = 0; b = x; }
        int R = (int) Math.round((r + m) * 255);
        int G = (int) Math.round((g + m) * 255);
        int B = (int) Math.round((b + m) * 255);
        return ((int) Math.round(a * 255) << 24) | (R << 16) | (G << 8) | B;
    }
}
