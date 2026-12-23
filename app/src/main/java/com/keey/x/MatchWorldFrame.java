package com.keey.x;

/**
 * Reusable render-thread snapshot for the all-AI spectator match.
 * LiveMatchSim coordinates are normalized; this frame maps them to pitch metres (105 x 68).
 * Reuse one instance per scene. capture() performs no array or object allocation.
 */
public final class MatchWorldFrame {
    public static final int PLAYER_COUNT = LiveMatchSim.N;
    public static final int STATE_IDLE = 0, STATE_WALK = 1, STATE_RUN = 2, STATE_SPRINT = 3, STATE_GOALKEEPER = 4;
    public final float[] playerX = new float[PLAYER_COUNT];
    public final float[] playerZ = new float[PLAYER_COUNT];
    public final float[] playerYawRadians = new float[PLAYER_COUNT];
    public final float[] playerSpeedMetersPerMatchSecond = new float[PLAYER_COUNT];
    public final int[] playerState = new int[PLAYER_COUNT];
    public final boolean[] playerHasBall = new boolean[PLAYER_COUNT];
    public float ballX, ballY, ballZ;
    public boolean ballAirborne, ballInPlay;
    public int homeGoals, awayGoals, matchTick;
    public boolean finished;

    public MatchWorldFrame capture(LiveMatchSim sim, float alpha) {
        if (sim == null) throw new IllegalArgumentException("Spectator match simulation is required");
        float blend = clamp(Float.isFinite(alpha) ? alpha : 0f, 0f, 1f);
        for (int i = 0; i < PLAYER_COUNT; i++) {
            float dx = (sim.x[i] - sim.px[i]) * PlayMatch.LEN;
            float dz = (sim.y[i] - sim.py[i]) * PlayMatch.WID;
            playerX[i] = lerp(sim.px[i], sim.x[i], blend) * PlayMatch.LEN;
            playerZ[i] = lerp(sim.py[i], sim.y[i], blend) * PlayMatch.WID;
            float speed = (float) Math.sqrt(dx * dx + dz * dz);
            playerSpeedMetersPerMatchSecond[i] = Float.isFinite(speed) ? speed : 0f;
            playerYawRadians[i] = speed > 0.03f ? (float) Math.atan2(dz, dx) : (i < 11 ? 0f : (float) Math.PI);
            playerHasBall[i] = i == sim.owner;
            playerState[i] = sim.keeper[i] ? STATE_GOALKEEPER
                    : speed < 0.20f ? STATE_IDLE
                    : speed < 1.5f ? STATE_WALK
                    : speed < 4.0f ? STATE_RUN : STATE_SPRINT;
        }
        ballX = lerp(sim.pbx, sim.bx, blend) * PlayMatch.LEN;
        ballY = lerp(sim.previousBallHeight, sim.ballHeight, blend);
        ballAirborne = ballY > 0.025f;
        ballZ = lerp(sim.pby, sim.by, blend) * PlayMatch.WID;
        ballInPlay = !sim.finished();
        homeGoals = sim.homeGoals;
        awayGoals = sim.awayGoals;
        matchTick = sim.tick;
        finished = sim.finished();
        return this;
    }

    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }
    private static float clamp(float value, float min, float max) { return Math.max(min, Math.min(max, value)); }
}