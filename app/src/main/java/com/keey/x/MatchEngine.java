package com.keey.x;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Mesin hitung laga KeeyX (murni Java, tanpa Android).
 *
 * Deterministik: input + seed yang sama selalu menghasilkan skor & pencetak gol yang sama. Karena itu
 * mesin yang sama bisa dijalankan di dua HP (tanding lokal) atau di server (online) dan hasilnya identik.
 *
 * Model "keeyx-poisson-v1":
 *  - kekuatan tim = rata-rata CA 11 pemain terbaik;
 *  - harapan gol: 1,35 × e^(±0,5 × selisih/35), kandang +0,18, dibatasi 0,15–4,8;
 *  - jumlah gol diambil dari distribusi Poisson;
 *  - pencetak gol dipilih berbobot posisi (FW > MF > DF > GK) × CA², assist 72% dari rekan setim.
 */
public final class MatchEngine {
    public static final String MODEL = "keeyx-poisson-v1";
    static final double BASE = 1.35, HOME_EDGE = 0.18, SCALE = 35.0, MIN_XG = 0.15, MAX_XG = 4.8;
    static final double DEFAULT_STRENGTH = 120.0;

    private MatchEngine() { }

    /** Satu pemain yang bisa mencetak/memberi assist. key = penanda bebas (mis. "c&lt;kartu&gt;" atau "n&lt;pid&gt;"). */
    public static final class Player {
        public final String key;
        public final String group; // GK/DF/MF/FW
        public final double ca;

        public Player(String key, String group, double ca) {
            this.key = key;
            this.group = group == null ? "MF" : group;
            this.ca = ca;
        }
    }

    public static final class Goal {
        public final int side; // 0 = tuan rumah, 1 = tamu
        public final int minute;
        public final String scorer, assist; // boleh null bila tim tanpa data pemain

        Goal(int side, int minute, String scorer, String assist) {
            this.side = side;
            this.minute = minute;
            this.scorer = scorer;
            this.assist = assist;
        }
    }

    public static final class Result {
        public final int home, away;
        public final double homeXg, awayXg;
        public final List<Goal> goals;
        public final long seed;

        Result(int home, int away, double hx, double ax, List<Goal> goals, long seed) {
            this.home = home;
            this.away = away;
            this.homeXg = hx;
            this.awayXg = ax;
            this.goals = goals;
            this.seed = seed;
        }
    }

    /** Kekuatan tim = rata-rata CA 11 terbaik (CA dibatasi 40–400 agar angka editan ekstrem tetap wajar). */
    public static double strength(List<Player> squad) {
        if (squad == null || squad.isEmpty()) return DEFAULT_STRENGTH;
        List<Double> cas = new ArrayList<>();
        for (Player p : squad) {
            if (p == null) continue;
            double ca = Double.isNaN(p.ca) || Double.isInfinite(p.ca) ? DEFAULT_STRENGTH : p.ca;
            cas.add(Math.max(40, Math.min(400, ca)));
        }
        if (cas.isEmpty()) return DEFAULT_STRENGTH;
        Collections.sort(cas, Collections.reverseOrder());
        int n = Math.min(11, cas.size());
        double s = 0;
        for (int i = 0; i < n; i++) s += cas.get(i);
        return s / n;
    }


