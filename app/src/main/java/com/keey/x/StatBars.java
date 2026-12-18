package com.keey.x;

/** Rasio panjang bilah di Papan statistik (logika murni, bisa dites). */
final class StatBars {
    /** Bilah terpendek yang tetap terlihat untuk nilai positif. */
    static final double MIN_VISIBLE = 0.06;
    /** Dasar skala rating: rating di bawah ini digambar sebagai bilah minimum (rancangan KeeyX, bukan rumus game). */
    static final double RATING_BASE = 5.0;

    private StatBars() { }

    /** Skala hitungan (gol/assist): 0..max. Nilai <= 0 atau max <= 0 menghasilkan 0. */
    static double count(int value, int max) {
        if (value <= 0 || max <= 0) return 0;
        return clamp(Math.max(MIN_VISIBLE, (double) value / max));
    }

    /** Skala rating: {@link #RATING_BASE}..max. Bila max tidak di atas dasar, semua bilah penuh. */
    static double rating(double value, double max) {
        if (value <= 0) return 0;
        if (max <= RATING_BASE) return 1;
        return clamp(Math.max(MIN_VISIBLE, (value - RATING_BASE) / (max - RATING_BASE)));
    }

    private static double clamp(double v) { return Math.max(0, Math.min(1, v)); }
}
