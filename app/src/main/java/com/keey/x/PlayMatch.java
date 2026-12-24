package com.keey.x;

import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Laga yang dimainkan langsung (tahap 2). Murni Java, logika tetap 60 tick/detik.
 *
 * Satuan meter: lapangan 105 × 68. Tim 0 = tim pemain (menyerang ke kanan, x = 105), tim 1 = CPU.
 * Pemain mengendalikan satu pemain tim 0; sisanya AI. Hasil laga = gol yang benar-benar terjadi.
 * Acak memakai seed (MatchEngine.Rng) supaya laga AI-vs-AI bisa diulang di tes.
 */
public final class PlayMatch {
    public static final float LEN = 105f, WID = 68f, DT = 1f / 60f;
    public static final float GOAL_HALF = 3.66f;
    /** Lama laga nyata (detik) untuk 90 menit. */
    public static final float REAL_SECONDS = 300f;
    public static final int N = 22;

    // ------------------------------------------------------------------ status publik (dibaca View)
    public final float[] x = new float[N], y = new float[N], px = new float[N], py = new float[N];
    public final float[] fx = new float[N], fy = new float[N]; // arah hadap
    public float bx = LEN / 2, by = WID / 2, pbx = bx, pby = by, bvx, bvy;
    /** Ball centre height above the turf (metres), previous render sample, and vertical velocity. */
    public float ballHeight = MatchBallPhysics.BALL_RADIUS;
    public float previousBallHeight = MatchBallPhysics.BALL_RADIUS;
    public float ballVz;
    /** Signed side-spin; airborne Magnus force bends the ball across the pitch. */
    public float ballSpin;
    public int owner = -1, controlled = 9;
    public final int[] score = new int[2];
    public float clock; // detik nyata berjalan
    public String event = "Sepak mula";
    public float eventAt;
    public final String[] label = new String[N];
    public final boolean[] keeper = new boolean[N];
    public boolean finished;
    /** >0 = jeda setelah gol (detik). goalSeq naik tiap gol. */
    public float stoppage;
    public int goalSeq, lastScorer = -1, lastAssist = -1;
    /** Presentation-only celebration state; it advances during the goal stoppage without changing match time. */
    public int celebrationSequence, celebrationPlayer = -1;
    public float celebrationElapsed;
    public final int[] scored = new int[N];
    public final MatchStats stats = new MatchStats();

    public static final int ACTION_NONE = 0;
    public static final int ACTION_PASS = 1;
    public static final int ACTION_SHOT = 2;
    public static final int ACTION_TACKLE = 3;
    public static final int ACTION_SAVE = 4;
    public static final int ACTION_HEADER = 5;
    public static final int ACTION_DIVE = 6;
    public static final int ACTION_CONTACT = 7;
    public int actionSequence, actionPlayer = -1, actionType = ACTION_NONE;
    public float actionElapsed, actionDuration, actionDirection;
    /** The opponent who receives the other half of a shoulder/body collision event. */
    public int contactVictim = -1;
    public float contactVictimElapsed, contactVictimDirection;
    private static final float CONTACT_VICTIM_DURATION = 0.44f;
    private float contactActionCooldown;
    // Statistik per identitas pemain; tidak mengikuti slot ketika terjadi pergantian.
    private final java.util.Map<String, JSONObject> stablePlayerStats = new LinkedHashMap<>();
    private MatchReplay.Recorder replayRecorder;

    /** Gol yang terjadi (untuk ditulis ke save). */
    public static final class GoalLog {
        public final int team, minute;
        public final String scorer, assist;

        GoalLog(int team, int minute, String scorer, String assist) {
            this.team = team;
            this.minute = minute;
            this.scorer = scorer;
            this.assist = assist;
        }
    }

    public final List<GoalLog> goals = new ArrayList<>();

    // ------------------------------------------------------------------ input pemain
    public float inX, inY;          // stik -1..1
    public boolean inSprint;
    private boolean passPressed, shootPressed, switchPressed;
    private float idle = 99f;        // detik tanpa input → pemain dikendalikan AI
    /** Monotonic fixed-step match timeline; independent from user-input idle timeout. */
    private int simulationTickCounter;

    public void pressPass() { passPressed = true; idle = 0; }

    public void pressShoot() { shootPressed = true; idle = 0; }

    public void pressSwitch() { switchPressed = true; idle = 0; }

    public void setStick(float sx, float sy) {
        float m = (float) Math.sqrt(sx * sx + sy * sy);
        if (m > 1f) { sx /= m; sy /= m; }
        inX = sx;
        inY = sy;
        if (m > 0.15f) idle = 0;
    }

    // ------------------------------------------------------------------ internal
    private final String[] key = new String[N];
    private final float[] ca = new float[N];
    private final MatchPlayerProfile[] profiles = new MatchPlayerProfile[N];
    private final float[] baseX = new float[N], baseY = new float[N];
    private final float[] vx = new float[N], vy = new float[N];
    private final float[] cooldown = new float[N];
    private final int[] defensiveMarks = new int[N];
    private final boolean[] markedOpponents = new boolean[11];
    private final MatchEngine.Rng rng;
    private final java.util.Map<String, String> names;
    private int lastTouch = -1, lastPasser = -1, intended = -1;
    private float lastPassAt = -99f, aiThink;
    private final boolean[] offsideAtPass = new boolean[N];
    private int offsideTeam = -1;
    private boolean shotLive; // bola sedang ditembak ke gawang
    private int shotBy = -1;
    private boolean savedChecked;
    private int kickoffTeam = -1;
    private boolean halfDone;

    // ---- taktik, stamina & pergantian (tim 0 = timmu)
    public final Tactics tactics;
    /** Match officials are part of the deterministic world state, but never influence player input. */
    public final MatchOfficials officials = new MatchOfficials();
    private final String[] group = new String[N];
    private final float[] entered = new float[N]; // menit pemain masuk lapangan
    private final java.util.List<Stamina.Sub> subPlan = new java.util.ArrayList<>();
    private int subIdx;
    public int subsMade;
    private float pushAtk = 7f, pushDef = -3f, passProb = 0.22f, shotRange = 24f, chaseBoost = 1f;
    private MatchAiTactics.Plan homePlan = MatchAiTactics.forState(1, 0, 0);
    private MatchAiTactics.Plan cpuPlan = MatchAiTactics.forState(1, 0, 0);
    private int cpuPlanMinute = -1, cpuPlanGoalsFor = -1, cpuPlanGoalsAgainst = -1;

    private static final float[][] SLOTS = {
            {0.05f, 0.50f},
            {0.24f, 0.15f}, {0.21f, 0.38f}, {0.21f, 0.62f}, {0.24f, 0.85f},
            {0.42f, 0.28f}, {0.38f, 0.50f}, {0.42f, 0.72f},
            {0.60f, 0.18f}, {0.64f, 0.50f}, {0.60f, 0.82f}};

    public PlayMatch(List<MatchEngine.Player> mine, List<MatchEngine.Player> cpu, java.util.Map<String, String> names, long seed) {
        this(mine, cpu, names, seed, null, null);
    }

    /**
     * @param t     taktik timmu (null = netral): formasi, gaya main, bonus coaching, rencana pergantian
     * @param bench cadangan timmu untuk pergantian otomatis bila tidak ada rencana (boleh null)
     */
    public PlayMatch(List<MatchEngine.Player> mine, List<MatchEngine.Player> cpu, java.util.Map<String, String> names, long seed,
                     Tactics t, List<MatchEngine.Player> bench) {
        this.names = names;
        this.rng = new MatchEngine.Rng(seed ^ 0x504C4159L);
        this.tactics = t == null ? Tactics.neutral() : t;
        place(mine, 0, false, playSlots(tactics.formation));
        place(cpu, 11, true, SLOTS);
        float coach = (float) tactics.coachBonus();
        for (int i = 0; i < 11; i++) ca[i] *= coach;
        applyStyle(tactics.style);
        if (tactics.subs != null && !tactics.subs.isEmpty()) subPlan.addAll(tactics.subs);
        else if (bench != null && !bench.isEmpty()) subPlan.addAll(Stamina.autoPlan(mine, bench));
        java.util.Collections.sort(subPlan, (x, y) -> x.minute - y.minute);
        for (int i = 0; i < N; i++) stats.keeper[i] = keeper[i];
        kickoff(0);
        officials.update(this);
        event = "Sepak mula";
    }

    private void place(List<MatchEngine.Player> team, int off, boolean mirror, float[][] slots) {
        List<MatchEngine.Player> sorted = new ArrayList<>(team == null ? new ArrayList<MatchEngine.Player>() : team);
        java.util.Collections.sort(sorted, (a, b) -> LiveMatchSim.order(a.group) - LiveMatchSim.order(b.group));
        for (int s = 0; s < 11; s++) {
            int i = off + s;
            MatchEngine.Player p = s < sorted.size() ? sorted.get(s) : null;
            key[i] = p == null ? null : p.key;
            group[i] = p == null ? (s == 0 ? "GK" : "MF") : p.group;
            ca[i] = p == null ? 110f : (float) Math.max(60, Math.min(260, p.ca));
            profiles[i] = p == null || p.profile == null ? MatchPlayerProfile.EMPTY : p.profile;
            keeper[i] = s == 0;
            String nm = p == null || names == null ? null : names.get(p.key);
            label[i] = nm == null ? String.valueOf(s + 1) : LiveMatchSim.shortName(nm);
            baseX[i] = (mirror ? 1f - slots[s][0] : slots[s][0]) * LEN;
            baseY[i] = (mirror ? 1f - slots[s][1] : slots[s][1]) * WID;
        }
    }

