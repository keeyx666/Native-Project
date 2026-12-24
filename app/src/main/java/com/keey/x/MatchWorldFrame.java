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
    public final int[] playerMovementStyle = new int[PLAYER_COUNT];
    public final int[] playerSleeveStyle = new int[PLAYER_COUNT];
    public final int[] playerSocksStyle = new int[PLAYER_COUNT];
    public final int[] playerKitPrimaryColor = new int[PLAYER_COUNT];
    public final int[] playerKitSecondaryColor = new int[PLAYER_COUNT];
    public final int[] playerBootColor = new int[PLAYER_COUNT];
    public final int[] playerState = new int[PLAYER_COUNT];
    public final boolean[] playerHasBall = new boolean[PLAYER_COUNT];
    public final float[] officialX = new float[OFFICIAL_COUNT];
    public final float[] officialZ = new float[OFFICIAL_COUNT];
    public final float[] officialYawRadians = new float[OFFICIAL_COUNT];
    public final float[] officialSpeedMetersPerSecond = new float[OFFICIAL_COUNT];
    public int raisedAssistant = -1;
    public float ballX, ballY, ballZ, ballSpin;
    public boolean ballAirborne, ballInPlay, finished;
    public int homeGoals, awayGoals, matchTick, simulationTick;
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

    /** Copy every render-relevant field from another snapshot. */
    public MatchWorldFrame copyFrom(MatchWorldFrame source) {
        if (source == null) throw new IllegalArgumentException("Snapshot replay kosong");
        copy(source.playerX, playerX); copy(source.playerZ, playerZ);
        copy(source.playerYawRadians, playerYawRadians); copy(source.playerSpeedMetersPerSecond, playerSpeedMetersPerSecond);
        copy(source.playerAccelerationForward, playerAccelerationForward);
        copy(source.playerAccelerationLateral, playerAccelerationLateral);
        copy(source.playerGaitPhase, playerGaitPhase);
        copy(source.playerHairStyle, playerHairStyle); copy(source.playerVisualSeed, playerVisualSeed);
        copy(source.playerMovementStyle, playerMovementStyle);
        copy(source.playerSleeveStyle, playerSleeveStyle); copy(source.playerSocksStyle, playerSocksStyle);
        copy(source.playerKitPrimaryColor, playerKitPrimaryColor);
        copy(source.playerKitSecondaryColor, playerKitSecondaryColor); copy(source.playerBootColor, playerBootColor);
        copy(source.playerState, playerState);
        copy(source.playerHasBall, playerHasBall);
        copy(source.officialX, officialX); copy(source.officialZ, officialZ);
        copy(source.officialYawRadians, officialYawRadians);
        copy(source.officialSpeedMetersPerSecond, officialSpeedMetersPerSecond);
        raisedAssistant = source.raisedAssistant;
        ballX = source.ballX; ballY = source.ballY; ballZ = source.ballZ; ballSpin = source.ballSpin;
        ballAirborne = source.ballAirborne; ballInPlay = source.ballInPlay; finished = source.finished;
        homeGoals = source.homeGoals; awayGoals = source.awayGoals;
        matchTick = source.matchTick; simulationTick = source.simulationTick;
        celebrationSequence = source.celebrationSequence; celebrationPlayer = source.celebrationPlayer;
        celebrationSeconds = source.celebrationSeconds;
        actionSequence = source.actionSequence; actionPlayer = source.actionPlayer; actionType = source.actionType;
        actionSeconds = source.actionSeconds; actionDirection = source.actionDirection;
        contactVictim = source.contactVictim; contactVictimSeconds = source.contactVictimSeconds;
        contactVictimDirection = source.contactVictimDirection;
        copy(source.previousVelocityX, previousVelocityX); copy(source.previousVelocityZ, previousVelocityZ);
        copy(source.gaitPhaseAccumulator, gaitPhaseAccumulator);
        System.arraycopy(source.previousIdentity, 0, previousIdentity, 0, previousIdentity.length);
        previousCaptureTick = source.previousCaptureTick;
        return this;
    }

    /** Interpolate a pair of recorded snapshots without allocating per displayed frame. */
    static MatchWorldFrame interpolate(MatchWorldFrame from, MatchWorldFrame to, float amount,
            MatchWorldFrame destination) {
        if (from == null || to == null || destination == null)
            throw new IllegalArgumentException("Frame replay tidak lengkap");
        float t = clamp(Float.isFinite(amount) ? amount : 0f, 0f, 1f);
        destination.copyFrom(t < 0.5f ? from : to);
        lerp(from.playerX, to.playerX, destination.playerX, t);
        lerp(from.playerZ, to.playerZ, destination.playerZ, t);
        lerpAngles(from.playerYawRadians, to.playerYawRadians, destination.playerYawRadians, t);
        lerp(from.playerSpeedMetersPerSecond, to.playerSpeedMetersPerSecond, destination.playerSpeedMetersPerSecond, t);
        lerp(from.playerAccelerationForward, to.playerAccelerationForward, destination.playerAccelerationForward, t);
        lerp(from.playerAccelerationLateral, to.playerAccelerationLateral, destination.playerAccelerationLateral, t);
        lerp(from.playerGaitPhase, to.playerGaitPhase, destination.playerGaitPhase, t);
        lerp(from.officialX, to.officialX, destination.officialX, t);
        lerp(from.officialZ, to.officialZ, destination.officialZ, t);
        lerpAngles(from.officialYawRadians, to.officialYawRadians, destination.officialYawRadians, t);
        lerp(from.officialSpeedMetersPerSecond, to.officialSpeedMetersPerSecond,
                destination.officialSpeedMetersPerSecond, t);
        destination.ballX = mix(from.ballX, to.ballX, t);
        destination.ballY = mix(from.ballY, to.ballY, t);
        destination.ballZ = mix(from.ballZ, to.ballZ, t);
        destination.ballSpin = mix(from.ballSpin, to.ballSpin, t);
        destination.celebrationSeconds = mix(from.celebrationSeconds, to.celebrationSeconds, t);
        destination.actionSeconds = mix(from.actionSeconds, to.actionSeconds, t);
        destination.actionDirection = mix(from.actionDirection, to.actionDirection, t);
        destination.contactVictimSeconds = mix(from.contactVictimSeconds, to.contactVictimSeconds, t);
        destination.contactVictimDirection = mix(from.contactVictimDirection, to.contactVictimDirection, t);
        destination.matchTick = Math.round(mix(from.matchTick, to.matchTick, t));
        destination.simulationTick = Math.round(mix(from.simulationTick, to.simulationTick, t));
        return destination;
    }

    private static void copy(float[] source, float[] target) {
        System.arraycopy(source, 0, target, 0, Math.min(source.length, target.length));
    }
    private static void copy(int[] source, int[] target) {
        System.arraycopy(source, 0, target, 0, Math.min(source.length, target.length));
    }
    private static void copy(boolean[] source, boolean[] target) {
        System.arraycopy(source, 0, target, 0, Math.min(source.length, target.length));
    }
    private static float mix(float a, float b, float t) { return a + (b - a) * t; }
    private static void lerp(float[] a, float[] b, float[] out, float t) {
        for (int i = 0; i < out.length; i++) out[i] = mix(a[i], b[i], t);
    }
    private static void lerpAngles(float[] a, float[] b, float[] out, float t) {
        for (int i = 0; i < out.length; i++) {
            float delta = (float) Math.atan2(Math.sin(b[i] - a[i]), Math.cos(b[i] - a[i]));
            out[i] = a[i] + delta * t;
        }
    }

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
        int absoluteTick = sim.simulationTick();
        int elapsedTicks = previousCaptureTick == Integer.MIN_VALUE ? 0 : absoluteTick - previousCaptureTick;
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
            int customHair = sim.hairStyle(i);
            playerHairStyle[i] = customHair >= 0 ? customHair
                    : Math.floorMod(visualSeed ^ (visualSeed >>> 16), 3);
            playerMovementStyle[i] = sim.motionStyle(i);
            int sleeveStyle = sim.sleeveStyle(i);
            int socksStyle = sim.socksStyle(i);
            playerSleeveStyle[i] = sleeveStyle < 0 ? 0 : sleeveStyle;
            playerSocksStyle[i] = socksStyle < 0 ? 0 : socksStyle;
            playerKitPrimaryColor[i] = sim.kitPrimaryColor(i);
            playerKitSecondaryColor[i] = sim.kitSecondaryColor(i);
            playerBootColor[i] = sim.bootColor(i);

            playerHasBall[i] = i == sim.owner;
            playerState[i] = sim.keeper[i] ? STATE_GOALKEEPER
                    : speed < 0.35f ? STATE_IDLE
                    : speed < 2.0f ? STATE_WALK
                    : speed < 5.5f ? STATE_RUN : STATE_SPRINT;
        }
        if (newTick) previousCaptureTick = absoluteTick;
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
        simulationTick = Math.max(0, sim.simulationTick());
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