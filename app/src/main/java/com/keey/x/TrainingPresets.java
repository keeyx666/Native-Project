package com.keey.x;

/**
 * Preset rencana latihan 5 hari (Sen-Jum) untuk tab Rencana mingguan. Isi preset adalah rancangan KeeyX
 * (bukan data dari game); hari intens ditulis "high" karena itu nilai yang dipakai save asli.
 * Logika murni agar bisa dites.
 */
final class TrainingPresets {
    static final String BALANCED = "balanced", RECOVERY = "recovery", GROWTH = "growth";
    static final String[] IDS = {BALANCED, RECOVERY, GROWTH};

    static String[] days(String id) {
        switch (id) {
            case RECOVERY: return new String[]{"recovery", "normal", "recovery", "recovery", "rest"};
            case GROWTH: return new String[]{"high", "high", "normal", "normal", "recovery"};
            default: return new String[]{"normal", "normal", "normal", "normal", "recovery"};
        }
    }

    static String title(String id) {
        switch (id) {
            case RECOVERY: return "Rotasi pemulihan";
            case GROWTH: return "Fokus pengembangan";
            default: return "Persiapan seimbang";
        }
    }

    static String desc(String id) {
        switch (id) {
            case RECOVERY: return "Pulih saat jadwal padat atau kelelahan tinggi";
            case GROWTH: return "Latihan lebih keras saat skuad segar";
            default: return "Jaga ritme, pulihkan di hari Jumat";
        }
    }

    /** Saran heuristik KeeyX dari kondisi skuad: banyak lelah/cedera -> pemulihan; skuad segar -> pengembangan. */
    static String suggest(int roster, int injured, int tired) {
        if (roster <= 0) return BALANCED;
        int bad = injured + tired;
        if (bad * 4 >= roster) return RECOVERY;
        if (bad == 0) return GROWTH;
        return BALANCED;
    }

    static boolean sameDays(String[] a, String[] b) {
        if (a.length != b.length) return false;
        for (int i = 0; i < a.length; i++) if (!norm(a[i]).equals(norm(b[i]))) return false;
        return true;
    }

    /** "high"/"hard" disamakan dengan "intense" untuk perbandingan. */
    static String norm(String d) {
        return "high".equals(d) || "hard".equals(d) ? "intense" : d == null ? "" : d;
    }
}