    /**
     * Posisi formasi untuk fisika Main sendiri. 4-3-3 = SLOTS yang sudah disetel (seimbang dengan CPU);
     * formasi lain memakai proporsi yang sama (lini tengah tidak terlalu melebar).
     */
    static float[][] playSlots(String formation) {
        if (formation == null || "4-3-3".equals(formation)) return SLOTS;
        String[] p = formation.split("-");
        int df, fw;
        try { df = Integer.parseInt(p[0]); fw = Integer.parseInt(p[p.length - 1]); } catch (RuntimeException e) { return SLOTS; }
        java.util.List<float[]> out = new java.util.ArrayList<>();
        out.add(new float[]{0.05f, 0.50f});
        float[][] dfs = df == 3 ? new float[][]{{0.21f, 0.27f}, {0.20f, 0.50f}, {0.21f, 0.73f}}
                : df == 5 ? new float[][]{{0.27f, 0.12f}, {0.21f, 0.31f}, {0.20f, 0.50f}, {0.21f, 0.69f}, {0.27f, 0.88f}}
                : new float[][]{{0.24f, 0.15f}, {0.21f, 0.38f}, {0.21f, 0.62f}, {0.24f, 0.85f}};
        for (float[] d : dfs) out.add(d);
        if (p.length == 4) { // 4-2-3-1: dua gelandang bertahan + tiga gelandang serang
            out.add(new float[]{0.36f, 0.38f});
            out.add(new float[]{0.36f, 0.62f});
            out.add(new float[]{0.50f, 0.25f});
            out.add(new float[]{0.52f, 0.50f});
            out.add(new float[]{0.50f, 0.75f});
        } else {
            int mf = 10 - df - fw;
            float[] ys = mf == 5 ? new float[]{0.15f, 0.32f, 0.50f, 0.68f, 0.85f}
                    : mf == 4 ? new float[]{0.18f, 0.40f, 0.60f, 0.82f}
                    : mf == 3 ? new float[]{0.28f, 0.50f, 0.72f} : new float[]{0.38f, 0.62f};
            for (int i = 0; i < ys.length; i++) {
                boolean edge = i == 0 || i == ys.length - 1;
                out.add(new float[]{edge ? 0.42f : 0.38f, ys[i]});
            }
        }
        float[][] fws = fw == 1 ? new float[][]{{0.66f, 0.50f}} : fw == 2 ? new float[][]{{0.63f, 0.38f}, {0.63f, 0.62f}}
                : new float[][]{{0.60f, 0.18f}, {0.64f, 0.50f}, {0.60f, 0.82f}};
        for (float[] d : fws) out.add(d);
        if (out.size() != 11) return SLOTS;
        return out.toArray(new float[11][]);
    }

    /** Gaya main timmu mengubah perilaku AI rekan setim (CPU tetap netral). */
    private void applyStyle(String style) {
        switch (style) {
            case "Menyerang": pushAtk = 10f; pushDef = -1f; passProb = 0.18f; shotRange = 27f; chaseBoost = 1.05f; break;
            case "Bertahan": pushAtk = 4f; pushDef = -7f; passProb = 0.22f; shotRange = 22f; break;
            case "Serang balik": pushAtk = 9f; pushDef = -6f; passProb = 0.12f; shotRange = 25f; break;
            case "Penguasaan bola": pushAtk = 7f; pushDef = -3f; passProb = 0.38f; shotRange = 20f; break;
            default: break;
        }
    }

    /** Kelelahan dipengaruhi daya tahan dan skill mental milik pemain, bukan CA saja. */
    public float fatigue(int i) {
        double matchMinute = clock / REAL_SECONDS * 90.0;
        double mins = Math.max(0, matchMinute - entered[i]);
        float base = (float) Stamina.fatigue(group[i] == null ? "MF" : group[i],
                mins, team(i) == 0 ? tactics.drain() : 1.0);
        float resistance = clamp(1.22f - attribute(i, 40) * 0.004f, 0.82f, 1.18f);
        if (hasSkill(i, "fightingSpirit")) resistance *= 0.94f;
        if (hasSkill(i, "willPower")) resistance *= 0.96f;
        if (hasSkill(i, "captaincy")) resistance *= 0.985f;
        if (hasSkill(i, "superSub") && matchMinute >= 60.0 && matchMinute - entered[i] <= 30.0)
            resistance *= 0.88f;
        return clamp(base * resistance, 0f, 0.35f);
    }

    /** CA efektif setelah kelelahan. */
    private float effCa(int i) { return ca[i] * (1f - fatigue(i)); }

    /** Nilai parameter memakai indeks resmi GameData; profil lama tetap mendapat baseline netral. */
    private int attribute(int player, int parameterIndex) {
        return profiles[player].attribute(parameterIndex, 65);
    }

    private float effectiveAttribute(int player, int parameterIndex) {
        return attribute(player, parameterIndex) * (1f - fatigue(player) * 0.58f);
    }

    private boolean hasSkill(int player, String key) {
        return profiles[player].hasSkill(key);
    }

    private int attackStyle(int player) { return profiles[player].attackStyle; }
    int motionStyle(int player) { return player < 0 || player >= N ? 0 : profiles[player].movementStyle; }
    int hairStyle(int player) { return player < 0 || player >= N ? -1 : profiles[player].hairStyle; }
    int sleeveStyle(int player) { return player < 0 || player >= N ? -1 : profiles[player].sleeveStyle; }
    int socksStyle(int player) { return player < 0 || player >= N ? -1 : profiles[player].socksStyle; }
    int kitPrimaryColor(int player) { return player < 0 || player >= N ? 0 : profiles[player].kitPrimaryColor; }
    int kitSecondaryColor(int player) { return player < 0 || player >= N ? 0 : profiles[player].kitSecondaryColor; }
    int bootColor(int player) { return player < 0 || player >= N ? 0 : profiles[player].bootColor; }
    private int defenceStyle(int player) { return profiles[player].defenceStyle; }

    float tackleQuality(int player) {
        float quality = 0.78f + effectiveAttribute(player, 24) * 0.0022f
                + effectiveAttribute(player, 26) * 0.0017f
                + effectiveAttribute(player, 25) * 0.0008f;
        if (hasSkill(player, "slidingTackle")) quality += 0.08f;
        if (hasSkill(player, "longReachTackle")) quality += 0.06f;
        if (hasSkill(player, "powerTackle")) quality += 0.08f;
        if (hasSkill(player, "interception")) quality += 0.04f;
        if (hasSkill(player, "blocker") || hasSkill(player, "fortress")) quality += 0.03f;
        if (hasSkill(player, "gamesmanship")) quality += 0.025f;
        if (defenceStyle(player) == 9 || defenceStyle(player) == 31) quality += 0.06f;
        return clamp(quality, 0.72f, 1.38f);
    }

    float ballRetention(int player) {
        float quality = 0.78f + effectiveAttribute(player, 18) * 0.0017f
                + effectiveAttribute(player, 19) * 0.0017f
                + effectiveAttribute(player, 36) * 0.0012f
                + effectiveAttribute(player, 35) * 0.0008f;
        if (hasSkill(player, "stepOnSkillControl") || hasSkill(player, "doubleTouch")
                || hasSkill(player, "magneticFeet") || hasSkill(player, "momentumDribbling")
                || hasSkill(player, "mazingRun") || hasSkill(player, "trickster")
                || hasSkill(player, "scissorsFeint") || hasSkill(player, "flipFlap")
                || hasSkill(player, "marseilleTurn") || hasSkill(player, "cutBehindTurn")
                || hasSkill(player, "crossOverTurn") || hasSkill(player, "hellTrick")
                || hasSkill(player, "tapTrick") || hasSkill(player, "scotchMove")
                || hasSkill(player, "sombrero") || hasSkill(player, "improviser")) quality += 0.10f;
        if (hasSkill(player, "fightingSpirit") || hasSkill(player, "willPower")
                || hasSkill(player, "captaincy")) quality += 0.025f;
        return clamp(quality, 0.72f, 1.42f);
    }

    /** Forward/back-line and lane tendencies from the player's KeeyX attacking style ID. */
    float attackStylePush(int player) {
        boolean forward = "FW".equals(group[player]);
        boolean defender = "DF".equals(group[player]);
        switch (attackStyle(player)) {
            case 1: case 3: case 6: case 10:
                return forward ? 3.0f : 1.2f; // Goal Poacher / Fox / Hole Player / Extra Frontman
            case 2: return forward ? -1.6f : 0.4f; // Dummy Runner drops to make room
            case 5: case 14: case 20:
                return forward ? -2.6f : -1.2f; // Classic No.10 / Creative Playmaker / Orchestrator
            case 7: return 1.8f; // Box-to-Box
            case 8: return -3.4f; // Anchor Man
            case 11: return defender ? 3.4f : 0.8f; // Offensive Full-back
            case 12: return defender ? -2.0f : -0.4f; // Defensive Full-back
            case 13: return forward ? -2.8f : -0.8f; // Deep-lying Forward
            case 15: return -1.8f; // Build Up
            case 21: return defender ? 2.8f : 1.0f; // Full-back Finisher
            default: return 0f;
        }
    }

    private boolean attackingRunStyle(int player, int possession, int side) {
        return possession == side && (hasSkill(player, "incisiveRun")
                || hasSkill(player, "attackingSurge") || hasSkill(player, "attackTrigger"));
    }

    float attackStyleLaneShift(int player) {
        int style = attackStyle(player);
        float side = Math.signum(baseY[player] - WID * 0.5f);
        if (style == 4 || style == 18 || style == 19) return side * 2.6f; // Winger / Roaming / Cross Specialist
        if (style == 5 || style == 14 || style == 20 || style == 13) return -side * 1.6f;
        return 0f;
    }

    /** Defensive line-height tendency from the player's KeeyX defensive style ID. */
    float defenceStylePush(int player) {
        switch (defenceStyle(player)) {
            case 9: return 2.2f; // The Destroyer steps toward the ball
            case 23: return 1.0f; // Press Back
            case 24: return 1.8f; // Front Line Pressure
            case 25: return 0.8f; // Front Line Poacher screens lanes without charging the carrier
            case 26: return 3.4f; // Attack Outlet stays high for the first counter pass
            case 27: return 1.3f; // All-Action Defender
            case 28: return 0.7f; // Pass Disruptor
            case 29: return -1.2f; // Covering Role
            case 30: return 3.2f; // High-line Master
            case 31: return 0.8f; // Tough Marker
            case 32: return -2.8f; // Deep Defender
            default: return 0f;
        }
    }

