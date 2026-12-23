package com.keey.x;

/**
 * Deterministic ball-flight targets shared by spectator AI.
 * All inputs and outputs use pitch metres and the match's fixed simulation time.
 */
final class MatchBallPrediction {
    private static final float GOAL_LINE_MARGIN = 0.45f;
    private static final float HEADER_TARGET_HEIGHT = 1.48f;
    private static final float MAX_AERIAL_LOOKAHEAD = 1.20f;

    static final class KeeperTarget {
        final boolean valid;
        final float y;
        final float timeToGoal;
        final float crossingHeight;

        KeeperTarget(boolean valid, float y, float timeToGoal, float crossingHeight) {
            this.valid = valid;
            this.y = y;
            this.timeToGoal = timeToGoal;
            this.crossingHeight = crossingHeight;
        }
    }

    static final class AerialTarget {
        final boolean valid;
        final float x;
        final float y;
        final float time;
        final float height;

        AerialTarget(boolean valid, float x, float y, float time, float height) {
            this.valid = valid;
            this.x = x;
            this.y = y;
            this.time = time;
            this.height = height;
        }
    }

    private MatchBallPrediction() { }

    /**
     * Predict where a shot will cross the defending goal line. Better keepers
     * commit more of their movement toward the predicted crossing point.
     * Low shots that would have bounced before the line remain valid at turf height.
     */
    static KeeperTarget keeperTarget(int defendingTeam, float bx, float by,
            float bvx, float bvy, float ballHeight, float ballVz,
            float keeperY, float keeperAbility) {
        if ((defendingTeam != 0 && defendingTeam != 1)
                || !finite(bx, by, bvx, bvy, ballHeight, ballVz, keeperY, keeperAbility)
                || Math.abs(bvx) < 0.05f) {
            return invalidKeeper(keeperY);
        }

        float goalX = defendingTeam == 0 ? 0f : PlayMatch.LEN;
        float time = (goalX - bx) / bvx;
        if (!Float.isFinite(time) || time < 0.08f || time > 3.2f) {
            return invalidKeeper(keeperY);
        }

        float crossingY = by + bvy * time;
        float height = ballHeight + ballVz * time
                - 0.5f * MatchBallPhysics.GRAVITY * time * time;
        float centre = PlayMatch.WID * 0.5f;
        if (!Float.isFinite(crossingY) || !Float.isFinite(height)
                || Math.abs(crossingY - centre) > PlayMatch.GOAL_HALF + GOAL_LINE_MARGIN
                || height > MatchBallPhysics.GOAL_CROSSBAR_HEIGHT - MatchBallPhysics.BALL_RADIUS) {
            return invalidKeeper(keeperY);
        }

        float safeHalfWidth = Math.max(0.2f, PlayMatch.GOAL_HALF - 0.18f);
        float targetY = clamp(crossingY, centre - safeHalfWidth, centre + safeHalfWidth);
        float ability = clamp(keeperAbility, 60f, 260f);
        float commitment = clamp(0.58f + (ability - 120f) * 0.0013f, 0.50f, 0.85f);
        float anticipatedY = keeperY + (targetY - keeperY) * commitment;
        if (!Float.isFinite(anticipatedY)) return invalidKeeper(keeperY);
        return new KeeperTarget(true, anticipatedY, time,
                Math.max(MatchBallPhysics.BALL_RADIUS, height));
    }

    /**
     * Predict a useful aerial contest point near the descending header window.
     * Both teams can converge on the same deterministic point, allowing a real
     * race for the ball instead of chasing only its current horizontal position.
     */
    static AerialTarget aerialTarget(float bx, float by, float bvx, float bvy,
            float ballHeight, float ballVz) {
        if (!finite(bx, by, bvx, bvy, ballHeight, ballVz)
                || (ballHeight <= MatchBallPhysics.BALL_RADIUS + 0.015f
                && Math.abs(ballVz) <= 0.2f)) {
            return invalidAerial();
        }

        float height = Math.max(MatchBallPhysics.BALL_RADIUS, ballHeight);
        float time;
        if (height > HEADER_TARGET_HEIGHT) {
            float discriminant = ballVz * ballVz
                    + 2f * MatchBallPhysics.GRAVITY * (height - HEADER_TARGET_HEIGHT);
            if (!Float.isFinite(discriminant) || discriminant < 0f) return invalidAerial();
            // Positive root is the descending crossing of the header window.
            time = (ballVz + (float) Math.sqrt(discriminant)) / MatchBallPhysics.GRAVITY;
        } else if (ballVz > 0.2f) {
            float discriminant = ballVz * ballVz
                    - 2f * MatchBallPhysics.GRAVITY * (HEADER_TARGET_HEIGHT - height);
            time = discriminant >= 0f
                    ? (ballVz + (float) Math.sqrt(discriminant)) / MatchBallPhysics.GRAVITY
                    : ballVz / MatchBallPhysics.GRAVITY;
        } else {
            time = 0.16f;
        }

        if (!Float.isFinite(time)) return invalidAerial();
        time = clamp(time, 0.12f, MAX_AERIAL_LOOKAHEAD);
        float targetX = clamp(bx + bvx * time, 0.5f, PlayMatch.LEN - 0.5f);
        float targetY = clamp(by + bvy * time, 0.5f, PlayMatch.WID - 0.5f);
        float targetHeight = height + ballVz * time
                - 0.5f * MatchBallPhysics.GRAVITY * time * time;
        if (!finite(targetX, targetY, targetHeight)) return invalidAerial();
        return new AerialTarget(true, targetX, targetY, time,
                Math.max(MatchBallPhysics.BALL_RADIUS, targetHeight));
    }

    private static KeeperTarget invalidKeeper(float y) {
        return new KeeperTarget(false, Float.isFinite(y) ? y : PlayMatch.WID * 0.5f, 0f, 0f);
    }

    private static AerialTarget invalidAerial() {
        return new AerialTarget(false, 0f, 0f, 0f, 0f);
    }

    private static boolean finite(float... values) {
        for (float value : values) if (!Float.isFinite(value)) return false;
        return true;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
