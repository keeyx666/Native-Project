package com.keey.x;

import java.util.ArrayList;
import java.util.List;

/**
 * Simulasi visual laga (murni Java). 1 tick = 1 detik laga, 5400 tick = 90 menit.
 *
 * Skor & pencetak gol TIDAK diacak di sini: diambil dari {@link MatchEngine.Result}. Simulasi ini hanya
 * "memerankan" hasil itu (umpan, rebut bola, tembakan diselamatkan, lalu gol pada menit yang benar).
 * Semua acak memakai seed hasil laga, jadi dua HP yang menonton laga yang sama melihat gerakan yang sama.
 *
 * Koordinat lapangan dinormalkan: x 0..1 (panjang, tuan rumah menyerang ke kanan), y 0..1 (lebar).
 */
public final class LiveMatchSim {
    public static final int TICKS = 5400;
    public static final int N = 22; // 0..10 tuan rumah, 11..21 tamu

    public final float[] x = new float[N], y = new float[N];
    public final float[] px = new float[N], py = new float[N]; // posisi tick sebelumnya (untuk animasi halus)
    public float bx = 0.5f, by = 0.5f, pbx = 0.5f, pby = 0.5f;
    /** Kinematic flight height in metres for the 3D match renderer; zero while grounded. */
    public float ballHeight, previousBallHeight;
    public int tick, homeGoals, awayGoals, owner = -1;
    public String event = "Sepak mula";
    public int eventTick;
    public final String[] label = new String[N];
    /** Info gol terakhir untuk selebrasi: goalSeq naik tiap gol. */
    public int goalSeq, lastScorer = -1, lastAssist = -1, lastGoalMinute;
    public final int[] scored = new int[N];
    public final MatchStats stats = new MatchStats();
    private int passer = -1;
    public final boolean[] keeper = new boolean[N];

    private final float[] baseX = new float[N], baseY = new float[N];
    private final String[] key = new String[N];
    private final double[] ca = new double[N];
    private final MatchEngine.Rng rng;
    private final int[] goalTick, goalSide, goalScorer, goalAssist;
    private int nextGoal;
    private final java.util.Map<String, String> names;

    // bola terbang
    private boolean flying;
    private float fx, fy, tx, ty;
    private int f0, fdur, receiver = -1;
    private float flightPeakMeters;
    private int holdUntil;
    private int pauseUntil;
    private boolean shotOnTarget;

    /** Formasi dasar 4-3-3 tuan rumah (menyerang ke kanan). */
    private static final float[][] SLOTS = {
            {0.05f, 0.50f},
            {0.22f, 0.15f}, {0.20f, 0.38f}, {0.20f, 0.62f}, {0.22f, 0.85f},
            {0.42f, 0.25f}, {0.38f, 0.50f}, {0.42f, 0.75f},
            {0.62f, 0.20f}, {0.66f, 0.50f}, {0.62f, 0.80f}};

    public LiveMatchSim(List<MatchEngine.Player> home, List<MatchEngine.Player> away,
                        MatchEngine.Result result, java.util.Map<String, String> names) {
        this(home, away, result, names, null, null);
    }

    /** homeSlots/awaySlots (11 posisi, lihat Tactics.slots) boleh null = 4-3-3. */
    public LiveMatchSim(List<MatchEngine.Player> home, List<MatchEngine.Player> away,
                        MatchEngine.Result result, java.util.Map<String, String> names,
                        float[][] homeSlots, float[][] awaySlots) {
        this(home, away, result, names, homeSlots, awaySlots, null, null);
    }

    // pergantian pemain (opsional)
    private int[] subTick = new int[0], subSlot = new int[0];
    private MatchEngine.Player[] subIn = new MatchEngine.Player[0];
    private int nextSub;

