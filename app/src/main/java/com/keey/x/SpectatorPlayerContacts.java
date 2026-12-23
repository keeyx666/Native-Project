package com.keey.x;

/**
 * Bounded, deterministic body-spacing constraint for the 22-player AI spectator simulation.
 * Input positions are normalized to the pitch; separation is resolved in metres.
 */
final class SpectatorPlayerContacts {
    static final float MIN_CENTER_DISTANCE_METERS = 0.62f;
    private SpectatorPlayerContacts() { }

    static void resolve(float[] x, float[] y) {
        resolve(x, y, null, null);
    }

    /** Resolve positions and remove only the inward component of relative velocity. */
    static void resolve(float[] x, float[] y, float[] vx, float[] vy) {
        if (x == null || y == null || x.length != y.length)
            throw new IllegalArgumentException("Player position arrays must have equal lengths");
        if ((vx == null) != (vy == null)
                || (vx != null && (vx.length != x.length || vy.length != y.length)))
            throw new IllegalArgumentException("Player velocity arrays must match position lengths");
        if (x.length < 2) return;
        final float min = MIN_CENTER_DISTANCE_METERS;
        final float min2 = min * min;
        final float minX = min * 0.5f / PlayMatch.LEN;
        final float minZ = min * 0.5f / PlayMatch.WID;
        final float maxX = 1f - minX;
        final float maxZ = 1f - minZ;
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < x.length - 1; i++) {
                for (int j = i + 1; j < x.length; j++) {
                    float dx = (x[j] - x[i]) * PlayMatch.LEN;
                    float dz = (y[j] - y[i]) * PlayMatch.WID;
                    float d2 = dx * dx + dz * dz;
                    if (!Float.isFinite(d2) || d2 >= min2) continue;
                    float d;
                    if (d2 < 1.0e-8f) {
                        if (((i * 31 + j * 17) & 1) == 0) { dx = min; dz = 0f; }
                        else { dx = 0f; dz = min; }
                        d = 0f;
                    } else d = (float) Math.sqrt(d2);
                    float nx = dx / (d == 0f ? 1f : d);
                    float nz = dz / (d == 0f ? 1f : d);
                    float correction = (min - d) * 0.5f;
                    x[i] = clamp(x[i] - nx * correction / PlayMatch.LEN, minX, maxX);
                    y[i] = clamp(y[i] - nz * correction / PlayMatch.WID, minZ, maxZ);
                    x[j] = clamp(x[j] + nx * correction / PlayMatch.LEN, minX, maxX);
                    y[j] = clamp(y[j] + nz * correction / PlayMatch.WID, minZ, maxZ);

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

    private static float clamp(float v, float lo, float hi) {
        return Float.isFinite(v) ? Math.max(lo, Math.min(hi, v)) : (lo + hi) * 0.5f;
    }
}