    float defenceStyleLaneShift(int player) {
        int style = defenceStyle(player);
        if (style == 25) {
            // Front Line Poacher narrows toward central build-up lanes rather than
            // following an individual opponent all the way out of the front line.
            return (WID * 0.5f - baseY[player]) * 0.10f;
        }
        if (style == 28 || style == 29) {
            return (WID * 0.5f - baseY[player]) * 0.08f;
        }
        if (style == 30 || style == 32) {
            return (WID * 0.5f - baseY[player]) * 0.035f;
        }
        return 0f;
    }

    float pressingMultiplier(int player) {
        float value = 1f;
        int style = defenceStyle(player);
        if (style == 9 || style == 24) value += 0.10f;       // The Destroyer / Front Line Pressure
        else if (style == 23 || style == 27 || style == 28) value += 0.05f;
        if (style == 25) value -= 0.04f; // Screens the lane instead of sprinting at the carrier
        if (style == 26) value -= 0.22f; // Conserves energy while holding the advanced outlet
        if (hasSkill(player, "shadowHunt")) value += 0.07f;
        if (hasSkill(player, "trackBack")) value += 0.04f;
        if (hasSkill(player, "attackTrigger")) value += 0.035f;
        return clamp(value, 0.78f, 1.28f);
    }

    private void applySubs() {
        while (subIdx < subPlan.size() && minute() >= subPlan.get(subIdx).minute && subsMade < Stamina.MAX_SUBS) {
            Stamina.Sub sb = subPlan.get(subIdx++);
            int i = -1;
            for (int k = 0; k < 11; k++) if (sb.outKey.equals(key[k])) i = k;
            if (i < 0 || sb.in == null) continue;
            String outName = nameOf(i);
            recordPlayerMinutes(i, Math.max(0, minute() - (int) entered[i]));
            // MatchStats counters are indexed by field slot. Hide this slot's rating
            // because it would otherwise combine the outgoing and incoming players.
            stats.ratingReliable[i] = false;
            key[i] = sb.in.key;
            group[i] = sb.in.group;
            ca[i] = (float) Math.max(60, Math.min(260, sb.in.ca)) * (float) tactics.coachBonus();
            profiles[i] = sb.in.profile == null ? MatchPlayerProfile.EMPTY : sb.in.profile;
            String nm = names == null ? null : names.get(sb.in.key);
            label[i] = nm == null ? label[i] : LiveMatchSim.shortName(nm);
            entered[i] = minute();
            subsMade++;
            event = "Pergantian: " + outName + " \u2192 " + nameOf(i);
            eventAt = clock;
        }
    }


    void recordPlayerStat(int slot, String stat) {
        if (slot < 0 || slot >= N || key[slot] == null || key[slot].trim().isEmpty()) return;
        try {
            JSONObject counters = stablePlayerStats.get(team(slot) + ":" + key[slot]);
            if (counters == null) { counters = new JSONObject(); stablePlayerStats.put(team(slot) + ":" + key[slot], counters); }
            attachHistoricalPlayerName(counters, key[slot], slot);
            counters.put(stat, counters.optInt(stat, 0) + 1);
        } catch (JSONException ignored) { /* In-memory counter keys are fixed constants. */ }
    }

    private void recordPlayerMinutes(int slot, int minutes) {
        if (slot < 0 || slot >= N || key[slot] == null || key[slot].trim().isEmpty() || minutes <= 0) return;
        try {
            String scoped = team(slot) + ":" + key[slot];
            JSONObject counters = stablePlayerStats.get(scoped);
            if (counters == null) { counters = new JSONObject(); stablePlayerStats.put(scoped, counters); }
            attachHistoricalPlayerName(counters, key[slot], slot);
            counters.put("minutes_played", counters.optInt("minutes_played", 0) + minutes);
        } catch (JSONException ignored) { /* In-memory counter keys are fixed constants. */ }
    }

    private void attachHistoricalPlayerName(JSONObject counters, String rawKey, int slot)
            throws JSONException {
        if (counters.has("display_name")) return;
        String fullName = names == null ? null : names.get(rawKey);
        if ((fullName == null || fullName.trim().isEmpty())
                && slot >= 0 && slot < N) fullName = label[slot];
        if (fullName != null && !fullName.trim().isEmpty())
            counters.put("display_name", fullName.trim());
    }

    /** Statistik aktual yang diambil saat laga selesai; key pemain dibatasi dengan ID tim. */
    public JSONObject statisticsSnapshot(long team0Id, long team1Id, boolean team0IsHome) throws JSONException {
        int h = team0IsHome ? 0 : 1, a = 1 - h;
        JSONObject teams = new JSONObject()
                .put("possession_home_ticks", stats.possession[h])
                .put("possession_away_ticks", stats.possession[a])
                .put("shots_home", stats.shots[h]).put("shots_away", stats.shots[a])
                .put("on_target_home", stats.onTarget[h]).put("on_target_away", stats.onTarget[a])
                .put("passes_home", stats.passes[h]).put("passes_away", stats.passes[a])
                .put("passes_completed_home", stats.passesDone[h]).put("passes_completed_away", stats.passesDone[a])
                .put("tackles_home", stats.tackles[h]).put("tackles_away", stats.tackles[a])
                .put("saves_home", stats.saves[h]).put("saves_away", stats.saves[a])
                .put("corners_home", stats.corners[h]).put("corners_away", stats.corners[a])
                .put("goals_home", stats.goals[h]).put("goals_away", stats.goals[a]);
        JSONObject players = new JSONObject();
        for (java.util.Map.Entry<String, JSONObject> entry : stablePlayerStats.entrySet()) {
            String scopedKey = entry.getKey();
            int sep = scopedKey.indexOf(':');
            int side = Integer.parseInt(scopedKey.substring(0, sep));
            String rawKey = scopedKey.substring(sep + 1);
            long teamId = side == 0 ? team0Id : team1Id;
            JSONObject counters = new JSONObject(entry.getValue().toString());
            attachHistoricalPlayerName(counters, rawKey, -1);
            players.put(MatchEventIdentity.key(teamId, rawKey), counters);
        }
        // Tambahkan durasi pemain yang masih berada di lapangan ke salinan snapshot (idempotent).
        for (int slot = 0; slot < N; slot++) {
            if (key[slot] == null || key[slot].trim().isEmpty()) continue;
            String rawKey = key[slot];
            long teamId = team(slot) == 0 ? team0Id : team1Id;
            String stableKey = MatchEventIdentity.key(teamId, rawKey);
            JSONObject counters = players.optJSONObject(stableKey);
            if (counters == null) { counters = new JSONObject(); players.put(stableKey, counters); }
            attachHistoricalPlayerName(counters, rawKey, slot);
            counters.put("minutes_played", counters.optInt("minutes_played", 0)
                    + Math.max(0, minute() - (int) entered[slot]));
        }
        JSONObject provenance = new JSONObject()
                .put("team_stats", MatchStatsSnapshot.ACTUAL)
                .put("player_stats", MatchStatsSnapshot.ACTUAL)
                .put("xg", MatchStatsSnapshot.UNAVAILABLE);
        return new JSONObject().put("team_stats", teams).put("player_stats", players)
                .put("provenance", provenance);
    }

    public String nameOf(int i) {
        String k = i < 0 ? null : key[i];
        String n = k == null || names == null ? null : names.get(k);
        return n == null ? (i < 0 ? "" : label[i]) : n;
    }

    public String keyOf(int i) { return i < 0 ? null : key[i]; }

    /** Last player to touch the ball; package-scoped for deterministic match officials. */
    int lastTouchPlayer() { return lastTouch; }

    public int minute() { return Math.min(90, 1 + (int) (clock / REAL_SECONDS * 90f)); }

    /** Absolute fixed-step tick including stoppage time; match clock itself can pause. */
    int simulationTick() { return simulationTickCounter; }

    /** Advance the deterministic AI simulation to full-time, including all stoppage periods. */
    public void finishNow() {
        int regulationTicks = (int) Math.ceil(REAL_SECONDS / DT);
        int maxTicks = regulationTicks * 2 + 8; // bound also covers 2s half-time and goal celebrations
        int guard = 0;
        while (!finished && guard++ < maxTicks) step();
        if (!finished) throw new IllegalStateException("Simulasi pertandingan tidak mencapai peluit akhir.");
    }

    static int team(int i) { return i < 11 ? 0 : 1; }

    private static float dir(int t) { return t == 0 ? 1f : -1f; }

    private void kickoff(int t) {
        clearOffsideSnapshot();
        celebrationPlayer = -1;
        celebrationElapsed = 0f;
        actionPlayer = -1;
        actionType = ACTION_NONE;
        actionElapsed = actionDuration = 0f;
        for (int i = 0; i < N; i++) {
            // separuh lapangan sendiri saat sepak mula
            float bxp = baseX[i];
            if (team(i) == 0) bxp = Math.min(bxp, LEN / 2 - 1.5f); else bxp = Math.max(bxp, LEN / 2 + 1.5f);
            x[i] = px[i] = bxp;
            y[i] = py[i] = baseY[i];
            vx[i] = vy[i] = 0;
            fx[i] = dir(team(i));
            fy[i] = 0;
        }
        int taker = t == 0 ? 9 : 20;
        x[taker] = px[taker] = LEN / 2 - dir(t) * 0.6f;
        y[taker] = py[taker] = WID / 2;
        bx = pbx = LEN / 2;
        by = pby = WID / 2;
        bvx = bvy = ballVz = 0;
        ballSpin = 0f;
        ballHeight = previousBallHeight = MatchBallPhysics.BALL_RADIUS;
        owner = taker;
        lastTouch = taker;
        lastPasser = -1;
        shotLive = false;
        aiThink = 0.6f;
        if (t == 0) controlled = taker;
        event = "Sepak mula";
        eventAt = clock;
    }

    void triggerAction(int player, int type, float duration) {
        triggerAction(player, type, duration, 0f);
    }

    void triggerAction(int player, int type, float duration, float lateralDirection) {
        if (player < 0 || player >= N || type <= ACTION_NONE || type > ACTION_CONTACT) return;
        actionSequence++;
        actionPlayer = player;
        actionType = type;
        actionElapsed = 0f;
        actionDuration = clamp(duration, 0.1f, 1.5f);
        actionDirection = clamp(Float.isFinite(lateralDirection) ? lateralDirection : 0f, -1f, 1f);
    }