    private void setSubs(List<Stamina.Sub> homeSubs, List<Stamina.Sub> awaySubs) {
        List<int[]> meta = new ArrayList<>();
        List<MatchEngine.Player> ins = new ArrayList<>();
        for (int side = 0; side < 2; side++) {
            List<Stamina.Sub> l = side == 0 ? homeSubs : awaySubs;
            if (l == null) continue;
            int off = side == 0 ? 0 : 11;
            java.util.Set<Integer> usedSlots = new java.util.HashSet<>();
            java.util.Set<String> usedIncoming = new java.util.HashSet<>();
            for (Stamina.Sub sb : l) {
                if (sb == null || sb.in == null || sb.outKey == null || sb.outKey.trim().isEmpty()) continue;
                if (sb.minute < 1 || sb.minute > 89 || meta.size() >= Stamina.MAX_SUBS * 2) continue;
                int slot = -1;
                for (int i = off; i < off + 11; i++) if (sb.outKey.equals(key[i])) { slot = i; break; }
                if (slot < 0 || usedSlots.contains(slot) || usedIncoming.contains(sb.in.key)) continue;
                // Hindari memasukkan pemain yang sudah berada di lapangan pada tim yang sama.
                boolean alreadyOnPitch = false;
                for (int i = off; i < off + 11; i++) {
                    if (sb.in.key.equals(key[i])) { alreadyOnPitch = true; break; }
                }
                if (alreadyOnPitch) continue;
                meta.add(new int[]{(sb.minute - 1) * 60, slot, ins.size()});
                ins.add(sb.in);
                usedSlots.add(slot);
                usedIncoming.add(sb.in.key);
            }
        }
        java.util.Collections.sort(meta, (a, b) -> a[0] - b[0]);
        subTick = new int[meta.size()];
        subSlot = new int[meta.size()];
        subIn = new MatchEngine.Player[meta.size()];
        for (int k = 0; k < meta.size(); k++) {
            subTick[k] = meta.get(k)[0];
            subSlot[k] = meta.get(k)[1];
            subIn[k] = ins.get(meta.get(k)[2]);
        }
    }

    private void applySubs() {
        while (nextSub < subTick.length && tick >= subTick[nextSub]) {
            int i = subSlot[nextSub];
            MatchEngine.Player in = subIn[nextSub];
            String outName = nameOf(i);
            key[i] = in.key;
            ca[i] = in.ca;
            String nm = names == null ? null : names.get(in.key);
            if (nm != null) label[i] = shortName(nm);
            event = "Pergantian: " + outName + " \u2192 " + nameOf(i);
            eventTick = tick;
            nextSub++;
        }
    }

    public LiveMatchSim(List<MatchEngine.Player> home, List<MatchEngine.Player> away,
                        MatchEngine.Result result, java.util.Map<String, String> names,
                        float[][] homeSlots, float[][] awaySlots,
                        List<Stamina.Sub> homeSubs, List<Stamina.Sub> awaySubs) {
        this.names = names;
        this.rng = new MatchEngine.Rng(result.seed ^ 0x4C495645L);
        place(home, 0, false, homeSlots == null ? SLOTS : homeSlots);
        place(away, 11, true, awaySlots == null ? SLOTS : awaySlots);
        setSubs(homeSubs, awaySubs);
        for (int i = 0; i < N; i++) { x[i] = px[i] = baseX[i]; y[i] = py[i] = baseY[i]; stats.keeper[i] = keeper[i]; }

        int n = result.goals.size();
        goalTick = new int[n];
        goalSide = new int[n];
        goalScorer = new int[n];
        goalAssist = new int[n];
        int last = -100;
        for (int i = 0; i < n; i++) {
            MatchEngine.Goal g = result.goals.get(i);
            int t = Math.max(60, Math.min(TICKS - 30, (g.minute - 1) * 60 + 10 + (int) (rng.next() * 40)));
            if (t < last + 40) t = Math.min(TICKS - 30, last + 40);
            last = t;
            goalTick[i] = t;
            goalSide[i] = g.side;
            int off = g.side == 0 ? 0 : 11;
            goalScorer[i] = indexOf(g.scorer, off, true);
            goalAssist[i] = g.assist == null ? -1 : indexOf(g.assist, off, false);
            if (goalAssist[i] == goalScorer[i]) goalAssist[i] = -1;
        }
        owner = 9; // penyerang tengah tuan rumah
        bx = pbx = 0.5f;
        by = pby = 0.5f;
        holdUntil = 2;
    }

