package com.keey.x;

/**
 * Deterministic, bounded player-body spacing for the AI-vs-AI match engines.
 * LiveMatchSim stores normalized pitch coordinates; PlayMatch stores world metres.
 */
final class SpectatorPlayerContacts {
    static final float MIN_CENTER_DISTANCE_METERS = 0.62f;
    private static final float EPSILON_SQUARED = 1.0e-8f;

    private SpectatorPlayerContacts() { }

    /** Compatibility entry point for the legacy normalized LiveMatchSim coordinates. */
    static void resolve(float[] x, float[] y) {
        resolveNormalized(x, y);
    }

    static void resolveNormalized(float[] x, float[] y) {
        resolveScaled(x, y, null, null, PlayMatch.LEN, PlayMatch.WID,
                MIN_CENTER_DISTANCE_METERS * 0.5f / PlayMatch.LEN,
                1f - MIN_CENTER_DISTANCE_METERS * 0.5f / PlayMatch.LEN,
                MIN_CENTER_DISTANCE_METERS * 0.5f / PlayMatch.WID,
                1f - MIN_CENTER_DISTANCE_METERS * 0.5f / PlayMatch.WID);
    }

    /** Normalized positions plus optional world-metre-per-second velocity vectors. */
    static void resolveNormalized(float[] x, float[] y, float[] vx, float[] vy) {
        resolveScaled(x, y, vx, vy, PlayMatch.LEN, PlayMatch.WID,
                MIN_CENTER_DISTANCE_METERS * 0.5f / PlayMatch.LEN,
                1f - MIN_CENTER_DISTANCE_METERS * 0.5f / PlayMatch.LEN,
                MIN_CENTER_DISTANCE_METERS * 0.5f / PlayMatch.WID,
                1f - MIN_CENTER_DISTANCE_METERS * 0.5f / PlayMatch.WID);
    }

    /** World positions in metres; used by the active Master League PlayMatch engine. */
    static void resolveMeters(float[] x, float[] z, float[] vx, float[] vz) {
        float half = MIN_CENTER_DISTANCE_METERS * 0.5f;
        resolveScaled(x, z, vx, vz, 1f, 1f, half, PlayMatch.LEN - half,
                half, PlayMatch.WID - half);
    }

    private static void resolveScaled(float[] x, float[] y, float[] vx, float[] vy,
            float scaleX, float scaleY, float minX, float maxX, float minY, float maxY) {
        if (x == null || y == null || x.length != y.length)
            throw new IllegalArgumentException("Player position arrays must have equal lengths");
        if ((vx == null) != (vy == null)
                || (vx != null && (vx.length != x.length || vy.length != y.length)))
            throw new IllegalArgumentException("Player velocity arrays must match position lengths");
        if (x.length < 2) return;

        final float min = MIN_CENTER_DISTANCE_METERS;
        final float min2 = min * min;
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < x.length - 1; i++) {
                for (int j = i + 1; j < x.length; j++) {
                    float dx = (x[j] - x[i]) * scaleX;
                    float dz = (y[j] - y[i]) * scaleY;
                    float distanceSquared = dx * dx + dz * dz;
                    if (!Float.isFinite(distanceSquared) || distanceSquared >= min2) continue;

                    float distance;
                    if (distanceSquared <= EPSILON_SQUARED) {
                        // Stable pair-specific axis avoids NaN and random/non-repeatable nudges.
                        if (((i * 31 + j * 17) & 1) == 0) { dx = min; dz = 0f; }
                        else { dx = 0f; dz = min; }
                        distance = 0f;
                    } else {
                        distance = (float) Math.sqrt(distanceSquared);
                    }

                    float nx = dx / (distance == 0f ? 1f : distance);
                    float nz = dz / (distance == 0f ? 1f : distance);
                    float correction = (min - distance) * 0.5f;
                    x[i] = clamp(x[i] - nx * correction / scaleX, minX, maxX);
                    y[i] = clamp(y[i] - nz * correction / scaleY, minY, maxY);
                    x[j] = clamp(x[j] + nx * correction / scaleX, minX, maxX);
                    y[j] = clamp(y[j] + nz * correction / scaleY, minY, maxY);

                    if (vx != null) {
                        float closingSpeed = (vx[i] - vx[j]) * nx + (vy[i] - vy[j]) * nz;
                        if (Float.isFinite(closingSpeed) && closingSpeed > 0f) {
                            float impulse = closingSpeed * 0.5f;
                            vx[i] -= nx * impulse;
                            vy[i] -= nz * impulse;
                            vx[j] += nx * impulse;
                            vy[j] += nz * impulse;
                        }
                    }
                }
            }
        }
    }

    private static float clamp(float value, float min, float max) {
        return Float.isFinite(value) ? Math.max(min, Math.min(max, value)) : (min + max) * 0.5f;
    }
}