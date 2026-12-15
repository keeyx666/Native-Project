package com.keey.x;

/** Logika murni equalizer 5 pita (tanpa Android): preset, batas, dan pemetaan ke pita perangkat. */
public final class EqPresets {
    public static final int BANDS = 5;
    /** Frekuensi tengah pita KeeyX (Hz). */
    public static final int[] CENTER_HZ = {60, 230, 910, 3600, 14000};
    public static final String[] LABELS = {"60Hz", "230Hz", "910Hz", "3,6kHz", "14kHz"};
    public static final String[] NAMES = {"Datar", "Bass", "Vokal", "Treble", "Rock", "Pop", "Jazz", "Kustom"};
    public static final int CUSTOM = NAMES.length - 1;
    /** Gain dalam dB per pita, urut sesuai NAMES (kecuali Kustom). */
    private static final int[][] DB = {
            {0, 0, 0, 0, 0},
            {6, 4, 0, -1, -2},
            {-2, 0, 4, 3, -1},
            {-2, -1, 0, 4, 6},
            {5, 3, -1, 3, 5},
            {-1, 2, 4, 2, -1},
            {3, 2, -2, 2, 4}};
    public static final int MAX_DB = 12;

    private EqPresets() { }

    public static int clampDb(int db) { return Math.max(-MAX_DB, Math.min(MAX_DB, db)); }

    public static int[] preset(int index) {
        if (index < 0 || index >= DB.length) return new int[BANDS];
        return DB[index].clone();
    }

    /** Indeks preset yang gain-nya sama persis, atau CUSTOM. */
    public static int match(int[] gains) {
        if (gains == null || gains.length != BANDS) return CUSTOM;
        for (int p = 0; p < DB.length; p++) {
            boolean same = true;
            for (int b = 0; b < BANDS; b++) if (DB[p][b] != gains[b]) { same = false; break; }
            if (same) return p;
        }
        return CUSTOM;
    }

    /** Pita perangkat (frekuensi tengah dalam Hz) terdekat untuk satu pita KeeyX, skala log. */
    public static int nearestBand(int[] deviceCenterHz, int keeyxBand) {
        int best = 0;
        double bestD = Double.MAX_VALUE;
        double target = Math.log(CENTER_HZ[keeyxBand]);
        for (int i = 0; i < deviceCenterHz.length; i++) {
            double d = Math.abs(Math.log(Math.max(1, deviceCenterHz[i])) - target);
            if (d < bestD) { bestD = d; best = i; }
        }
        return best;
    }

    /** Gain KeeyX -> gain per pita perangkat (dB, rata-rata bila beberapa pita KeeyX jatuh ke satu pita). */
    public static int[] toDevice(int[] deviceCenterHz, int[] gains) {
        int n = deviceCenterHz.length;
        int[] sum = new int[n], cnt = new int[n], out = new int[n];
        for (int b = 0; b < BANDS; b++) {
            int d = nearestBand(deviceCenterHz, b);
            sum[d] += clampDb(gains[b]);
            cnt[d]++;
        }
        for (int i = 0; i < n; i++) out[i] = cnt[i] == 0 ? 0 : Math.round(sum[i] / (float) cnt[i]);
        return out;
    }

    /** Kunci simpan: gain dipisah koma. */
    public static String encode(int[] g) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < BANDS; i++) { if (i > 0) s.append(','); s.append(clampDb(g[i])); }
        return s.toString();
    }

    public static int[] decode(String s) {
        int[] g = new int[BANDS];
        if (s == null) return g;
        String[] p = s.split(",");
        for (int i = 0; i < BANDS && i < p.length; i++) {
            try { g[i] = clampDb(Integer.parseInt(p[i].trim())); } catch (NumberFormatException ignored) { }
        }
        return g;
    }
}