    private void place(List<MatchEngine.Player> team, int off, boolean mirror, float[][] slots) {
        List<MatchEngine.Player> sorted = new ArrayList<>(team == null ? new ArrayList<MatchEngine.Player>() : team);
        java.util.Collections.sort(sorted, (a, b) -> order(a.group) - order(b.group));
        for (int s = 0; s < 11; s++) {
            int i = off + s;
            MatchEngine.Player p = s < sorted.size() ? sorted.get(s) : null;
            key[i] = p == null ? null : p.key;
            ca[i] = p == null ? 100 : p.ca;
            keeper[i] = s == 0;
            String nm = p == null || names == null ? null : names.get(p.key);
            label[i] = nm == null ? String.valueOf(s + 1) : shortName(nm);
            baseX[i] = mirror ? 1f - slots[s][0] : slots[s][0];
            baseY[i] = mirror ? 1f - slots[s][1] : slots[s][1];
        }
    }

    static int order(String g) {
        switch (g) { case "GK": return 0; case "DF": return 1; case "MF": return 2; default: return 3; }
    }

    static String shortName(String n) {
        String formatted = PlayerNames.formatDisplayName(n);
        if (formatted.isEmpty()) return "";
        String[] p = formatted.split("\\s+");
        if (p.length == 0) return "";
        String last = p[p.length - 1];
        String l = last.toLowerCase(java.util.Locale.ROOT).replace(".", "");
        if (p.length > 1 && (l.equals("jr") || l.equals("junior") || l.equals("sr") || l.equals("ii") || l.equals("iii") || l.equals("neto") || l.equals("filho")))
            return p[p.length - 2];
        return last;
    }

    private int indexOf(String k, int off, boolean preferForward) {
        if (k != null) for (int i = off; i < off + 11; i++) if (k.equals(key[i])) return i;
        if (k != null) for (int j = 0; j < subIn.length; j++) if (k.equals(subIn[j].key) && subSlot[j] >= off && subSlot[j] < off + 11) return subSlot[j];
        return off + (preferForward ? 9 : 6);
    }

    public boolean finished() { return tick >= TICKS; }

    public int minute() { return Math.min(90, tick / 60 + 1); }

    public String nameOf(int i) {
        String k = i < 0 ? null : key[i];
        String n = k == null || names == null ? null : names.get(k);
        return n == null ? (i < 0 ? "" : label[i]) : PlayerNames.formatDisplayName(n);
    }

    private static boolean home(int i) { return i < 11; }

    private float attackDir(int i) { return home(i) ? 1f : -1f; }

    // ------------------------------------------------------------------ satu tick

    public void step() {
        if (finished()) return;
        System.arraycopy(x, 0, px, 0, N);
        System.arraycopy(y, 0, py, 0, N);
        pbx = bx;
        pby = by;
        previousBallHeight = ballHeight;
        tick++;
        if (owner >= 0) stats.tick(home(owner) ? 0 : 1);
        applySubs();

        if (tick < pauseUntil) { movePlayers(); return; }

        // skenario gol: 8 detik sebelum gol, bola diberikan ke tim pencetak
        if (nextGoal < goalTick.length) {
            int gt = goalTick[nextGoal];
            int side = goalSide[nextGoal];
            float dir = side == 0 ? 1f : -1f;
            float goalX = side == 0 ? 1f : 0f;
            int sc = goalScorer[nextGoal], as = goalAssist[nextGoal];
            if (tick == gt - 8) {
                int carrier = as >= 0 ? as : sc;
                flying = false;
                owner = carrier;
                bx = clamp(goalX - dir * 0.30f);
                by = 0.3f + (float) rng.next() * 0.4f;
                x[carrier] = bx;
                y[carrier] = by;
                holdUntil = Integer.MAX_VALUE;
            }
            if (tick > gt - 8 && tick < gt) {
                if (tick == gt - 5 && owner != sc) pass(owner, sc, 3);
                if (tick == gt - 2 && owner == sc) { shoot(sc, goalX, 0.44f + (float) rng.next() * 0.12f, 2, true); stats.shot(sc, true); }
                advanceBall();
                movePlayers();
                return;
            }
            if (tick >= gt) {
                if (side == 0) homeGoals++; else awayGoals++;
                stats.goal(sc, as, side);
                goalSeq++;
                lastScorer = sc;
                lastAssist = as;
                lastGoalMinute = minute();
                scored[sc]++;
                event = "GOL! " + nameOf(sc) + (as >= 0 ? " (assist " + nameOf(as) + ")" : "");
                eventTick = tick;
                nextGoal++;
                flying = false;
                bx = goalX;
                by = 0.5f;
                ballHeight = 0f;
                owner = -1;
                pauseUntil = tick + 5;
                kickoffSide = side == 0 ? 1 : 0;
                return;
            }
        }

        if (kickoffSide >= 0) {
            kickoff(kickoffSide);
            kickoffSide = -1;
        }

        if (flying) advanceBall();
        else if (owner >= 0 && tick >= holdUntil) decide(owner);
        else if (owner >= 0) dribble(owner);
        movePlayers();
    }