    void advanceAction() {
        if (actionPlayer >= 0 && actionType != ACTION_NONE) {
            actionElapsed = Math.min(actionDuration, actionElapsed + DT);
            if (actionElapsed >= actionDuration) {
                actionPlayer = -1;
                actionType = ACTION_NONE;
                actionElapsed = 0f;
                actionDuration = 0f;
                actionDirection = 0f;
            }
        }
        if (contactVictim >= 0) {
            contactVictimElapsed = Math.min(CONTACT_VICTIM_DURATION,
                    contactVictimElapsed + DT);
            if (contactVictimElapsed >= CONTACT_VICTIM_DURATION) {
                contactVictim = -1;
                contactVictimElapsed = 0f;
                contactVictimDirection = 0f;
            }
        }
    }

    // ------------------------------------------------------------------ satu tick

    void setReplayRecorder(MatchReplay.Recorder recorder) {
        replayRecorder = recorder;
        if (replayRecorder != null) replayRecorder.capture(this);
    }

    public void step() {
        if (finished) return;
        stepInternal();
        if (replayRecorder != null) replayRecorder.capture(this);
    }

    private void stepInternal() {
        if (finished) return;
        simulationTickCounter++;
        System.arraycopy(x, 0, px, 0, N);
        System.arraycopy(y, 0, py, 0, N);
        pbx = bx;
        pby = by;
        previousBallHeight = ballHeight;
        idle += DT;
        for (int i = 0; i < N; i++) if (cooldown[i] > 0) cooldown[i] -= DT;
        contactActionCooldown = Math.max(0f, contactActionCooldown - DT);
        advanceAction();

        if (stoppage > 0) {
            if (celebrationPlayer >= 0 && celebrationSequence == goalSeq) {
                celebrationElapsed = Math.min(3.0f, celebrationElapsed + DT);
            }
            stoppage -= DT;
            if (stoppage <= 0) {
                if (kickoffTeam >= 0) { kickoff(kickoffTeam); kickoffTeam = -1; }
            }
            clearPresses();
            return;
        }
        clock += DT;
        if (owner >= 0) stats.tick(team(owner));
        applySubs();
        if (!halfDone && clock >= REAL_SECONDS / 2) {
            halfDone = true;
            event = "Babak pertama selesai";
            eventAt = clock;
            stoppage = 2f;
            kickoffTeam = 1;
            return;
        }
        if (clock >= REAL_SECONDS) {
            finished = true;
            event = "Peluit akhir";
            eventAt = clock;
            return;
        }

        updateCpuTactics();
        userInput();
        aiTeams();
        movePlayers();
        moveBall();
        officials.update(this);
        clearPresses();
    }

    /** Refresh the opponent's autonomous plan only when the minute or score changes. */
    private void updateCpuTactics() {
        int currentMinute = minute();
        int goalsFor = score[1];
        int goalsAgainst = score[0];
        if (currentMinute == cpuPlanMinute && goalsFor == cpuPlanGoalsFor
                && goalsAgainst == cpuPlanGoalsAgainst) return;
        cpuPlanMinute = currentMinute;
        cpuPlanGoalsFor = goalsFor;
        cpuPlanGoalsAgainst = goalsAgainst;
        MatchAiTactics.Pair plans = MatchAiTactics.forTeams(currentMinute, score[0], score[1]);
        MatchAiTactics.Plan selectedHomeStyle = new MatchAiTactics.Plan(
                pushAtk, pushDef, passProb, shotRange, chaseBoost);
        homePlan = MatchAiTactics.combine(selectedHomeStyle, plans.home);
        cpuPlan = plans.away;
    }

    private void clearPresses() {
        passPressed = shootPressed = switchPressed = false;
    }

    private boolean userActive() { return idle < 1.5f; }

    // ------------------------------------------------------------------ input pemain

    private void userInput() {
        if (switchPressed && owner != controlled) controlled = nearestOfTeam(0, bx, by, true, -1);
        if (owner >= 0 && team(owner) == 0 && owner != controlled) controlled = owner;
        if (!userActive()) return;
        int c = controlled;
        if (owner == c) {
            if (passPressed) { userPass(c); return; }
            if (shootPressed) { shoot(c, inY); return; }
        } else {
            if (passPressed && owner >= 0 && team(owner) == 1) controlled = nearestOfTeam(0, bx, by, true, -1);
            if (shootPressed && cooldown[c] <= 0) slide(c);
        }
    }

    private void userPass(int c) {
        float dx = inX, dy = inY;
        if (dx * dx + dy * dy < 0.05f) { dx = fx[c]; dy = fy[c]; }
        float m = (float) Math.sqrt(dx * dx + dy * dy);
        if (m < 1e-3f) { dx = 1; dy = 0; m = 1; }
        dx /= m;
        dy /= m;
        int best = -1;
        float bs = -9;
        for (int i = 0; i < 11; i++) {
            if (i == c) continue;
            float ox = x[i] - x[c], oy = y[i] - y[c];
            float d = (float) Math.sqrt(ox * ox + oy * oy);
            if (d < 2f || d > 45f) continue;
            float cos = (ox * dx + oy * dy) / d;
            float s = cos * 2.2f - d / 30f - (keeper[i] ? 1f : 0f);
            if (s > bs) { bs = s; best = i; }
        }
        if (best < 0) best = nearestOfTeam(0, x[c] + dx * 15, y[c] + dy * 15, true, c);
        pass(c, best, 0.6f);
    }

    // ------------------------------------------------------------------ AI

    private void aiTeams() {
        aiThink -= DT;
        if (owner >= 0 && (team(owner) == 1 || owner != controlled || !userActive()) && aiThink <= 0) {
            aiThink = 0.35f + (float) rng.next() * 0.55f;
            aiCarrier(owner);
        }
        // tekel otomatis pemain AI yang dekat pembawa bola
        if (owner >= 0) {
            int t = team(owner);
            for (int i = (t == 0 ? 11 : 0), e = i + 11; i < e; i++) {
                if (keeper[i] || cooldown[i] > 0) continue;
                if (i == controlled && userActive()) continue;
                float d = dist(x[i], y[i], x[owner], y[owner]);
                if (d < 1.3f) {
                    float ci = effCa(i) * tackleQuality(i);
                    float co = effCa(owner) * ballRetention(owner);
                    float rate = 1.1f * 2f * ci * ci / (ci * ci + co * co);
                    if (rng.next() < rate * DT) { steal(i, "Bola direbut "); break; }
                }
            }
        }
    }

    private void aiCarrier(int o) {
        int t = team(o);
        float gx = t == 0 ? LEN : 0f;
        float dGoal = dist(x[o], y[o], gx, WID / 2);
        int opp = nearestOfTeam(1 - t, x[o], y[o], false, -1);
        float pressure = opp < 0 ? 99 : dist(x[o], y[o], x[opp], y[opp]);
        float finishing = effectiveAttribute(o, 20);
        float awareness = effectiveAttribute(o, 14);
        float decision = clamp(0.62f + finishing * 0.0028f + awareness * 0.0018f, 0.72f, 1.18f);
        if (hasSkill(o, "firstTimeShot") || hasSkill(o, "phenomenalFinishing")
                || hasSkill(o, "snapStrike") || hasSkill(o, "acrobaticFinishing")) decision *= 1.08f;
        if (keeper[o]) { int to = bestPass(o); if (to >= 0) pass(o, to, 0.5f); return; }

        boolean manualHome = t == 0 && userActive();
        MatchAiTactics.Plan plan = t == 0 ? homePlan : cpuPlan;
        float range = manualHome ? shotRange : plan.shotRange;
        int style = attackStyle(o);
        if (style == 1 || style == 3 || style == 6 || style == 10 || style == 21) range += 2.5f;
        if (hasSkill(o, "longRangeShooting") || hasSkill(o, "longRangeDrive")
                || hasSkill(o, "phenomenalFinishing") || hasSkill(o, "lowScreamer")) range += 3.0f;
        if (hasSkill(o, "longRangeShooting") || hasSkill(o, "longRangeDrive")) decision *= 1.06f;

        int receiver = bestPass(o);
        float passQuality = receiver < 0 ? 0f : passOpportunityScore(o, receiver);
        float shotQuality = shotOpportunityScore(o, pressure);
        float passing = effectiveAttribute(o, 21);
        float passDecision = clamp(1.18f - passing * 0.004f, 0.55f, 1.0f);
        if (hasSkill(o, "throughPassing") || hasSkill(o, "weightedPass")
                || hasSkill(o, "visionaryPass") || hasSkill(o, "phenomenalPassing")
                || hasSkill(o, "gameChangingPass") || hasSkill(o, "noLookPass")
                || hasSkill(o, "oneTouchPass") || hasSkill(o, "maestroSignal")) passDecision *= 0.86f;
        if (style == 5 || style == 14 || style == 15 || style == 20) passDecision *= 0.82f;
        float passChance = (manualHome ? passProb : plan.passProbability) * passDecision;

        // A clear shooting lane wins over a merely available pass. Under pressure,
        // a safe passing lane or a clearly better receiver option takes priority.
        boolean clearShot = dGoal < range && shotQuality >= 0.61f;
        if (clearShot && shotQuality >= passQuality + 0.13f) {
            float shootChance = clamp(0.10f + (shotQuality - 0.50f) * 1.75f,
                    0.08f, 0.86f) * decision;
            if (rng.next() < clamp(shootChance, 0.06f, 0.92f)) {
                shoot(o, (float) (rng.next() * 2 - 1) * 0.8f);
                return;
            }
        }

        if (receiver >= 0 && passQuality >= 0.43f) {
            float tacticalChance = clamp(passChance
                    + Math.max(0f, passQuality - 0.50f) * 0.28f, 0.04f, 0.88f);
            boolean urgentRelease = pressure < 3.2f;
            boolean betterOption = passQuality >= Math.max(0.54f, shotQuality + 0.08f);
            if (urgentRelease || betterOption || rng.next() < tacticalChance) {
                float error = 1.2f - Math.min(0.8f, decision * 0.65f);
                error *= 1.12f - passQuality * 0.32f;
                pass(o, receiver, error);
                return;
            }
        }

        // Keep the ball when neither the shot window nor passing lane is good.
        if (clearShot) {
            float shootChance = clamp(0.08f + (shotQuality - 0.48f) * 1.55f,
                    0.06f, 0.78f) * decision;
            if (rng.next() < clamp(shootChance, 0.05f, 0.88f)) {
                shoot(o, (float) (rng.next() * 2 - 1) * 0.8f);
            }
        }
    }

