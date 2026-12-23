package com.keey.x;

/**
 * Allocation-free velocity steering for footballer locomotion.
 *
 * The target velocity is reached through bounded acceleration/deceleration rather than
 * instantaneous direction changes. The fixed simulation timestep keeps the result repeatable.
 */
final class PlayerLocomotion {
    private static final float EPSILON_SQUARED = 1.0e-8f;

    private PlayerLocomotion() { }

    static void approachVelocity(float[] velocityX, float[] velocityY, int index,
            float targetX, float targetY, float dt,
            float maxAcceleration, float maxDeceleration) {
        if (velocityX == null || velocityY == null
                || velocityX.length != velocityY.length
                || index < 0 || index >= velocityX.length) {
            throw new IllegalArgumentException("Velocity arrays and player index must match");
        }
        if (!Float.isFinite(dt) || dt <= 0f
                || !Float.isFinite(maxAcceleration) || maxAcceleration < 0f
                || !Float.isFinite(maxDeceleration) || maxDeceleration < 0f) {
            throw new IllegalArgumentException("Locomotion timestep and acceleration must be finite and non-negative");
        }

        float currentX = finiteOrZero(velocityX[index]);
        float currentY = finiteOrZero(velocityY[index]);
        float desiredX = finiteOrZero(targetX);
        float desiredY = finiteOrZero(targetY);

        float deltaX = desiredX - currentX;
        float deltaY = desiredY - currentY;
        float deltaSquared = deltaX * deltaX + deltaY * deltaY;
        if (!Float.isFinite(deltaSquared) || deltaSquared <= EPSILON_SQUARED) {
            velocityX[index] = desiredX;
            velocityY[index] = desiredY;
            return;
        }

        float currentSpeedSquared = currentX * currentX + currentY * currentY;
        float desiredSpeedSquared = desiredX * desiredX + desiredY * desiredY;
        float directionDot = currentX * desiredX + currentY * desiredY;
        boolean braking = desiredSpeedSquared + EPSILON_SQUARED < currentSpeedSquared
                || directionDot < 0f;
        float accelerationLimit = (braking ? maxDeceleration : maxAcceleration) * dt;
        float deltaLength = (float) Math.sqrt(deltaSquared);
        float blend = accelerationLimit >= deltaLength ? 1f
                : accelerationLimit / Math.max(EPSILON_SQUARED, deltaLength);

        velocityX[index] = currentX + deltaX * blend;
        velocityY[index] = currentY + deltaY * blend;
    }

    private static float finiteOrZero(float value) {
        return Float.isFinite(value) ? value : 0f;
    }
}
