package com.keey.x;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Stamina & pergantian pemain (murni Java).
 *
 * Kelelahan naik tiap menit pemain di lapangan (maks. 25% CA di menit 90; gelandang paling cepat lelah).
 * Pergantian mengganti slot dengan pemain cadangan yang segar. Efeknya ke mesin laga adalah pengali kekuatan
 * RELATIF terhadap rencana otomatis manajer (ganti menit 65/75/85), jadi tanpa rencana hasil laga tidak berubah.
 */
public final class Stamina {
    private Stamina() { }

    /** Satu pergantian: pemain berkunci outKey keluar, pemain "in" masuk pada menit minute. */
    public static final class Sub {
        public final int minute;
        public final String outKey;
        public final MatchEngine.Player in;

        public Sub(int minute, String outKey, MatchEngine.Player in) {
            this.minute = Math.max(1, Math.min(89, minute));
            this.outKey = outKey;
            this.in = in;
        }
    }

    public static final int MAX_SUBS = 5;
    static final double MAX_FATIGUE = 0.25;

    static double perMinute(String group) {
        switch (group) {
            case "GK": return 0.0003;
            case "DF": return 0.0019;
            case "FW": return 0.0023;
            default: return 0.0028;
        }
    }

    /** Kelelahan 0..0,25 setelah 'minutes' menit bermain. */
    public static double fatigue(String group, double minutes, double drain) {
        return Math.min(MAX_FATIGUE, perMinute(group) * drain * Math.max(0, minutes));
    }

    /** Rencana otomatis manajer: menit 65/75/85 mengganti pemain paling cepat lelah dengan cadangan terbaik sekelompok. */
    public static List<Sub> autoPlan(List<MatchEngine.Player> xi, List<MatchEngine.Player> bench) {
        List<Sub> out = new ArrayList<>();
        if (xi == null || bench == null) return out;
        List<MatchEngine.Player> pool = new ArrayList<>(bench);
        List<MatchEngine.Player> cand = new ArrayList<>();
        for (MatchEngine.Player p : xi) if (!"GK".equals(p.group)) cand.add(p);
        Collections.sort(cand, (a, b) -> {
            int c = Double.compare(perMinute(b.group), perMinute(a.group));
            return c != 0 ? c : Double.compare(a.ca, b.ca);
        });
        int[] minutes = {65, 75, 85};
        for (int m = 0; m < minutes.length && m < cand.size(); m++) {
            MatchEngine.Player o = cand.get(m);
            MatchEngine.Player best = null;
            for (MatchEngine.Player b : pool) {
                if ("GK".equals(b.group)) continue;
                boolean same = b.group.equals(o.group);
                boolean bestSame = best != null && best.group.equals(o.group);
                if (best == null || (same && !bestSame) || (same == bestSame && b.ca > best.ca)) best = b;
            }
            if (best == null) break;
            pool.remove(best);
            out.add(new Sub(minutes[m], o.key, best));
        }
        return out;
    }

    /** Susunan di lapangan pada menit tertentu (pergantian yang sudah terjadi diterapkan). */
    public static List<MatchEngine.Player> lineupAt(List<MatchEngine.Player> xi, List<Sub> subs, int minute) {
        if (subs == null || subs.isEmpty()) return xi;
        List<MatchEngine.Player> out = new ArrayList<>(xi);
        List<Sub> sorted = new ArrayList<>(subs);
        Collections.sort(sorted, (a, b) -> a.minute - b.minute);
        for (Sub s : sorted) {
            if (s.minute > minute) break;
            for (int i = 0; i < out.size(); i++) if (out.get(i).key.equals(s.outKey)) { out.set(i, s.in); break; }
        }
        return out;
    }

    /** Rata-rata CA efektif (setelah lelah) sepanjang laga, dibanding rata-rata CA susunan awal. */
    static double ratio(List<MatchEngine.Player> xi, List<Sub> subs, double drain) {
        double mean = 0;
        for (MatchEngine.Player p : xi) mean += Math.max(40, Math.min(400, p.ca));
        mean /= xi.size();
        double total = 0;
        for (MatchEngine.Player p : xi) {
            Sub sub = null;
            if (subs != null) for (Sub s : subs) if (s.outKey.equals(p.key) && (sub == null || s.minute < sub.minute)) sub = s;
            for (int m = 0; m < 90; m++) {
                if (sub != null && m >= sub.minute) {
                    total += Math.max(40, Math.min(400, sub.in.ca)) * (1 - fatigue(sub.in.group, m - sub.minute, drain));
                } else {
                    total += Math.max(40, Math.min(400, p.ca)) * (1 - fatigue(p.group, m, drain));
                }
            }
        }
        return total / (90.0 * xi.size() * mean);
    }

    /**
     * Pengali kekuatan tim dari rencana pergantian + gaya main (drain). 1,0 bila sama dengan rencana otomatis.
     * Dibatasi 0,95..1,05.
     */
    public static double fitness(List<MatchEngine.Player> xi, List<MatchEngine.Player> bench, List<Sub> plan, double drain) {
        if (xi == null || xi.isEmpty()) return 1.0;
        List<Sub> auto = autoPlan(xi, bench);
        double base = ratio(xi, auto, 1.0);
        double mine = ratio(xi, plan == null || plan.isEmpty() ? auto : plan, drain);
        return Math.max(0.95, Math.min(1.05, 1 + 3.0 * (mine / base - 1)));
    }
}
