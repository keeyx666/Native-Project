package com.keey.x;

import org.json.JSONException;
import org.json.JSONObject;
import java.util.List;
import java.util.Map;

/**
 * Full AI-vs-AI match session for career fixtures.
 *
 * Team 0 is always the user's club for tactics/roster purposes, irrespective of home/away.
 * No human input is forwarded to PlayMatch: both sides are driven by the engine AI from kick-off.
 * Skip Match advances the same deterministic 60 Hz simulation to full-time rather than generating
 * a separate score.
 */
public final class AIMatchSimulation {
    private final PlayMatch engine;
    private final boolean mineIsHome;
    private final long seed;
    private final long userTeamId, opponentTeamId;

    public AIMatchSimulation(List<MatchEngine.Player> mine, List<MatchEngine.Player> opponent,
            Map<String, String> names, long seed, Tactics tactics,
            List<MatchEngine.Player> bench, boolean mineIsHome,
            long userTeamId, long opponentTeamId) {
        if (mine == null || mine.size() < 7) throw new IllegalArgumentException("Minimal tujuh pemain utama diperlukan.");
        if (opponent == null || opponent.size() < 7) throw new IllegalArgumentException("Minimal tujuh pemain lawan diperlukan.");
        if (userTeamId <= 0 || opponentTeamId <= 0 || userTeamId == opponentTeamId)
            throw new IllegalArgumentException("ID kedua tim tidak valid.");
        this.mineIsHome = mineIsHome;
        this.seed = seed;
        this.userTeamId = userTeamId;
        this.opponentTeamId = opponentTeamId;
        this.engine = new PlayMatch(mine, opponent, names, seed, tactics, bench);
    }

    /** Advance only the autonomous match AI. */
    public void step() { engine.step(); }

    public boolean isFinished() { return engine.finished; }

    public int homeGoals() { return mineIsHome ? engine.score[0] : engine.score[1]; }
    public int awayGoals() { return mineIsHome ? engine.score[1] : engine.score[0]; }
    public int minute() { return engine.minute(); }

    /** Simulate all remaining match ticks. Used by Skip Match and early exit confirmation. */
    public void finishNow() {
        int guard = 0;
        // The match clock pauses for half-time and every goal celebration. Allow up to
        // one full match-length of stoppage time as a hard safety bound, rather than
        // cutting the simulation off just after 90 minutes of clock time.
        int regulationTicks = (int) Math.ceil(PlayMatch.REAL_SECONDS / PlayMatch.DT);
        int maxTicks = regulationTicks * 2 + 8;
        while (!engine.finished && guard++ < maxTicks) engine.step();
        if (!engine.finished) throw new IllegalStateException("Simulasi AI tidak mencapai peluit akhir.");
    }

    /** Authoritative score, goals, scorers and assists from this completed simulation. */
    public MatchEngine.Result result() {
        if (!engine.finished) throw new IllegalStateException("Hasil belum tersedia sebelum peluit akhir.");
        return engine.toResult(mineIsHome, seed);
    }

    /** Actual team/player match counters, scoped by the real club IDs. */
    public JSONObject statisticsSnapshot() throws JSONException {
        if (!engine.finished) throw new IllegalStateException("Statistik final tersedia setelah peluit akhir.");
        return engine.statisticsSnapshot(userTeamId, opponentTeamId, mineIsHome);
    }

    /** Package-private read-only bridge for the spectator renderer. */
    PlayMatch renderState() { return engine; }
}