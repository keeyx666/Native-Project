package com.keey.x;

/**
 * Reusable render-thread snapshot of a live match.
 *
 * Match simulation remains renderer-independent. A 3D renderer maps pitch metres to world X/Z,
 * uses yaw for player heading, and selects clips from the locomotion/action state.
 * Call capture once per rendered frame; this object reuses fixed arrays and performs no allocations.
 */
public final class MatchWorldFrame {
    public static final int PLAYER_COUNT = PlayMatch.N;
    public static final int STATE_IDLE = 0, STATE_WALK = 1, STATE_RUN = 2, STATE_SPRINT = 3, STATE_GOALKEEPER = 4;
    public final float[] playerX = new float[PLAYER_COUNT];
    public final float[] playerZ = new float[PLAYER_COUNT];
    public final float[] playerYawRadians = new float[PLAYER_COUNT];
    public final float[] playerSpeed = new float[PLAYER_COUNT];
    public final int[] playerState = new int[PLAYER_COUNT];
    public final boolean[] playerControlled = new boolean[PLAYER_COUNT];
    public final boolean[] playerHasBall = new boolean[PLAYER_COUNT];
    public float ballX, ballZ;
    public boolean ballInPlay;
    public int homeGoals, awayGoals;
    public float matchSeconds;
    public boolean finished;

    public MatchWorldFrame capture(PlayMatch game, float alpha) {
        if (game == null) throw new IllegalArgumentException("Match state is required");
        float blend = clamp(Float.isFinite(alpha) ? alpha : 0f, 0f, 1f);
        for (int i = 0; i < PLAYER_COUNT; i++) {
            float dx = game.x[i] - game.px[i];
            float dz = game.y[i] - game.py[i];
            playerX[i] = lerp(game.px[i], game.x[i], blend);
            playerZ[i] = lerp(game.py[i], game.y[i], blend);
            float speed = (float) Math.sqrt(dx * dx + dz * dz) / PlayMatch.DT;
            playerSpeed[i] = Float.isFinite(speed) ? speed : 0f;
            playerYawRadians[i] = (float) Math.atan2(game.fy[i], game.fx[i]);
            playerControlled[i] = i == game.controlled;
            playerHasBall[i] = i == game.owner;
            playerState[i] = game.keeper[i] ? STATE_GOALKEEPER
                    : speed < 0.35f ? STATE_IDLE
                    : speed < 2.0f ? STATE_WALK
                    : speed < 5.5f ? STATE_RUN : STATE_SPRINT;
        }
        ballX = lerp(game.pbx, game.bx, blend);
        ballZ = lerp(game.pby, game.by, blend);
        ballInPlay = !game.finished;
        homeGoals = game.score[0];
        awayGoals = game.score[1];
        matchSeconds = game.clock;
        finished = game.finished;
        return this;
    }

    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }
    private static float clamp(float value, float min, float max) { return Math.max(min, Math.min(max, value)); }
}