    /** Expected shot quality from range, shooting angle, pressure and player profile. */
    float shotOpportunityScore(int player, float pressure) {
        if (player < 0 || player >= N || keeper[player]) return 0f;
        float goalX = team(player) == 0 ? LEN : 0f;
        float distance = dist(x[player], y[player], goalX, WID * 0.5f);
        float maxDistance = 27f;
        int style = attackStyle(player);
        if (style == 1 || style == 3 || style == 6 || style == 10 || style == 21)
            maxDistance += 2f;
        boolean longRange = hasSkill(player, "longRangeShooting")
                || hasSkill(player, "longRangeDrive") || hasSkill(player, "lowScreamer");
        if (longRange) maxDistance += 6f;

        float distanceQuality = 1f - clamp((distance - 6f) / (maxDistance - 6f), 0f, 1f);
        float angleQuality = 1f - clamp(Math.abs(y[player] - WID * 0.5f) / 22f, 0f, 1f);
        float spaceQuality = clamp((pressure - 1.25f) / 7.5f, 0f, 1f);
        float finishingQuality = effectiveAttribute(player, 20) / 99f;
        float awarenessQuality = effectiveAttribute(player, 14) / 99f;
        float score = distanceQuality * 0.38f + angleQuality * 0.27f
                + spaceQuality * 0.14f + finishingQuality * 0.13f
                + awarenessQuality * 0.08f;
        if (hasSkill(player, "firstTimeShot") || hasSkill(player, "phenomenalFinishing")
                || hasSkill(player, "snapStrike") || hasSkill(player, "acrobaticFinishing"))
            score += 0.035f;
        if (longRange) score += 0.035f;
        if (style == 1 || style == 3 || style == 6) score += 0.025f;
        return clamp(score, 0f, 1f);
    }

    /** Quality of one pass option, including receiver space and opponents crossing the lane. */
    float passOpportunityScore(int from, int to) {
        if (from < 0 || from >= N || to < 0 || to >= N
                || team(from) != team(to) || from == to) return 0f;
        float distance = dist(x[from], y[from], x[to], y[to]);
        if (distance < 4f || distance > 38f
                || MatchOffside.isInOffsidePosition(x, to, team(from), bx)) return 0f;

        int opponents = team(from) == 0 ? 11 : 0;
        float nearestReceiverOpponent = Float.POSITIVE_INFINITY;
        float nearestLaneOpponent = Float.POSITIVE_INFINITY;
        for (int i = opponents; i < opponents + 11; i++) {
            float receiverGap = dist(x[to], y[to], x[i], y[i]);
            nearestReceiverOpponent = Math.min(nearestReceiverOpponent, receiverGap);
            float laneGap = segDist(x[from], y[from], x[to], y[to], x[i], y[i]);
            nearestLaneOpponent = Math.min(nearestLaneOpponent, laneGap);
        }
        float receiverSpace = clamp((nearestReceiverOpponent - 1.4f) / 6.5f, 0f, 1f);
        float laneSpace = clamp((nearestLaneOpponent - 0.75f) / 2.8f, 0f, 1f);
        float forward = (x[to] - x[from]) * dir(team(from));
        float progression = clamp((forward + 7f) / 24f, 0f, 1f);
        float distanceQuality = 1f - clamp((distance - 8f) / 30f, 0f, 1f);
        int passIndex = distance > 22f ? 22 : 21;
        float ability = effectiveAttribute(from, passIndex) / 99f;
        float score = progression * 0.38f + receiverSpace * 0.23f
                + laneSpace * 0.20f + distanceQuality * 0.08f + ability * 0.11f;
        int style = attackStyle(from);
        if (style == 5 || style == 14 || style == 15 || style == 20) score += 0.025f;
        if (hasSkill(from, "throughPassing") || hasSkill(from, "visionaryPass")
                || hasSkill(from, "phenomenalPassing") || hasSkill(from, "gameChangingPass"))
            score += 0.035f;
        if ((hasSkill(from, "pinpointCrossing") || hasSkill(from, "earlyCross")
                || hasSkill(from, "edgedCrossing")) && Math.abs(y[to] - WID * 0.5f) > 15f)
            score += 0.025f;
        return clamp(score, 0f, 1f);
    }

    /** Teman terbaik untuk diumpan: jalur aman, penerima bebas, lalu progresi ke depan. */
    private int bestPass(int o) {
        int t = team(o), off = t == 0 ? 0 : 11;
        int best = -1;
        float bestScore = -1f;
        for (int i = off; i < off + 11; i++) {
            if (i == o) continue;
            float score = passOpportunityScore(o, i);
            if (score <= 0f) continue;
            // A tiny seeded tie-break keeps identical-position options deterministic.
            score += (float) rng.next() * 0.015f;
            if (score > bestScore) { bestScore = score; best = i; }
        }
        return best;
    }

    private void setOffsideSnapshot(int from) {
        clearOffsideSnapshot();
        int side = team(from);
        offsideTeam = side;
        int first = side == 0 ? 0 : 11;
        for (int i = first; i < first + 11; i++) {
            if (i != from && MatchOffside.isInOffsidePosition(x, i, side, bx))
                offsideAtPass[i] = true;
        }
    }

    private void clearOffsideSnapshot() {
        for (int i = 0; i < offsideAtPass.length; i++) offsideAtPass[i] = false;
        offsideTeam = -1;
    }

    // ------------------------------------------------------------------ aksi

    private void pass(int from, int to, float errDeg) {
        if (to < 0) return;
        triggerAction(from, ACTION_PASS, 0.54f);
        setOffsideSnapshot(from);
        float d = dist(x[from], y[from], x[to], y[to]);
        // umpan ke depan penerima (lead)
        float lx = x[to] + vx[to] * d / 20f, ly = y[to] + vy[to] * d / 20f;
        float ang = (float) Math.atan2(ly - by, lx - bx);
        int passingIndex = d > 22f ? 22 : 21;
        float passing = effectiveAttribute(from, passingIndex);
        float precision = clamp(1.28f - passing * 0.0053f, 0.48f, 1.12f);
        if (hasSkill(from, "rabona")) precision *= 0.96f;
        if (hasSkill(from, "oneTouchPass") || hasSkill(from, "weightedPass")
                || hasSkill(from, "throughPassing") || hasSkill(from, "lowLoftedPass")
                || hasSkill(from, "longBallExpert") || hasSkill(from, "phenomenalPassing")
                || hasSkill(from, "visionaryPass") || hasSkill(from, "gameChangingPass")
                || hasSkill(from, "noLookPass") || hasSkill(from, "maestroSignal")) precision *= 0.82f;
        int style = attackStyle(from);
        if (style == 5 || style == 14 || style == 15 || style == 20) precision *= 0.88f;
        float err = (float) Math.toRadians(errDeg
                * Math.max(0.4f, 2.1f - effCa(from) / 130f) * precision
                * (rng.next() * 2 - 1) * 4);
        float sp = Math.min(25f, 9f + d * 0.6f);
        float loftSpeed = 1.7f + Math.min(3.4f, d * 0.09f);
        if (hasSkill(from, "lowLoftedPass") || hasSkill(from, "gkLowPunt")) loftSpeed *= 0.78f;
        if (hasSkill(from, "gkHighPunt") || hasSkill(from, "longBallExpert")) loftSpeed = Math.min(5.8f, loftSpeed + 0.65f);
        if (hasSkill(from, "gkLongThrow") && keeper[from]) sp = Math.min(25f, sp + 2.2f);
        float sideSpin = clamp(err * 16f, -2.0f, 2.0f);
        MatchBallPhysics.launch(this, (float) Math.cos(ang + err) * sp,
                (float) Math.sin(ang + err) * sp, loftSpeed, sideSpin);
        stats.pass(from);
        recordPlayerStat(from, "passes");
        owner = -1;
        lastTouch = from;
        lastPasser = from;
        lastPassAt = clock;
        intended = to;
        cooldown[from] = 0.3f;
        shotLive = false;
    }

    private void shoot(int from, float aim) {
        triggerAction(from, ACTION_SHOT, 0.72f);
        setOffsideSnapshot(from);
        int t = team(from);
        float gx = t == 0 ? LEN + 1 : -1;
        float d = dist(x[from], y[from], gx, WID / 2);
        float finishing = effectiveAttribute(from, 20);
        float awareness = effectiveAttribute(from, 14);
        float accuracy = clamp(1.32f - finishing * 0.0045f - awareness * 0.0011f, 0.62f, 1.12f);
        if (hasSkill(from, "firstTimeShot") || hasSkill(from, "phenomenalFinishing")
                || hasSkill(from, "snapStrike") || hasSkill(from, "lowScreamer")
                || hasSkill(from, "risingShots") || hasSkill(from, "dippingShot")
                || hasSkill(from, "knuckleShot") || hasSkill(from, "blitzCurler")
                || hasSkill(from, "chipShotControl") || hasSkill(from, "acrobaticFinishing")) accuracy *= 0.82f;
        float spread = (0.7f + d / 22f) * Math.max(0.5f,
                2.1f - effCa(from) / 130f) * accuracy;
        float ty = WID / 2 + aim * 2.9f + (float) (rng.next() * 2 - 1) * spread;
        float ang = (float) Math.atan2(ty - by, gx - bx);
        float sp = 22f + effectiveAttribute(from, 37) * 0.035f
                + effCa(from) / 90f;
        if (hasSkill(from, "longRangeShooting") || hasSkill(from, "longRangeDrive")) sp += 1.0f;
        float apex = 0.25f + (float) rng.next() * 0.75f;
        // A small share of shots clear the crossbar instead of being magnetically forced on target.
        if (rng.next() < 0.06f) apex = 2.55f + (float) rng.next() * 0.55f;
        float verticalSpeed = (float) Math.sqrt(2f * MatchBallPhysics.GRAVITY * apex);
        float curl = effectiveAttribute(from, 28);
        float sideSpin = clamp(aim * (1.15f + curl * 0.013f)
                + ((float) rng.next() - 0.5f) * 0.8f, -2.8f, 2.8f);
        if (hasSkill(from, "blitzCurler") || hasSkill(from, "outsideCurler")
                || hasSkill(from, "longRangeDrive")) sideSpin = clamp(sideSpin * 1.12f, -3.0f, 3.0f);
        MatchBallPhysics.launch(this, (float) Math.cos(ang) * sp,
                (float) Math.sin(ang) * sp, verticalSpeed, sideSpin);
        owner = -1;
        lastTouch = from;
        shotBy = from;
        shotLive = true;
        stats.shot(from, Math.abs(ty - WID / 2) < GOAL_HALF);
        recordPlayerStat(from, "shots");
        if (Math.abs(ty - WID / 2) < GOAL_HALF) recordPlayerStat(from, "shots_on_target");
        savedChecked = false;
        intended = -1;
        cooldown[from] = 0.4f;
        event = "Tembakan " + nameOf(from);
        eventAt = clock;
    }

