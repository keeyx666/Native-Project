package com.keey.x;

/**
 * Deterministic two-axis broadcast camera follow.
 *
 * The filter integrates simulation-time deltas instead of using a fixed amount
 * per rendered frame, so its response remains stable on 60/90/120/144 Hz devices.
 */
final class MatchCameraRig {
    private static final float FOLLOW_RATE = 5.0f;
    private static final float ZOOM_RATE = 3.8f;
    private static final float MAX_STEP_SECONDS = 0.12f;
    private static final float MIN_FOCUS_X = 28f;
    private static final float MAX_FOCUS_X = 77f;
    private static final float MIN_FOCUS_Z = 18f;
    private static final float MAX_FOCUS_Z = 50f;
    private static final float BASE_CAMERA_HEIGHT = 82f;
    private static final float BASE_CAMERA_DEPTH = 62f;
    private static final float MAX_GOAL_ZOOM = 1f;

    private float focusX = PlayMatch.LEN * 0.5f;
    private float focusZ = PlayMatch.WID * 0.5f;
    private float goalZoom;
    private float lastSimulationTime = Float.NaN;

    void update(float ballX, float ballZ, float simulationTime) {
        float safeBallX = finite(ballX, focusX);
        float targetX = clamp(safeBallX, MIN_FOCUS_X, MAX_FOCUS_X);
        float targetZ = clamp(finite(ballZ, focusZ), MIN_FOCUS_Z, MAX_FOCUS_Z);
        float goalDistance = Math.min(safeBallX, PlayMatch.LEN - safeBallX);
        // A broadcast camera gently tightens near either penalty area, then widens
        // again in midfield. It never cuts abruptly between presets.
        float targetZoom = clamp((28f - goalDistance) / 22f, 0f, MAX_GOAL_ZOOM);
        float time = finite(simulationTime, Float.isFinite(lastSimulationTime)
                ? lastSimulationTime : 0f);

        if (!Float.isFinite(lastSimulationTime)) {
            lastSimulationTime = time;
            goalZoom = targetZoom;
            return;
        }
        if (time < lastSimulationTime) {
            // A new fixture or a restored replay may restart the deterministic clock.
            focusX = PlayMatch.LEN * 0.5f;
            focusZ = PlayMatch.WID * 0.5f;
            goalZoom = targetZoom;
            lastSimulationTime = time;
            return;
        }

        float deltaSeconds = clamp(time - lastSimulationTime, 0f, MAX_STEP_SECONDS);
        lastSimulationTime = time;
        if (deltaSeconds <= 0f) return;

        float amount = (float) (1.0 - Math.exp(-FOLLOW_RATE * deltaSeconds));
        float zoomAmount = (float) (1.0 - Math.exp(-ZOOM_RATE * deltaSeconds));
        focusX += (targetX - focusX) * amount;
        focusZ += (targetZ - focusZ) * amount;
        goalZoom += (targetZoom - goalZoom) * zoomAmount;
        focusX = clamp(focusX, MIN_FOCUS_X, MAX_FOCUS_X);
        focusZ = clamp(focusZ, MIN_FOCUS_Z, MAX_FOCUS_Z);
        goalZoom = clamp(goalZoom, 0f, MAX_GOAL_ZOOM);
    }

    void reset() {
        focusX = PlayMatch.LEN * 0.5f;
        focusZ = PlayMatch.WID * 0.5f;
        goalZoom = 0f;
        lastSimulationTime = Float.NaN;
    }

    float focusX() { return focusX; }
    float focusZ() { return focusZ; }
    float goalZoom() { return goalZoom; }
    float cameraHeight() { return BASE_CAMERA_HEIGHT - 7f * goalZoom; }
    float cameraDepth() { return BASE_CAMERA_DEPTH - 5f * goalZoom; }

    private static float finite(float value, float fallback) {
        return Float.isFinite(value) ? value : fallback;
    }

    private static float clamp(float value, float minimum, float maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
}
