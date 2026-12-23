package com.keey.x;

/**
 * Deterministic, allocation-free player body-contact resolution for the match simulation.
 *
 * Coordinates are metres on the pitch plane. The renderer may map (x, y) to world (x, 0, z).
 * This is deliberately a small positional/velocity constraint solver, not a full rigid-body engine.
 */
final class PlayerContactSolver {
    static final float MIN_SEPARATION_METERS = 0.62f;
    private static final float EPSILON_SQUARED = 1.0e-8f;

    private PlayerContactSolver() { }

    /**
     * Resolves overlapping player centres and removes only the inward component of relative
     * velocity. Existing tangential motion is preserved. Two passes are enough for the small,
     * fixed 22-player roster and keep work bounded at 2 * (22 choose 2) pair checks per tick.
     */
    static void resolve(float[] x, float[] y, float[] vx, float[] vy,
                        float pitchLength, float pitchWidth) {
        if (x == null || y == null || vx == null || vy == null
                || x.length != y.length || x.length != vx.length || x.length != vy.length) {
            throw new IllegalArgumentException("Player contact arrays must have equal lengths");
        }
        if (!Float.isFinite(pitchLength) || !Float.isFinite(pitchWidth)
                || pitchLength <= 0f || pitchWidth <= 0f) {
            throw new IllegalArgumentException("Pitch dimensions must be finite and positive");
        }
        if (x.length < 2) return;

        final float radius = MIN_SEPARATION_METERS;
        final float minDistanceSquared = radius * radius;
        final float maxX = Math.max(radius * 0.5f, pitchLength - radius * 0.5f);
        final float maxY = Math.max(radius * 0.5f, pitchWidth - radius * 0.5f);

        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < x.length - 1; i++) {
                for (int j = i + 1; j < x.length; j++) {
                    float dx = x[j] - x[i];
                    float dy = y[j] - y[i];
                    float distanceSquared = dx * dx + dy * dy;
                    if (!Float.isFinite(distanceSquared) || distanceSquared >= minDistanceSquared) continue;

                    float distance;
                    if (distanceSquared <= EPSILON_SQUARED) {
                        // A stable pair-specific axis avoids NaN and non-deterministic random nudges.
                        if (((i * 31 + j * 17) & 1) == 0) { dx = 1f; dy = 0f; }
                        else { dx = 0f; dy = 1f; }
                        distance = 0f;
                    } else {
                        distance = (float) Math.sqrt(distanceSquared);
                    }

                    float nx = dx / (distance == 0f ? 1f : distance);
                    float ny = dy / (distance == 0f ? 1f : distance);
                    float correction = (radius - distance) * 0.5f;

                    x[i] -= nx * correction;
                    y[i] -= ny * correction;
                    x[j] += nx * correction;
                    y[j] += ny * correction;

                    x[i] = clamp(x[i], radius * 0.5f, maxX);
                    x[j] = clamp(x[j], radius * 0.5f, maxX);
                    y[i] = clamp(y[i], radius * 0.5f, maxY);
                    y[j] = clamp(y[j], radius * 0.5f, maxY);

                    // Positive value means the pair is moving towards each other along the normal.
                    float closingSpeed = (vx[i] - vx[j]) * nx + (vy[i] - vy[j]) * ny;
                    if (Float.isFinite(closingSpeed) && closingSpeed > 0f) {
                        float impulse = closingSpeed * 0.5f;
                        vx[i] -= nx * impulse;
                        vy[i] -= ny * impulse;
                        vx[j] += nx * impulse;
                        vy[j] += ny * impulse;
                    }
                }
            }
        }
    }

    private static float clamp(float value, float min, float max) {
        if (!Float.isFinite(value)) return (min + max) * 0.5f;
        return Math.max(min, Math.min(max, value));
    }
}
