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

    private MatchBallPhysics() { }

    static void launch(PlayMatch match, float horizontalX, float horizontalZ, float verticalSpeed) {
        if (match == null) throw new IllegalArgumentException("Match state is required");
        match.bvx = finiteOrZero(horizontalX);
        match.bvy = finiteOrZero(horizontalZ);
        match.ballHeight = Math.max(BALL_RADIUS,
                Float.isFinite(match.ballHeight) ? match.ballHeight : BALL_RADIUS);
        match.ballVz = clamp(finiteOrZero(verticalSpeed), -12f, 12f);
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
        float dragPerSecond = airborne ? 0.18f : 2.0f;
        float damping = Math.max(0f, 1f - dragPerSecond * dt);
        match.bvx = finiteOrZero(match.bvx) * damping;
        match.bvy = finiteOrZero(match.bvy) * damping;
    }

    private static float finiteOrZero(float value) {
        return Float.isFinite(value) ? value : 0f;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
