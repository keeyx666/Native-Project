package com.keey.x;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Mesin laga per menit untuk laga online realtime (murni Java, tanpa Android).
 *
 * Fungsi murni dari (seed, tim, daftar aksi): kedua HP dan server memakai log aksi yang sama, jadi skor sama persis.
 * Tiap menit tiap sisi punya peluang gol dari harapan gol (MatchEngine.expectedGoals) dikali taktik yang berlaku
 * pada menit itu dan kekuatan 11 pemain yang sedang di lapangan (dikurangi kelelahan). Aksi tidak bisa mengubah menit
 * yang sudah lewat, hanya menit setelahnya.
 */
public final class LiveEngine {
    public static final int MINUTES = 90;

    /** Aksi pelatih: ganti taktik (kind T) atau pergantian pemain (kind S) mulai menit tertentu. */
    public static final class Event {
        public final int minute, side;
        public final boolean isSub;
        public final String formation, style;   // kind T
        public final String outKey;             // kind S (kunci sudah berawalan sisi)
        public final MatchEngine.Player in;     // kind S

        private Event(int minute, int side, boolean isSub, String f, String s, String out, MatchEngine.Player in) {
            this.minute = minute; this.side = side; this.isSub = isSub;
            this.formation = f; this.style = s; this.outKey = out; this.in = in;
        }

        public static Event tactic(int minute, int side, String formation, String style) {
            return new Event(minute, side, false, formation, style, null, null);
        }

        public static Event sub(int minute, int side, String outKey, MatchEngine.Player in) {
            return new Event(minute, side, true, null, null, outKey, in);
        }
    }

    private static final class Side {
        final List<MatchEngine.Player> field = new ArrayList<>();
        final List<Integer> since = new ArrayList<>();
        final Set<String> used = new HashSet<>();
        final Set<String> bench = new HashSet<>();
        String formation, style;
        final double coach;
        int subs;

        Side(List<MatchEngine.Player> xi, List<MatchEngine.Player> bench, Tactics t) {
            for (MatchEngine.Player p : xi) { field.add(p); since.add(0); used.add(p.key); }
            if (bench != null) for (MatchEngine.Player p : bench) this.bench.add(p.key);
            formation = t == null ? Tactics.DEFAULT_FORMATION : t.formation;
            style = t == null ? Tactics.DEFAULT_STYLE : t.style;
            coach = t == null ? 0 : t.coach;
        }

        Tactics tactics() { return new Tactics(formation, style, coach); }

        boolean applySub(Event e, int minute) {
            if (subs >= Stamina.MAX_SUBS || e.in == null || !bench.contains(e.in.key) || used.contains(e.in.key)) return false;
            for (int i = 0; i < field.size(); i++) {
                if (field.get(i).key.equals(e.outKey)) {
                    field.set(i, e.in); since.set(i, minute - 1);
                    used.add(e.in.key); subs++;
                    return true;
                }
            }
            return false;
        }

        double strength(int minute, double drain) {
            if (field.isEmpty()) return MatchEngine.DEFAULT_STRENGTH;
            double s = 0;
            for (int i = 0; i < field.size(); i++) {
                MatchEngine.Player p = field.get(i);
                double ca = Math.max(40, Math.min(400, p.ca));
                s += ca * (1 - Stamina.fatigue(p.group, minute - 1 - since.get(i), drain));
            }
            return s / field.size();
        }
    }

    /** Daftar pemain yang sedang di lapangan pada menit 'minute' (setelah semua aksi sampai menit itu). */
    public static List<MatchEngine.Player> onField(List<MatchEngine.Player> xi, List<MatchEngine.Player> bench, List<Event> events, int side, int minute) {
        Side s = new Side(xi, bench, null);
        for (Event e : events) if (e.side == side && e.isSub && e.minute <= minute) s.applySub(e, e.minute);
        return new ArrayList<>(s.field);
    }

    /** Hitung laga dari menit 1 sampai 'upto' (maks 90) dengan log aksi 'events' (urut menurut waktu terima). */
    public static MatchEngine.Result play(List<MatchEngine.Player> homeXi, List<MatchEngine.Player> homeBench, Tactics homeT,
                                          List<MatchEngine.Player> awayXi, List<MatchEngine.Player> awayBench, Tactics awayT,
                                          long seed, List<Event> events, int upto) {
        Side[] sd = {new Side(homeXi, homeBench, homeT), new Side(awayXi, awayBench, awayT)};
        List<MatchEngine.Goal> goals = new ArrayList<>();
        int[] score = new int[2];
        double[] last = {0, 0};
        int end = Math.max(0, Math.min(MINUTES, upto));
        for (int m = 1; m <= end; m++) {
            for (Event e : events) {
                if (e.minute != m || e.side < 0 || e.side > 1) continue;
                if (e.isSub) sd[e.side].applySub(e, m);
                else { sd[e.side].formation = e.formation; sd[e.side].style = e.style; }
            }
            Tactics ht = sd[0].tactics(), at = sd[1].tactics();
            double hs = sd[0].strength(m, ht.drain()), as = sd[1].strength(m, at.drain());
            double hx = MatchEngine.expectedGoals(hs, as, true), ax = MatchEngine.expectedGoals(as, hs, false);
            hx = hx * ht.atk(hs, as) / at.def(as, hs);
            ax = ax * at.atk(as, hs) / ht.def(hs, as);
            hx = Math.max(MatchEngine.MIN_XG, Math.min(MatchEngine.MAX_XG, hx));
            ax = Math.max(MatchEngine.MIN_XG, Math.min(MatchEngine.MAX_XG, ax));
            last[0] = hx; last[1] = ax;
            for (int side = 0; side < 2; side++) {
                MatchEngine.Rng r = new MatchEngine.Rng(MatchEngine.mix(seed ^ MatchEngine.mix(m * 2L + side)));
                double xg = side == 0 ? hx : ax;
                if (r.next() >= 1 - Math.exp(-xg / MINUTES)) continue;
                List<MatchEngine.Player> pool = sd[side].field;
                MatchEngine.Player scorer = MatchEngine.pick(pool, r, false, null);
                MatchEngine.Player assist = null;
                if (scorer != null && r.next() < 0.72) assist = MatchEngine.pick(pool, r, true, scorer.key);
                goals.add(new MatchEngine.Goal(side, m, scorer == null ? null : scorer.key, assist == null ? null : assist.key));
                score[side]++;
            }
        }
        return new MatchEngine.Result(score[0], score[1], last[0], last[1], goals, seed);
    }
}