    private int kickoffSide = -1;

    private void kickoff(int side) {
        for (int i = 0; i < N; i++) { x[i] = baseX[i]; y[i] = baseY[i]; }
        owner = side == 0 ? 9 : 20;
        bx = 0.5f;
        by = 0.5f;
        ballHeight = 0f;
        x[owner] = 0.5f;
        y[owner] = 0.5f;
        holdUntil = tick + 2;
        event = "Sepak mula";
        eventTick = tick;
    }

    private void dribble(int o) {
        ballHeight = 0f;
        x[o] = clamp(x[o] + attackDir(o) * 0.006f);
        bx = x[o] + attackDir(o) * 0.008f;
        by = y[o];
        ballHeight = 0f;
    }

    private void decide(int o) {
        boolean h = home(o);
        double my = ca[o];
        int opp = nearestOpponent(o);
        double oppCa = opp < 0 ? 100 : ca[opp];
        float distOpp = opp < 0 ? 1 : dist(x[o], y[o], x[opp], y[opp]);
        // kehilangan bola bila lawan dekat (dipengaruhi CA)
        double loseP = distOpp < 0.06f ? 0.10 * (oppCa / (my + oppCa)) * 2 : 0.012;
        if (rng.next() < loseP && opp >= 0) {
            stats.tackle(opp, o);
            owner = opp;
            bx = x[opp];
            by = y[opp];
            holdUntil = tick + 1 + (int) (rng.next() * 3);
            event = "Bola direbut " + nameOf(opp);
            eventTick = tick;
            return;
        }
        float ax = h ? x[o] : 1f - x[o];
        if (ax > 0.70f && !keeper[o] && rng.next() < 0.34) {
            // tembakan yang diselamatkan / melebar (gol hanya dari skenario hasil laga)
            boolean onTarget = rng.next() < 0.55;
            shoot(o, h ? 1f : 0f, onTarget ? 0.45f + (float) rng.next() * 0.1f : (rng.next() < 0.5 ? 0.32f : 0.68f), 2, false);
            shotOnTarget = onTarget;
            stats.shot(o, onTarget);
            if (!onTarget && rng.next() < 0.35) stats.corner(h ? 0 : 1);
            event = (onTarget ? "Tembakan " : "Melebar: ") + nameOf(o);
            eventTick = tick;
            return;
        }
        int to = pickTeammate(o);
        if (to >= 0) pass(o, to, 2 + (int) (dist(x[o], y[o], x[to], y[to]) * 14));
    }

    private int pickTeammate(int o) {
        int off = home(o) ? 0 : 11;
        double total = 0;
        double[] w = new double[11];
        for (int k = 0; k < 11; k++) {
            int i = off + k;
            if (i == o) continue;
            float forward = (x[i] - x[o]) * attackDir(o);
            float d = dist(x[o], y[o], x[i], y[i]);
            if (d > 0.45f) continue;
            double v = (keeper[i] ? 0.15 : 1.0) * (1.0 + Math.max(-0.6, forward * 3)) * (0.5 + ca[i] / 300.0);
            w[k] = Math.max(0.01, v);
            total += w[k];
        }
        if (total <= 0) return -1;
        double r = rng.next() * total;
        for (int k = 0; k < 11; k++) {
            r -= w[k];
            if (r <= 0 && w[k] > 0) return off + k;
        }
        return -1;
    }

    private void pass(int from, int to, int dur) {
        stats.pass(from);
        passer = from;
        flying = true;
        fx = bx;
        fy = by;
        tx = x[to] + attackDir(to) * 0.02f;
        ty = y[to];
        f0 = tick;
        fdur = Math.max(1, dur);
        receiver = to;
        float passDxMeters = (tx - fx) * PlayMatch.LEN;
        float passDzMeters = (ty - fy) * PlayMatch.WID;
        float passDistance = (float) Math.sqrt(passDxMeters * passDxMeters + passDzMeters * passDzMeters);
        flightPeakMeters = Math.min(1.8f, 0.18f + passDistance * 0.025f);
        ballHeight = 0f;
        owner = -1;
    }

