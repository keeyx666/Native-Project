package com.keey.x;

/**
 * Deterministic two-axis broadcast camera follow.
 *
 * The filter integrates simulation-time deltas instead of using a fixed amount
 * per rendered frame, so its response remains stable on 60/90/120/144 Hz devices.
 */
final class MatchCameraRig {
    private static final float FOLLOW_RATE = 5.0f;
    private static final float MAX_STEP_SECONDS = 0.12f;
    private static final float MIN_FOCUS_X = 42f;
    private static final float MAX_FOCUS_X = 63f;
    private static final float MIN_FOCUS_Z = 26f;
    private static final float MAX_FOCUS_Z = 42f;

    private float focusX = PlayMatch.LEN * 0.5f;
    private float focusZ = PlayMatch.WID * 0.5f;
    private float lastSimulationTime = Float.NaN;

    void update(float ballX, float ballZ, float simulationTime) {
        float targetX = clamp(finite(ballX, focusX), MIN_FOCUS_X, MAX_FOCUS_X);
        float targetZ = clamp(finite(ballZ, focusZ), MIN_FOCUS_Z, MAX_FOCUS_Z);
        float time = finite(simulationTime, Float.isFinite(lastSimulationTime)
                ? lastSimulationTime : 0f);

        if (!Float.isFinite(lastSimulationTime)) {
            lastSimulationTime = time;
            return;
        }
        if (time < lastSimulationTime) {
            // A new fixture or a restored replay may restart the deterministic clock.
            focusX = PlayMatch.LEN * 0.5f;
            focusZ = PlayMatch.WID * 0.5f;
            lastSimulationTime = time;
            return;
        }

        float deltaSeconds = clamp(time - lastSimulationTime, 0f, MAX_STEP_SECONDS);
        lastSimulationTime = time;
        if (deltaSeconds <= 0f) return;

        float amount = (float) (1.0 - Math.exp(-FOLLOW_RATE * deltaSeconds));
        focusX += (targetX - focusX) * amount;
        focusZ += (targetZ - focusZ) * amount;
        focusX = clamp(focusX, MIN_FOCUS_X, MAX_FOCUS_X);
        focusZ = clamp(focusZ, MIN_FOCUS_Z, MAX_FOCUS_Z);
    }

    void reset() {
        focusX = PlayMatch.LEN * 0.5f;
        focusZ = PlayMatch.WID * 0.5f;
        lastSimulationTime = Float.NaN;
    }

    float focusX() { return focusX; }
    float focusZ() { return focusZ; }

    private static float finite(float value, float fallback) {
        return Float.isFinite(value) ? value : fallback;
    }

    private static float clamp(float value, float minimum, float maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
}
