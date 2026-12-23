package com.keey.x;

/**
 * Reusable data-only snapshot for the native 3D spectator renderer.
 * Coordinates are pitch metres (105 x 68); renderer world axes map pitch X/Z and height Y.
 * Both teams are AI controlled. There is no selected user-controlled player.
 */
public final class MatchWorldFrame {
    public static final int PLAYER_COUNT = PlayMatch.N;
    public static final int OFFICIAL_COUNT = MatchOfficials.COUNT;
    public static final int STATE_IDLE = 0;
    public static final int STATE_WALK = 1;
    public static final int STATE_RUN = 2;
    public static final int STATE_SPRINT = 3;
    public static final int STATE_GOALKEEPER = 4;

    public final float[] playerX = new float[PLAYER_COUNT];
    public final float[] playerZ = new float[PLAYER_COUNT];
    public final float[] playerYawRadians = new float[PLAYER_COUNT];
    public final float[] playerSpeedMetersPerSecond = new float[PLAYER_COUNT];
    public final float[] playerAccelerationForward = new float[PLAYER_COUNT];
    public final float[] playerAccelerationLateral = new float[PLAYER_COUNT];
    /** Cumulative gait phase advanced by actual pitch distance, not render time. */
    public final float[] playerGaitPhase = new float[PLAYER_COUNT];
    public final int[] playerHairStyle = new int[PLAYER_COUNT];
    public final int[] playerVisualSeed = new int[PLAYER_COUNT];
    public final int[] playerState = new int[PLAYER_COUNT];
    public final boolean[] playerHasBall = new boolean[PLAYER_COUNT];
    public final float[] officialX = new float[OFFICIAL_COUNT];
    public final float[] officialZ = new float[OFFICIAL_COUNT];
    public final float[] officialYawRadians = new float[OFFICIAL_COUNT];
    public final float[] officialSpeedMetersPerSecond = new float[OFFICIAL_COUNT];
    public int raisedAssistant = -1;
    public float ballX, ballY, ballZ, ballSpin;
    public boolean ballAirborne, ballInPlay, finished;
    public int homeGoals, awayGoals, matchTick;
    public int celebrationSequence, celebrationPlayer = -1;
    public float celebrationSeconds;
    public int actionSequence, actionPlayer = -1, actionType = PlayMatch.ACTION_NONE;
    public float actionSeconds, actionDirection;
    public int contactVictim = -1;
    public float contactVictimSeconds, contactVictimDirection;

    private final float[] previousVelocityX = new float[PLAYER_COUNT];
    private final float[] previousVelocityZ = new float[PLAYER_COUNT];
    private final float[] gaitPhaseAccumulator = new float[PLAYER_COUNT];
    private final String[] previousIdentity = new String[PLAYER_COUNT];
    private int previousCaptureTick = Integer.MIN_VALUE;

    public MatchWorldFrame capture(AIMatchSimulation match, float alpha) {
        if (match == null) throw new IllegalArgumentException("AI match is required");
        captureEngine(match.renderState(), alpha);
        homeGoals = match.homeGoals();
        awayGoals = match.awayGoals();
        finished = match.isFinished();
        ballInPlay = !finished;
        return this;
    }

    /** Capture the autonomous match engine using engine-team score ordering. */
    public MatchWorldFrame capture(PlayMatch sim, float alpha) {
        if (sim == null) throw new IllegalArgumentException("Match state is required");
        captureEngine(sim, alpha);
        homeGoals = sim.score[0];
        awayGoals = sim.score[1];
        finished = sim.finished;
        ballInPlay = !finished;
        return this;
    }