    private void slide(int c) {
        cooldown[c] = 1.0f;
        if (owner < 0 || team(owner) == team(c)) return;
        triggerAction(c, ACTION_TACKLE, 0.62f);
        float d = dist(x[c], y[c], x[owner], y[owner]);
        if (d < 2.6f) {
            float tackler = effCa(c) * tackleQuality(c);
            float carrier = effCa(owner) * ballRetention(owner);
            float p = 0.42f + 0.38f * tackler / (tackler + carrier);
            if (hasSkill(c, "slidingTackle")) p += 0.04f;
            if (hasSkill(owner, "fightingSpirit") || hasSkill(owner, "willPower")) p -= 0.025f;
            if (rng.next() < clamp(p, 0.30f, 0.88f)) { steal(c, "Tekel bersih "); return; }
        }
        // meluncur ke arah bola
        float a = (float) Math.atan2(by - y[c], bx - x[c]);
        vx[c] = (float) Math.cos(a) * 9f;
        vy[c] = (float) Math.sin(a) * 9f;
    }

    private void steal(int i, String what) {
        triggerAction(i, ACTION_TACKLE, 0.62f);
        clearOffsideSnapshot();
        int old = owner;
        stats.tackle(i, old);
        recordPlayerStat(i, "tackles");
        recordPlayerStat(old, "times_possession_lost");
        owner = i;
        ballHeight = previousBallHeight = MatchBallPhysics.BALL_RADIUS;
        ballVz = 0f;
        ballSpin = 0f;
        lastTouch = i;
        lastPasser = -1;
        cooldown[i] = 0.6f;
        if (old >= 0) cooldown[old] = 0.8f;
        shotLive = false;
        aiThink = 0.3f;
        if (team(i) == 0 && (userActive() || controlled != i)) controlled = i;
        event = what + nameOf(i);
        eventAt = clock;
    }

    // ------------------------------------------------------------------ gerak

    private void movePlayers() {
        int poss = owner >= 0 ? team(owner) : (lastTouch >= 0 ? team(lastTouch) : -1);
        float shift = (bx - LEN / 2) * 0.45f;
        int chase0 = chaser(0), chase1 = chaser(1);
        MatchBallPrediction.AerialTarget aerialTarget = owner < 0 && !shotLive
                ? MatchBallPrediction.aerialTarget(bx, by, bvx, bvy, ballHeight, ballVz) : null;
        if (poss >= 0) {
            MatchDefensiveShape.assignMarks(1 - poss, owner, x, y, keeper, group,
                    defensiveMarks, markedOpponents);
        } else {
            java.util.Arrays.fill(defensiveMarks, -1);
        }
        for (int i = 0; i < N; i++) {
            int t = team(i);
            float tx, ty, speed = 5.2f;
            if (keeper[i]) {
                tx = t == 0 ? 1.8f : LEN - 1.8f;
                int keeperStyle = defenceStyle(i);
                if (poss >= 0 && poss != t && (keeperStyle == 16 || keeperStyle == 33)) {
                    tx = t == 0 ? 4.6f : LEN - 4.6f;
                } else if (keeperStyle == 17) {
                    tx = t == 0 ? 1.3f : LEN - 1.3f;
                }
                ty = clamp(by, WID / 2 - 2.0f, WID / 2 + 2.0f);
                if (shotLive && shotBy >= 0 && team(shotBy) != t) {
                    MatchBallPrediction.KeeperTarget predicted = MatchBallPrediction.keeperTarget(
                            t, bx, by, bvx, bvy, ballHeight, ballVz, y[i], effCa(i));
                    if (predicted.valid) {
                        ty = predicted.y;
                        speed = 6.4f;
                    }
                } else if (owner < 0 && dist(x[i], y[i], bx, by) < 12f
                        && Math.abs(bx - tx) < 16f) {
                    tx = bx;
                    ty = by;
                    speed = 6.5f;
                }
            } else if (i == owner) {
                if (i == controlled && t == 0 && userActive()) {
                    tx = x[i] + inX * 10;
                    ty = y[i] + inY * 10;
                    speed = sprintOn() ? 7.4f : 5.6f;
                    if (Math.abs(inX) + Math.abs(inY) < 0.1f) { tx = x[i]; ty = y[i]; }
                } else {
                    // AI ball carriers advance into space and evade the nearest defender
                    // instead of following a fixed straight-line route to the goal centre.
                    tx = carrierTargetX(i);
                    ty = carrierTargetY(i);
                    speed = 5.0f;
                }
            } else if (i == controlled && t == 0 && userActive()) {
                tx = x[i] + inX * 10;
                ty = y[i] + inY * 10;
                speed = sprintOn() ? 7.6f : 6.0f;
                if (Math.abs(inX) + Math.abs(inY) < 0.1f) { tx = x[i]; ty = y[i]; }
            } else if ((t == 0 && i == chase0) || (t == 1 && i == chase1)) {
                tx = owner >= 0 ? x[owner] : bx + bvx * 0.25f;
                ty = owner >= 0 ? y[owner] : by + bvy * 0.25f;
                if (aerialTarget != null && aerialTarget.valid) {
                    tx = aerialTarget.x;
                    ty = aerialTarget.y;
                    speed = 7.0f;
                }
                float chaseMultiplier = t == 0
                        ? (userActive() ? chaseBoost : homePlan.chaseMultiplier)
                        : cpuPlan.chaseMultiplier;
                speed = (aerialTarget != null && aerialTarget.valid ? speed : 6.6f)
                        * chaseMultiplier * pressingMultiplier(i);
            } else if (owner < 0 && i == intended) {
                tx = aerialTarget != null && aerialTarget.valid ? aerialTarget.x : bx + bvx * 0.3f;
                ty = aerialTarget != null && aerialTarget.valid ? aerialTarget.y : by + bvy * 0.3f;
                speed = 6.4f;
            } else {
                boolean manualHome = t == 0 && userActive();
                float attackPush = manualHome ? pushAtk : (t == 0 ? homePlan.attackPush : cpuPlan.attackPush);
                float defencePush = manualHome ? pushDef : (t == 0 ? homePlan.defencePush : cpuPlan.defencePush);
                boolean attacking = poss == t;
                float stylePush = attacking ? attackStylePush(i) : defenceStylePush(i);
                if (attacking && (hasSkill(i, "incisiveRun") || hasSkill(i, "attackingSurge")))
                    stylePush += 1.8f;
                if (attacking && hasSkill(i, "attackTrigger")) stylePush += 0.8f;
                float push = (attacking ? attackPush : defencePush) * dir(t)
                        + stylePush * dir(t);
                tx = clamp(baseX[i] + shift + push, 3f, LEN - 3f);
                ty = poss >= 0 && poss != t
                        ? MatchDefensiveShape.compactLaneY(baseY[i], by, bx, t, group[i])
                        : baseY[i] + (by - WID / 2) * 0.28f;
                ty = clamp(ty + (attacking ? attackStyleLaneShift(i) : defenceStyleLaneShift(i)),
                        1f, WID - 1f);
                int style = defenceStyle(i);
                int markedOpponent = poss >= 0 && poss != t && style != 25 && style != 26
                        ? defensiveMarks[i] : -1;
                if (markedOpponent >= 0) {
                    float gap = "DF".equals(group[i]) ? 2.8f
                            : "FW".equals(group[i]) ? 1.7f : 2.2f;
                    if (style == 31) gap = 1.35f;               // Tough Marker
                    else if (style == 9) gap = 1.8f;             // The Destroyer steps out
                    else if (style == 29) gap = 3.0f;            // Covering Role keeps cover depth
                    else if (style == 32) gap = 3.6f;            // Deep Defender protects space
                    if (hasSkill(i, "manMarking")) gap *= 0.84f;
                    float goalSideX = MatchDefensiveShape.goalSideX(t, x[markedOpponent], gap);
                    float blend = MatchDefensiveShape.markBlend(group[i]);
                    if (hasSkill(i, "manMarking") || style == 31) blend += 0.12f;
                    if (style == 29 || style == 32) blend -= 0.12f;
                    tx += (goalSideX - tx) * clamp(blend, 0.18f, 0.86f);
                    ty += (y[markedOpponent] - ty) * clamp(blend, 0.18f, 0.86f);
                    if (style == 28 || style == 29) {
                        // Pass Disruptor / Covering Role shade the lane from the ball carrier.
                        int carrier = owner >= 0 && team(owner) != t ? owner : -1;
                        if (carrier >= 0) {
                            tx = (tx * 0.68f) + ((x[carrier] + x[markedOpponent]) * 0.16f);
                            ty = (ty * 0.68f) + ((y[carrier] + y[markedOpponent]) * 0.16f);
                        }
                    }
                    speed = Math.max(speed, 5.6f);
                }
            }
            // KeeyX physical ratings drive running: Speed + Acceleration; stamina is handled in fatigue().
            float pace = clamp(0.78f + effectiveAttribute(i, 34) * 0.0018f
                    + effectiveAttribute(i, 38) * 0.0022f, 0.86f, 1.20f);
            if (hasSkill(i, "accelerationBurst")) pace *= 1.06f;
            if (attackingRunStyle(i, poss, t)) pace *= 1.025f;
            if (poss >= 0 && poss != t && hasSkill(i, "trackBack")) pace *= 1.035f;
            if (poss >= 0 && poss != t && (defenceStyle(i) == 9 || defenceStyle(i) == 24))
                pace *= 1.035f;
            speed *= (0.62f + effCa(i) / 450f) * pace;
            float dx = tx - x[i], dy = ty - y[i];
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            float wantX = 0, wantY = 0;
            if (d > 0.3f) { wantX = dx / d * Math.min(speed, d * 3f); wantY = dy / d * Math.min(speed, d * 3f); }
            // Acceleration and braking are bounded in metres per second squared.
            // Effective ability includes fatigue, so tired footballers turn and recover more slowly.
            float athleticism = clamp(0.78f + effectiveAttribute(i, 34) * 0.0015f
                    + effectiveAttribute(i, 38) * 0.0023f, 0.86f, 1.22f);
            PlayerLocomotion.approachVelocity(vx, vy, i, wantX, wantY, DT,
                    5.5f * athleticism, 8.5f * athleticism);
            x[i] = clamp(x[i] + vx[i] * DT, 0.5f, LEN - 0.5f);
            y[i] = clamp(y[i] + vy[i] * DT, 0.5f, WID - 0.5f);
            float sp = vx[i] * vx[i] + vy[i] * vy[i];
            if (sp > 0.5f) { float s = (float) Math.sqrt(sp); fx[i] = vx[i] / s; fy[i] = vy[i] / s; }
        }
        // Emit a short presentation event only for a real opposing-player approach.
        updateContactAction();
        // Apply body spacing after all AI targets have moved; cancel inward pair velocity to avoid
        // repeated penetration while preserving tangential movement.
        SpectatorPlayerContacts.resolveMeters(x, y, vx, vy);
    }

