package com.keey.x;

/**
 * Fixed-tick damped secondary motion for loose hair and cloth attachments.
 * A target follows the gait/action; a critically damped spring adds inertia and
 * lets the pieces settle after sprinting, braking, jumping and body contact.
 */
final class MatchSecondaryMotion {
    private float hair, hairVelocity;
    private float jersey, jerseyVelocity;
    private float shorts, shortsVelocity;
    private float socks, socksVelocity;

    void step(float hairTarget, float jerseyTarget, float shortsTarget,
            float socksTarget, float deltaSeconds) {
        float dt = Float.isFinite(deltaSeconds) ? Math.max(0f, Math.min(0.05f, deltaSeconds)) : 0f;
        if (dt <= 0f) return;
        hairVelocity = springVelocity(hair, hairVelocity, hairTarget, 92f, 19.2f, dt);
        hair = clamp(hair + hairVelocity * dt, -0.19f, 0.19f);
        jerseyVelocity = springVelocity(jersey, jerseyVelocity, jerseyTarget, 108f, 20.8f, dt);
        jersey = clamp(jersey + jerseyVelocity * dt, -0.15f, 0.15f);
        shortsVelocity = springVelocity(shorts, shortsVelocity, shortsTarget, 118f, 21.7f, dt);
        shorts = clamp(shorts + shortsVelocity * dt, -0.10f, 0.10f);
        socksVelocity = springVelocity(socks, socksVelocity, socksTarget, 132f, 23f, dt);
        socks = clamp(socks + socksVelocity * dt, -0.07f, 0.07f);
    }

    private static float springVelocity(float value, float velocity, float target,
            float stiffness, float damping, float dt) {
        float safeTarget = Float.isFinite(target) ? target : 0f;
        float acceleration = (safeTarget - value) * stiffness - velocity * damping;
        return clamp(velocity + acceleration * dt, -2.8f, 2.8f);
    }

    float hairSwing() { return hair; }
    float jerseyFlutter() { return jersey; }
    float shortsFlutter() { return shorts; }
    float sockFlutter() { return socks; }

    void reset() {
        hair = hairVelocity = jersey = jerseyVelocity = shorts = shortsVelocity
                = socks = socksVelocity = 0f;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