    private void shoot(int from, float goalX, float goalY, int dur, boolean scripted) {
        flying = true;
        fx = bx;
        fy = by;
        tx = goalX;
        ty = goalY;
        f0 = tick;
        fdur = dur;
        receiver = scripted ? -2 : -3; // -2 = gol (skenario), -3 = tembakan biasa
        float shotDxMeters = (tx - fx) * PlayMatch.LEN;
        float shotDzMeters = (ty - fy) * PlayMatch.WID;
        float shotDistanceMeters = (float) Math.sqrt(shotDxMeters * shotDxMeters + shotDzMeters * shotDzMeters);
        flightPeakMeters = Math.min(2.8f, 0.75f + shotDistanceMeters * 0.035f);
        ballHeight = 0f;
        owner = -1;
    }

    private void advanceBall() {
        if (!flying) {
            if (owner >= 0) dribble(owner);
            return;
        }
        float t = Math.min(1f, (tick - f0) / (float) fdur);
        bx = fx + (tx - fx) * t;
        by = fy + (ty - fy) * t;
        // Deterministic ballistic-shaped arc: endpoints touch the ground and peak occurs at mid-flight.
        ballHeight = Math.max(0f, 4f * flightPeakMeters * t * (1f - t));
        if (t < 1f) return;
        ballHeight = 0f;
        flying = false;
        if (receiver >= 0) {
            // umpan bisa dipotong lawan terdekat penerima (dipengaruhi CA)
            int cut = nearestOpponent(receiver);
            if (cut >= 0 && passer >= 0) {
                double pc = 0.13 * 2 * ca[cut] / (ca[cut] + ca[passer]);
                if (rng.next() < pc) {
                    stats.tackle(cut, -1);
                    owner = cut;
                    bx = x[cut];
                    by = y[cut];
                    holdUntil = tick + 1 + (int) (rng.next() * 2);
                    event = "Umpan dipotong " + nameOf(cut);
                    eventTick = tick;
                    return;
                }
            }
            stats.passDone(passer);
            owner = receiver;
            holdUntil = tick + 1 + (int) (rng.next() * 3);
        } else if (receiver == -3) {
            // tembakan biasa: kiper lawan mengamankan bola
            int gk = bx > 0.5f ? 11 : 0;
            owner = gk;
            bx = x[gk];
            by = y[gk];
            holdUntil = tick + 3;
            if (shotOnTarget) { event = "Diselamatkan " + nameOf(gk); eventTick = tick; stats.save(gk); }
        }
    }

    private void movePlayers() {
        float shift = (bx - 0.5f) * 0.35f;
        for (int i = 0; i < N; i++) {
            float txp, typ;
            if (keeper[i]) {
                txp = baseX[i];
                typ = 0.5f + (by - 0.5f) * 0.25f;
            } else {
                txp = clamp(baseX[i] + shift);
                typ = baseY[i] + (by - 0.5f) * 0.22f;
            }
            if (i == owner) continue;
            boolean chase = owner >= 0 && home(i) != home(owner) && i == nearestOpponent(owner);
            if (chase || (flying && i == receiver)) {
                txp = flying && i == receiver ? tx : bx;
                typ = flying && i == receiver ? ty : by;
            }
            float sp = chase ? 0.012f : 0.008f;
            float dx = txp - x[i], dy = typ - y[i];
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            if (d > sp) { dx = dx / d * sp; dy = dy / d * sp; }
            x[i] = clamp(x[i] + dx);
            y[i] = clamp(y[i] + dy);
        }
        // AI teammates and opponents must not occupy the same physical pitch space.
        SpectatorPlayerContacts.resolveNormalized(x, y);
    }

    private int nearestOpponent(int o) {
        int off = home(o) ? 11 : 0, best = -1;
        float bd = 9;
        for (int i = off; i < off + 11; i++) {
            float d = dist(x[o], y[o], x[i], y[i]);
            if (d < bd) { bd = d; best = i; }
        }
        return best;
    }

    static float dist(float ax, float ay, float bx, float by) {
        float dx = ax - bx, dy = ay - by;
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    static float clamp(float v) { return v < 0.01f ? 0.01f : v > 0.99f ? 0.99f : v; }

    /** Lewati ke akhir (tombol "Hasil"). */
    public void finishNow() {
        while (!finished()) step();
    }
}