    private void captureEngine(PlayMatch sim, float alpha) {
        float blend = clamp(Float.isFinite(alpha) ? alpha : 0f, 0f, 1f);
        int tick = Math.max(0, Math.round(sim.clock / PlayMatch.DT));
        int elapsedTicks = previousCaptureTick == Integer.MIN_VALUE ? 0 : tick - previousCaptureTick;
        boolean newTick = previousCaptureTick == Integer.MIN_VALUE || elapsedTicks != 0;
        for (int i = 0; i < PLAYER_COUNT; i++) {
            float dx = sim.x[i] - sim.px[i];
            float dz = sim.y[i] - sim.py[i];
            playerX[i] = lerp(sim.px[i], sim.x[i], blend);
            playerZ[i] = lerp(sim.py[i], sim.y[i], blend);
            float velocityX = dx / PlayMatch.DT;
            float velocityZ = dz / PlayMatch.DT;
            float speed = (float) Math.sqrt(dx * dx + dz * dz) / PlayMatch.DT;
            playerSpeedMetersPerSecond[i] = Float.isFinite(speed) ? speed : 0f;
            playerYawRadians[i] = (float) Math.atan2(sim.fy[i], sim.fx[i]);

            String identity = sim.keyOf(i);
            boolean identityChanged = !sameIdentity(identity, previousIdentity[i]);
            if (newTick) {
                if (identityChanged || elapsedTicks < 0) {
                    // A substitute/new match starts a fresh gait cycle; never inherit the
                    // outgoing player's accumulated foot phase or velocity.
                    gaitPhaseAccumulator[i] = 0f;
                    playerAccelerationForward[i] = 0f;
                    playerAccelerationLateral[i] = 0f;
                } else {
                    float ax = 0f, az = 0f;
                    if (elapsedTicks > 0 && elapsedTicks <= 8) {
                        float divisor = elapsedTicks * PlayMatch.DT;
                        ax = (velocityX - previousVelocityX[i]) / divisor;
                        az = (velocityZ - previousVelocityZ[i]) / divisor;
                    }
                    float facingX = finite(sim.fx[i], 1f);
                    float facingZ = finite(sim.fy[i], 0f);
                    float facingLength = (float) Math.sqrt(facingX * facingX + facingZ * facingZ);
                    if (facingLength > 0.001f) {
                        facingX /= facingLength;
                        facingZ /= facingLength;
                    } else {
                        facingX = 1f;
                        facingZ = 0f;
                    }
                    playerAccelerationForward[i] = clamp(ax * facingX + az * facingZ, -18f, 18f);
                    playerAccelerationLateral[i] = clamp(-ax * facingZ + az * facingX, -18f, 18f);

                    // One full left/right gait cycle corresponds to a distance-scaled stride.
                    // This makes foot cadence follow actual travel, avoiding treadmill legs.
                    float movement = clamp(speed / 6.4f, 0f, 1f);
                    float strideLength = 1.0f + 1.67f * movement;
                    float distance = (float) Math.sqrt(dx * dx + dz * dz);
                    if (Float.isFinite(distance) && distance > 0f)
                        gaitPhaseAccumulator[i] += distance / strideLength
                                * (float) (Math.PI * 2.0);
                }
                previousVelocityX[i] = finite(velocityX, 0f);
                previousVelocityZ[i] = finite(velocityZ, 0f);
                previousIdentity[i] = identity;
            }
            playerGaitPhase[i] = gaitPhaseAccumulator[i];

            int visualSeed = identity == null ? i * 0x45d9f3b : identity.hashCode();
            playerVisualSeed[i] = visualSeed;
            playerHairStyle[i] = Math.floorMod(visualSeed ^ (visualSeed >>> 16), 3);

            playerHasBall[i] = i == sim.owner;
            playerState[i] = sim.keeper[i] ? STATE_GOALKEEPER
                    : speed < 0.35f ? STATE_IDLE
                    : speed < 2.0f ? STATE_WALK
                    : speed < 5.5f ? STATE_RUN : STATE_SPRINT;
        }
        if (newTick) previousCaptureTick = tick;
        for (int i = 0; i < OFFICIAL_COUNT; i++) {
            officialX[i] = sim.officials.renderX(i, blend);
            officialZ[i] = sim.officials.renderY(i, blend);
            officialYawRadians[i] = sim.officials.renderYaw(i);
            officialSpeedMetersPerSecond[i] = sim.officials.speedMetersPerSecond(i);
        }
        raisedAssistant = sim.officials.raisedAssistant(sim.clock);
        ballX = lerp(sim.pbx, sim.bx, blend);
        ballY = lerp(sim.previousBallHeight, sim.ballHeight, blend);
        ballZ = lerp(sim.pby, sim.by, blend);
        ballSpin = sim.ballSpin;
        ballAirborne = sim.ballHeight > MatchBallPhysics.BALL_RADIUS + 0.04f
                || Math.abs(sim.ballVz) > 0.25f;
        matchTick = tick;
        celebrationSequence = sim.celebrationSequence;
        celebrationPlayer = sim.celebrationPlayer;
        celebrationSeconds = Float.isFinite(sim.celebrationElapsed)
                ? Math.max(0f, sim.celebrationElapsed) : 0f;
        actionSequence = sim.actionSequence;
        actionPlayer = sim.actionPlayer;
        actionType = sim.actionType;
        actionSeconds = Float.isFinite(sim.actionElapsed) ? Math.max(0f, sim.actionElapsed) : 0f;
        actionDirection = Float.isFinite(sim.actionDirection) ? sim.actionDirection : 0f;
        contactVictim = sim.contactVictim;
        contactVictimSeconds = Float.isFinite(sim.contactVictimElapsed)
                ? Math.max(0f, sim.contactVictimElapsed) : 0f;
        contactVictimDirection = Float.isFinite(sim.contactVictimDirection)
                ? sim.contactVictimDirection : 0f;
    }

    private static boolean sameIdentity(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }
    private static float finite(float value, float fallback) { return Float.isFinite(value) ? value : fallback; }
    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }
    private static float clamp(float v, float min, float max) { return Math.max(min, Math.min(max, v)); }
}