    int defensiveMarkFor(int player) {
        return player < 0 || player >= N ? -1 : defensiveMarks[player];
    }

    MatchPlayerProfile profileFor(int player) {
        return player < 0 || player >= N ? MatchPlayerProfile.EMPTY : profiles[player];
    }

    private boolean sprintOn() { return inSprint || inX * inX + inY * inY > 0.85f; }

    /** Pemain (bukan kiper) terdekat ke bola yang mengejar bila tim tidak menguasai bola. */
    int chaser(int t) {
        if (owner >= 0 && team(owner) == t) return -1;
        float targetX = owner >= 0 ? x[owner] : bx;
        float targetY = owner >= 0 ? y[owner] : by;
        if (owner < 0 && !shotLive) {
            MatchBallPrediction.AerialTarget predicted = MatchBallPrediction.aerialTarget(
                    bx, by, bvx, bvy, ballHeight, ballVz);
            if (predicted.valid) {
                targetX = predicted.x;
                targetY = predicted.y;
            }
        }

        // Front Line Poacher screens passing lanes; Attack Outlet remains advanced.
        // Let a more suitable teammate apply direct pressure, but retain a fallback
        // so a team made entirely of these styles can still contest a loose ball.
        int excluded = t == 0 && userActive() ? controlled : -1;
        int best = -1;
        float bestDistance = Float.POSITIVE_INFINITY;
        int offset = t * 11;
        for (int i = offset; i < offset + 11; i++) {
            if (i == excluded || keeper[i]) continue;
            int style = defenceStyle(i);
            if (style == 25 || style == 26) continue;
            float distance = dist(x[i], y[i], targetX, targetY);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = i;
            }
        }
        return best >= 0 ? best : nearestOfTeam(t, targetX, targetY, true, excluded);
    }

    /**
     * Short forward dribble target. The lead adapts to remaining pitch so the carrier
     * advances continuously but doesn't run through the end line near the goal.
     */
    float carrierTargetX(int player) {
        int side = team(player);
        float remaining = side == 0 ? LEN - x[player] : x[player];
        float advance = clamp(4.0f + remaining * 0.09f, 4.0f, 9.0f);
        return clamp(x[player] + dir(side) * advance, 2.0f, LEN - 2.0f);
    }

    /**
     * Dribble lane: lean toward the middle in open space, then carry away from
     * immediate pressure. Winger roles preserve their touchline width.
     */
    float carrierTargetY(int player) {
        int side = team(player);
        float target = y[player] + (WID * 0.5f - y[player]) * 0.14f;
        int opponent = nearestOfTeam(1 - side, x[player], y[player], false, -1);
        if (opponent >= 0) {
            float pressure = dist(x[player], y[player], x[opponent], y[opponent]);
            if (pressure < 10.0f) {
                float away = y[player] - y[opponent];
                if (Math.abs(away) < 0.25f) away = baseY[player] - WID * 0.5f;
                if (Math.abs(away) < 0.25f) away = y[player] <= WID * 0.5f ? -1.0f : 1.0f;
                target += Math.signum(away) * clamp((10.0f - pressure) * 0.55f, 0.0f, 4.2f);
            }
        }
        int style = attackStyle(player);
        if (style == 4 || style == 18 || style == 19) {
            target += Math.signum(baseY[player] - WID * 0.5f) * 2.2f;
        }
        return clamp(target, 2.5f, WID - 2.5f);
    }

    boolean tryHeader(int player, float horizontalSpeed) {
        if (player < 0 || player >= N || keeper[player] || shotLive
                || !Float.isFinite(horizontalSpeed) || horizontalSpeed < 2.6f
                || !Float.isFinite(ballHeight) || ballHeight < 0.72f) return false;
        float jumpReach = 1.62f + effectiveAttribute(player, 39) * 0.0036f;
        if (hasSkill(player, "aerialSuperiority") || hasSkill(player, "aerialForte")
                || hasSkill(player, "bulletHeader") || hasSkill(player, "headingSkill")
                || hasSkill(player, "acrobaticClear")) jumpReach += 0.12f;
        jumpReach = Math.min(MatchBallPhysics.HEADER_REACH_HEIGHT + 0.25f, jumpReach);
        if (ballHeight > jumpReach) return false;

        int side = team(player);
        int target = -1;
        float bestScore = Float.POSITIVE_INFINITY;
        for (int i = side * 11; i < side * 11 + 11; i++) {
            if (i == player || keeper[i]
                    || MatchOffside.isInOffsidePosition(x, i, side, bx)) continue;
            float forward = (x[i] - x[player]) * dir(side);
            if (forward < 1.5f) continue;
            float distance = dist(x[player], y[player], x[i], y[i]);
            if (distance < 3f || distance > 30f) continue;
            float score = distance + Math.abs(y[i] - y[player]) * 0.28f - forward * 0.16f;
            if (score < bestScore) { bestScore = score; target = i; }
        }

        float targetX = target >= 0 ? x[target] + vx[target] * 0.24f
                : clamp(x[player] + dir(side) * 16f, 1f, LEN - 1f);
        float targetY = target >= 0 ? y[target] + vy[target] * 0.24f
                : clamp(WID / 2f + (y[player] - WID / 2f) * 0.18f, 1f, WID - 1f);
        float angle = (float) Math.atan2(targetY - by, targetX - bx);
        float distance = dist(bx, by, targetX, targetY);
        float heading = effectiveAttribute(player, 23);
        float speed = clamp(7.5f + distance * 0.25f + heading * 0.035f, 8f, 18f);
        if (hasSkill(player, "headingSkill") || hasSkill(player, "bulletHeader")
                || hasSkill(player, "aerialForte") || hasSkill(player, "aerialSuperiority")) speed *= 1.08f;

        setOffsideSnapshot(player);
        triggerAction(player, ACTION_HEADER, 0.60f);
        MatchBallPhysics.launch(this, (float) Math.cos(angle) * speed,
                (float) Math.sin(angle) * speed, 2.5f, 0f);
        owner = -1;
        lastTouch = player;
        lastPasser = target >= 0 ? player : -1;
        lastPassAt = target >= 0 ? clock : -99f;
        intended = target;
        shotLive = false;
        shotBy = -1;
        if (target >= 0) {
            stats.pass(player);
            recordPlayerStat(player, "passes");
        }
        event = "Sundulan " + nameOf(player);
        eventAt = clock;
        return true;
    }

    boolean updateContactAction() {
        if (contactActionCooldown > 0f || actionPlayer >= 0) return false;
        for (int i = 0; i < N - 1; i++) {
            if (keeper[i]) continue;
            for (int j = i + 1; j < N; j++) {
                if (keeper[j] || team(i) == team(j)) continue;
                float dx = x[j] - x[i], dy = y[j] - y[i];
                float distanceSquared = dx * dx + dy * dy;
                if (!Float.isFinite(distanceSquared) || distanceSquared > 0.82f * 0.82f) continue;
                float distance = (float) Math.sqrt(Math.max(1.0e-8f, distanceSquared));
                float nx = dx / distance, ny = dy / distance;
                float ivx = (x[i] - px[i]) / DT, ivy = (y[i] - py[i]) / DT;
                float jvx = (x[j] - px[j]) / DT, jvy = (y[j] - py[j]) / DT;
                float closing = (ivx - jvx) * nx + (ivy - jvy) * ny;
                if (!Float.isFinite(closing) || closing < 1.8f) continue;
                float speedI = ivx * ivx + ivy * ivy;
                float speedJ = jvx * jvx + jvy * jvy;
                int actor = speedI >= speedJ ? i : j;
                int victim = actor == i ? j : i;
                float lateral = Math.signum(y[actor] - y[victim]);
                if (lateral == 0f) lateral = Math.signum(vy[actor] - vy[victim]);
                if (lateral == 0f) lateral = (actor % 2 == 0) ? 1f : -1f;
                triggerAction(actor, ACTION_CONTACT, 0.44f, lateral);
                // The player hit by the challenge receives a separate reaction pulse.
                contactVictim = victim;
                contactVictimElapsed = 0f;
                contactVictimDirection = -lateral;
                contactActionCooldown = 0.78f;
                return true;
            }
        }
        return false;
    }

    private void moveBall() {
        if (owner >= 0) {
            float ox = fx[owner], oy = fy[owner];
            bx = x[owner] + ox * 0.75f;
            by = y[owner] + oy * 0.75f;
            bvx = vx[owner];
            bvy = vy[owner];
            ballHeight = MatchBallPhysics.BALL_RADIUS;
            ballVz = 0f;
            ballSpin = 0f;
            return;
        }
        MatchBallPhysics.advance(this);
        float sp = (float) Math.sqrt(bvx * bvx + bvy * bvy);

        // kiper menghadang tembakan
        if (shotLive && !savedChecked) {
            int defT = 1 - team(shotBy);
            int gk = defT == 0 ? 0 : 11;
            boolean passed = defT == 1 ? bx >= x[gk] : bx <= x[gk];
            if (passed) {
                savedChecked = true;
                float reach = clamp(1.2f + ca[gk] / 200f
                        + (effectiveAttribute(gk, 32) - 65f) * 0.006f
                        + (hasSkill(gk, "gkDirectDefending") ? 0.10f : 0f), 1.0f, 2.45f);
                if (ballHeight <= MatchBallPhysics.KEEPER_REACH_HEIGHT
                        && Math.abs(by - y[gk]) < reach) {
                    float p = 0.38f + (ca[gk] - 150f) / 400f - (sp - 26f) / 30f
                        + (reach - Math.abs(by - y[gk])) * 0.12f
                        + (effectiveAttribute(gk, 31) - 65f) * 0.0030f
                        + (effectiveAttribute(gk, 29) - 65f) * 0.0014f
                        + (effectiveAttribute(gk, 16) - 65f) * 0.0012f;
                if (hasSkill(gk, "gkDirectDefending")) p += 0.05f;
                if (hasSkill(gk, "gkSpiritRoar")) p += 0.025f;
                    if (rng.next() < clamp(p, 0.1f, 0.85f)) {
                        float diveDirection = Math.signum(by - y[gk]);
                        if (diveDirection == 0f) diveDirection = Math.signum(bvy);
                        triggerAction(gk, ACTION_DIVE, 0.72f, diveDirection);
                        stats.save(gk);
                        recordPlayerStat(gk, "saves");
                        owner = gk;
                        ballHeight = previousBallHeight = MatchBallPhysics.BALL_RADIUS;
                        ballVz = 0f;
                        ballSpin = 0f;
                        lastTouch = gk;
                        shotLive = false;
                        aiThink = 0.8f;
                        event = "Diselamatkan " + nameOf(gk);
                        eventAt = clock;
                        return;
                    }
                }
            }
        }

        // gol?
        if (bx <= 0f || bx >= LEN) {
            boolean inGoal = Math.abs(by - WID / 2) < GOAL_HALF
                    && ballHeight <= MatchBallPhysics.GOAL_CROSSBAR_HEIGHT - MatchBallPhysics.BALL_RADIUS;
            int scoringTeam = bx >= LEN ? 0 : 1;
            if (inGoal) { goal(scoringTeam); return; }
            // keluar garis gawang: tendangan gawang / sepak pojok
            int defTeam = 1 - scoringTeam;
            if (lastTouch >= 0 && team(lastTouch) == scoringTeam) {
                restart(defTeam == 0 ? 0 : 11, defTeam == 0 ? 6f : LEN - 6f, WID / 2, "Tendangan gawang");
            } else {
                float cx = scoringTeam == 0 ? LEN - 0.5f : 0.5f, cy = by < WID / 2 ? 0.5f : WID - 0.5f;
                stats.corner(scoringTeam);
                restart(nearestOfTeam(scoringTeam, cx, cy, true, -1), cx, cy, "Tendangan sudut");
            }
            return;
        }
        if (by <= 0f || by >= WID) {
            int t = lastTouch >= 0 ? 1 - team(lastTouch) : 0;
            float ly = by <= 0 ? 0.5f : WID - 0.5f;
            restart(nearestOfTeam(t, bx, ly, true, -1), clamp(bx, 1f, LEN - 1f), ly, "Lemparan ke dalam");
            return;
        }

        // kuasai bola
        int best = -1;
        float bd = 9;
        for (int i = 0; i < N; i++) {
            if (cooldown[i] > 0 && i != intended) continue;
            if (shotLive && keeper[i]) continue; // tembakan hanya diputus lewat peluang penyelamatan kiper
            float d = dist(x[i], y[i], bx, by);
            float lim = i == intended ? 1.4f : keeper[i] ? 1.6f : 1.0f;
            float maxSpeed = i == intended ? 30f : keeper[i] ? 30f : 15f;
            float controlHeight = keeper[i] ? MatchBallPhysics.KEEPER_REACH_HEIGHT
                    : MatchBallPhysics.HEADER_REACH_HEIGHT;
            if (ballHeight <= controlHeight && d < lim && sp < maxSpeed && d < bd) { bd = d; best = i; }
        }
        if (best >= 0) {
            if (offsideTeam >= 0 && team(best) == offsideTeam && offsideAtPass[best]) {
                // The assistant on the receiver's touchline raises the flag for the offside call.
                officials.signalOffside(y[best], clock);
                int defendingTeam = 1 - offsideTeam;
                int taker = nearestOfTeam(defendingTeam, x[best], y[best], true, -1);
                restart(taker, clamp(x[best], 0.5f, LEN - 0.5f),
                        clamp(y[best], 0.5f, WID - 0.5f), "Offside");
                return;
            }
            clearOffsideSnapshot();
            if (tryHeader(best, sp)) return;
            if (shotLive && keeper[best]) { event = "Diselamatkan " + nameOf(best); eventAt = clock; stats.save(best); recordPlayerStat(best, "saves"); }
            if (best == intended && lastPasser >= 0 && team(lastPasser) == team(best)) {
                stats.passDone(lastPasser);
                recordPlayerStat(lastPasser, "passes_completed");
            }
            owner = best;
            ballHeight = previousBallHeight = MatchBallPhysics.BALL_RADIUS;
            ballVz = 0f;
            ballSpin = 0f;
            lastTouch = best;
            shotLive = false;
            intended = -1;
            aiThink = 0.25f + (float) rng.next() * 0.3f;
            if (team(best) == 0) controlled = best;
        }
    }

    private void restart(int taker, float rx, float ry, String what) {
        clearOffsideSnapshot();
        if (taker < 0) taker = 0;
        x[taker] = rx;
        y[taker] = ry;
        bx = rx;
        by = ry;
        bvx = bvy = ballVz = 0;
        ballSpin = 0f;
        ballHeight = previousBallHeight = MatchBallPhysics.BALL_RADIUS;
        owner = taker;
        lastTouch = taker;
        lastPasser = -1;
        shotLive = false;
        intended = -1;
        aiThink = 0.6f;
        if (team(taker) == 0) controlled = taker;
        event = what;
        eventAt = clock;
    }

    private void goal(int t) {
        clearOffsideSnapshot();
        score[t]++;
        int sc = lastTouch >= 0 && team(lastTouch) == t ? lastTouch : (shotBy >= 0 && team(shotBy) == t ? shotBy : (t == 0 ? 9 : 20));
        int as = lastPasser >= 0 && team(lastPasser) == t && lastPasser != sc && clock - lastPassAt < 8f ? lastPasser : -1;
        goals.add(new GoalLog(t, minute(), key[sc], as < 0 ? null : key[as]));
        stats.goal(sc, as, t);
        recordPlayerStat(sc, "goals");
        recordPlayerStat(as, "assists");
        scored[sc]++;
        lastScorer = sc;
        lastAssist = as;
        goalSeq++;
        celebrationSequence = goalSeq;
        celebrationPlayer = sc;
        celebrationElapsed = 0f;
        event = "GOL! " + nameOf(sc) + (as >= 0 ? " (assist " + nameOf(as) + ")" : "");
        eventAt = clock;
        bvx = bvy = ballVz = 0;
        ballSpin = 0f;
        ballHeight = previousBallHeight = MatchBallPhysics.BALL_RADIUS;
        owner = -1;
        shotLive = false;
        stoppage = 3.0f;
        kickoffTeam = 1 - t;
    }

    // ------------------------------------------------------------------ bantuan

    private int nearestOfTeam(int t, float px0, float py0, boolean skipKeeper, int exclude) {
        int off = t == 0 ? 0 : 11, best = -1;
        float bd = 1e9f;
        for (int i = off; i < off + 11; i++) {
            if (i == exclude || (skipKeeper && keeper[i])) continue;
            float d = dist(x[i], y[i], px0, py0);
            if (d < bd) { bd = d; best = i; }
        }
        return best;
    }

    static float dist(float ax, float ay, float bx, float by) {
        float dx = ax - bx, dy = ay - by;
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    static float segDist(float ax, float ay, float bx, float by, float px, float py) {
        float dx = bx - ax, dy = by - ay;
        float l2 = dx * dx + dy * dy;
        float t = l2 <= 0 ? 0 : ((px - ax) * dx + (py - ay) * dy) / l2;
        t = Math.max(0, Math.min(1, t));
        return dist(ax + dx * t, ay + dy * t, px, py);
    }

    static float clamp(float v, float lo, float hi) { return v < lo ? lo : v > hi ? hi : v; }

    /** Hasil dalam bentuk MatchEngine.Result (side 0 = tuan rumah) untuk ditulis ke save. */
    public MatchEngine.Result toResult(boolean mineIsHome, long seed) {
        List<MatchEngine.Goal> list = new ArrayList<>();
        for (GoalLog g : goals) {
            boolean homeGoal = (g.team == 0) == mineIsHome;
            list.add(new MatchEngine.Goal(homeGoal ? 0 : 1, g.minute, g.scorer, g.assist));
        }
        int hg = mineIsHome ? score[0] : score[1], ag = mineIsHome ? score[1] : score[0];
        return new MatchEngine.Result(hg, ag, 0, 0, list, seed);
    }
}
