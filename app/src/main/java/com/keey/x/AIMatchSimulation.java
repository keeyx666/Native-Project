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
    private MatchReplay.Recorder replayRecorder;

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
        engine.finishNow();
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

    /** Begin recording before the first tick so Watch and Skip produce the same replay. */
    public void prepareReplay(String homeName, String awayName) {
        if (replayRecorder != null) return;
        replayRecorder = new MatchReplay.Recorder(homeName, awayName, seed, mineIsHome, engine);
        engine.setReplayRecorder(replayRecorder);
    }

    /** Persist the completed match replay into the app-private replay library. */
    public String saveReplay(android.content.Context context) throws java.io.IOException {
        if (replayRecorder == null) throw new IllegalStateException("Perekam replay belum disiapkan.");
        if (!engine.finished) engine.finishNow();
        replayRecorder.capture(engine);
        return MatchReplay.Store.save(context, replayRecorder);
    }

    public int recordedReplayFrames() {
        return replayRecorder == null ? 0 : replayRecorder.frameCount();
    }

    /** Package-private read-only bridge for the spectator renderer. */
    PlayMatch renderState() { return engine; }
}