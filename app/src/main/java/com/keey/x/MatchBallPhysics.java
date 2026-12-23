package com.keey.x;

/**
 * Deterministic vertical ball flight for the AI match engine.
 * Coordinates are metres; ballHeight is measured to the ball centre above the turf.
 */
final class MatchBallPhysics {
    static final float GRAVITY = 9.81f;
    static final float BALL_RADIUS = 0.11f;
    static final float GOAL_CROSSBAR_HEIGHT = 2.44f;
    static final float HEADER_REACH_HEIGHT = 1.85f;
    static final float KEEPER_REACH_HEIGHT = 2.20f;
    private static final float BOUNCE_RESTITUTION = 0.38f;
    private static final float MIN_BOUNCE_SPEED = 1.35f;
    private static final float MAGNUS_COEFFICIENT = 0.018f;
    private static final float MAX_CURVE_ACCELERATION = 3.5f;

    private MatchBallPhysics() { }

    static void launch(PlayMatch match, float horizontalX, float horizontalZ, float verticalSpeed) {
        launch(match, horizontalX, horizontalZ, verticalSpeed, 0f);
    }

    static void launch(PlayMatch match, float horizontalX, float horizontalZ,
            float verticalSpeed, float sideSpin) {
        if (match == null) throw new IllegalArgumentException("Match state is required");
        match.bvx = finiteOrZero(horizontalX);
        match.bvy = finiteOrZero(horizontalZ);
        match.ballHeight = Math.max(BALL_RADIUS,
                Float.isFinite(match.ballHeight) ? match.ballHeight : BALL_RADIUS);
        match.ballVz = clamp(finiteOrZero(verticalSpeed), -12f, 12f);
        match.ballSpin = clamp(finiteOrZero(sideSpin), -4f, 4f);
    }

    /** Integrate one fixed 1/60-second step with gravity, restitution and rolling resistance. */
    static void advance(PlayMatch match) {
        if (match == null) throw new IllegalArgumentException("Match state is required");

        float dt = PlayMatch.DT;
        float height = Float.isFinite(match.ballHeight)
                ? Math.max(BALL_RADIUS, match.ballHeight) : BALL_RADIUS;
        float verticalVelocity = finiteOrZero(match.ballVz);
        float nextHeight = height + verticalVelocity * dt - 0.5f * GRAVITY * dt * dt;
        verticalVelocity -= GRAVITY * dt;

        if (nextHeight <= BALL_RADIUS) {
            nextHeight = BALL_RADIUS;
            if (verticalVelocity < -MIN_BOUNCE_SPEED) {
                verticalVelocity = -verticalVelocity * BOUNCE_RESTITUTION;
            } else {
                verticalVelocity = 0f;
            }
        }

        match.ballHeight = nextHeight;
        match.ballVz = verticalVelocity;
        match.bx += finiteOrZero(match.bvx) * dt;
        match.by += finiteOrZero(match.bvy) * dt;

        boolean airborne = nextHeight > BALL_RADIUS + 0.015f || Math.abs(verticalVelocity) > 0.2f;
        float horizontalX = finiteOrZero(match.bvx);
        float horizontalZ = finiteOrZero(match.bvy);
        float horizontalSpeed = (float) Math.sqrt(horizontalX * horizontalX + horizontalZ * horizontalZ);
        float spin = clamp(finiteOrZero(match.ballSpin), -4f, 4f);
        if (airborne && horizontalSpeed > 0.1f && Math.abs(spin) > 0.01f) {
            float curveAcceleration = clamp(spin * horizontalSpeed * MAGNUS_COEFFICIENT,
                    -MAX_CURVE_ACCELERATION, MAX_CURVE_ACCELERATION);
            float curveScale = curveAcceleration * dt / horizontalSpeed;
            float curveX = -horizontalZ * curveScale;
            float curveZ = horizontalX * curveScale;
            horizontalX += curveX;
            horizontalZ += curveZ;
        }
        float dragPerSecond = airborne ? 0.18f : 2.0f;
        float damping = Math.max(0f, 1f - dragPerSecond * dt);
        match.bvx = finiteOrZero(horizontalX) * damping;
        match.bvy = finiteOrZero(horizontalZ) * damping;
        float spinDecay = airborne ? 0.35f : 2.4f;
        match.ballSpin = spin * Math.max(0f, 1f - spinDecay * dt);
    }

    private static float finiteOrZero(float value) {
        return Float.isFinite(value) ? value : 0f;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