    /** Fitness dari data latihan/save dibatasi agar nilai rusak tidak menghasilkan NaN pada simulasi. */
    private static double safeFitness(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) return 1.0;
        return Math.max(0.70, Math.min(1.15, value));
    }

    /** Seed tetap untuk satu laga. */
    public static long seed(int season, int round, long home, long away) {
        long h = 0x4B45455958L; // "KEEYX"
        h = mix(h ^ season);
        h = mix(h ^ round);
        h = mix(h ^ home);
        h = mix(h ^ away);
        return h;
    }

    static long mix(long z) {
        z += 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    /** Generator acak SplitMix64 (sama persis di Java dan JavaScript server bila nanti di-port). */
    static final class Rng {
        private long state;

        Rng(long seed) { state = seed; }

        double next() {
            state += 0x9E3779B97F4A7C15L;
            long z = state;
            z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
            z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
            z = z ^ (z >>> 31);
            return (z >>> 11) * 0x1.0p-53;
        }
    }

    static double expectedGoals(double attack, double defence, boolean home) {
        double xg = BASE * Math.exp(0.5 * (attack - defence) / SCALE) + (home ? HOME_EDGE : 0);
        return Math.max(MIN_XG, Math.min(MAX_XG, xg));
    }

    static int poisson(double lambda, Rng r) {
        double l = Math.exp(-lambda), p = 1;
        int k = 0;
        do { k++; p *= r.next(); } while (p > l && k < 15);
        return k - 1;
    }

    static double scoreWeight(String g) {
        switch (g) {
            case "FW": return 1.0;
            case "MF": return 0.55;
            case "DF": return 0.18;
            default: return 0.01;
        }
    }

    static double assistWeight(String g) {
        switch (g) {
            case "MF": return 1.0;
            case "FW": return 0.7;
            case "DF": return 0.35;
            default: return 0.02;
        }
    }

    static Player pick(List<Player> list, Rng r, boolean assist, String exclude) {
        double total = 0;
        double[] w = new double[list.size()];
        for (int i = 0; i < list.size(); i++) {
            Player p = list.get(i);
            if (p.key.equals(exclude)) continue;
            double ca = Math.max(40, Math.min(400, p.ca));
            w[i] = (assist ? assistWeight(p.group) : scoreWeight(p.group)) * ca * ca;
            total += w[i];
        }
        if (total <= 0) return null;
        double x = r.next() * total;
        for (int i = 0; i < w.length; i++) {
            x -= w[i];
            if (x <= 0 && w[i] > 0) return list.get(i);
        }
        for (int i = w.length - 1; i >= 0; i--) if (w[i] > 0) return list.get(i);
        return null;
    }

    /** Mainkan satu laga. homeXi/awayXi boleh kosong (gol tetap dihitung, tanpa nama pencetak). */
    public static Result play(List<Player> homeXi, List<Player> awayXi, long seed) {
        return play(homeXi, awayXi, seed, null, null);
    }

    /** Sama, dengan taktik tiap sisi (null = netral, hasil identik dengan versi tanpa taktik). */
    public static Result play(List<Player> homeXi, List<Player> awayXi, long seed, Tactics homeT, Tactics awayT) {
        double hs = strength(homeXi), as = strength(awayXi);
        double hx = expectedGoals(hs, as, true), ax = expectedGoals(as, hs, false);
        if (homeT != null) hs *= safeFitness(homeT.fitness);
        if (awayT != null) as *= safeFitness(awayT.fitness);
        if (homeT != null || awayT != null) { hx = expectedGoals(hs, as, true); ax = expectedGoals(as, hs, false); }
        if (homeT != null) { hx *= homeT.atk(hs, as); ax /= homeT.def(hs, as); }
        if (awayT != null) { ax *= awayT.atk(as, hs); hx /= awayT.def(as, hs); }
        if (homeT != null || awayT != null) {
            hx = Math.max(MIN_XG, Math.min(MAX_XG, hx));
            ax = Math.max(MIN_XG, Math.min(MAX_XG, ax));
        }
        Rng r = new Rng(seed);
        int hg = poisson(hx, r), ag = poisson(ax, r);
        List<Goal> goals = new ArrayList<>();
        for (int side = 0; side < 2; side++) {
            List<Player> xi = side == 0 ? homeXi : awayXi;
            int n = side == 0 ? hg : ag;
            for (int i = 0; i < n; i++) {
                int minute = 1 + (int) (r.next() * 90);
                Tactics tt = side == 0 ? homeT : awayT;
                List<Player> pool = xi == null || tt == null || tt.subs.isEmpty() ? xi : Stamina.lineupAt(xi, tt.subs, minute);
                Player s = pool == null || pool.isEmpty() ? null : pick(pool, r, false, null);
                Player a = null;
                if (s != null && r.next() < 0.72) a = pick(pool, r, true, s.key);
                goals.add(new Goal(side, minute, s == null ? null : s.key, a == null ? null : a.key));
            }
        }
        Collections.sort(goals, (x, y) -> x.minute - y.minute);
        return new Result(hg, ag, hx, ax, goals, seed);
    }
}
