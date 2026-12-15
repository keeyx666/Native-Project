package com.keey.x;

/**
 * Taktik klubmu (murni Java): formasi + gaya main + bonus coaching dari kemampuan manajer.
 *
 * Pengaruh ke mesin laga hanya lewat dua pengali: atk (menambah harapan gol sendiri) dan def
 * (mengurangi harapan gol lawan). Netral = 1,0. Semua pilihan punya untung-rugi; tidak ada yang selalu terbaik.
 */
public final class Tactics {
    public static final String[] FORMATIONS = {"4-3-3", "4-4-2", "4-2-3-1", "3-5-2", "5-3-2", "4-5-1"};
    public static final String[] STYLES = {"Seimbang", "Menyerang", "Bertahan", "Serang balik", "Penguasaan bola"};
    public static final String DEFAULT_FORMATION = "4-3-3", DEFAULT_STYLE = "Seimbang";

    public final String formation, style;
    /** Rata-rata kemampuan manajer (0..90). */
    public final double coach;
    /** Pengali kekuatan dari stamina/pergantian (1,0 = sama dengan rencana otomatis) dan rencana pergantian. */
    public double fitness = 1.0;
    public java.util.List<Stamina.Sub> subs = new java.util.ArrayList<>();

    public Tactics withPlan(double fitness, java.util.List<Stamina.Sub> subs) {
        this.fitness = fitness;
        this.subs = subs == null ? new java.util.ArrayList<Stamina.Sub>() : subs;
        return this;
    }

    /** Laju kelelahan menurut gaya main. */
    public double drain() {
        switch (style) {
            case "Menyerang": return 1.10;
            case "Penguasaan bola": return 1.05;
            case "Bertahan": return 0.92;
            default: return 1.0;
        }
    }

    public Tactics(String formation, String style, double coach) {
        this.formation = valid(FORMATIONS, formation, DEFAULT_FORMATION);
        this.style = valid(STYLES, style, DEFAULT_STYLE);
        this.coach = Math.max(0, Math.min(90, coach));
    }

    public static Tactics neutral() { return new Tactics(DEFAULT_FORMATION, DEFAULT_STYLE, 0); }

    private static String valid(String[] all, String v, String def) {
        if (v != null) for (String s : all) if (s.equals(v)) return v;
        return def;
    }

    /** Bonus coaching: 0% (kemampuan ≤40) sampai +4% (kemampuan 90) untuk serangan dan pertahanan. */
    public double coachBonus() { return 1 + Math.max(0, Math.min(1, (coach - 40) / 50.0)) * 0.04; }

    private static double[] formationMod(String f) {
        switch (f) {
            case "4-4-2": return new double[]{1.02, 1.00};
            case "4-2-3-1": return new double[]{1.00, 1.03};
            case "3-5-2": return new double[]{1.04, 0.98};
            case "5-3-2": return new double[]{0.95, 1.07};
            case "4-5-1": return new double[]{0.96, 1.04};
            default: return new double[]{1.05, 0.97}; // 4-3-3
        }
    }

    /** own/opp = kekuatan tim (rata-rata CA) — dipakai gaya yang bergantung pada siapa unggulan. */
    private double[] styleMod(double own, double opp) {
        boolean underdog = own < opp;
        switch (style) {
            case "Menyerang": return new double[]{1.08, 0.94};
            case "Bertahan": return new double[]{0.92, 1.08};
            case "Serang balik": return underdog ? new double[]{1.07, 1.03} : new double[]{0.98, 0.99};
            case "Penguasaan bola": return underdog ? new double[]{0.97, 0.97} : new double[]{1.04, 1.04};
            default: return new double[]{1, 1};
        }
    }

    public double atk(double own, double opp) {
        double v = formationMod(formation)[0] * styleMod(own, opp)[0] * coachBonus();
        return Math.max(0.85, Math.min(1.25, v));
    }

    public double def(double own, double opp) {
        double v = formationMod(formation)[1] * styleMod(own, opp)[1] * coachBonus();
        return Math.max(0.85, Math.min(1.25, v));
    }

    /** Teks singkat, mis. "4-3-3 · Menyerang". */
    public String label() { return formation + " · " + style; }

    /** Penjelasan efek (persen) untuk layar taktik. */
    public String effect(double own, double opp) {
        return String.format(java.util.Locale.US, "Serangan %+.0f%% · Pertahanan %+.0f%%",
                (atk(own, opp) - 1) * 100, (def(own, opp) - 1) * 100);
    }

    /** Posisi 11 pemain (tuan rumah menyerang ke kanan): GK, bek, gelandang, penyerang. */
    public static float[][] slots(String formation) {
        String[] p = valid(FORMATIONS, formation, DEFAULT_FORMATION).split("-");
        int df = Integer.parseInt(p[0]);
        int fw = Integer.parseInt(p[p.length - 1]);
        int[] mid = new int[p.length - 2];
        int mf = 0;
        for (int i = 1; i < p.length - 1; i++) { mid[i - 1] = Integer.parseInt(p[i]); mf += mid[i - 1]; }
        float[][] s = new float[11][];
        int k = 0;
        s[k++] = new float[]{0.05f, 0.50f};
        for (int i = 0; i < df; i++) s[k++] = new float[]{0.21f, row(i, df)};
        float[] xs = mid.length == 1 ? new float[]{0.41f} : new float[]{0.36f, 0.50f};
        for (int r = 0; r < mid.length; r++) for (int i = 0; i < mid[r]; i++) s[k++] = new float[]{xs[r], row(i, mid[r])};
        for (int i = 0; i < fw; i++) s[k++] = new float[]{0.65f, row(i, fw)};
        return s;
    }

    private static float row(int i, int n) { return n == 1 ? 0.5f : 0.15f + 0.70f * i / (n - 1); }
}
