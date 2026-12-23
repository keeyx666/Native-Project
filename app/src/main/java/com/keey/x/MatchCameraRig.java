package com.keey.x;

/**
 * Deterministic broadcast camera with saved PES-style manual controls.
 * Follow and adaptive goal-area zoom are optional; simulation-time filters keep
 * camera motion stable across 60/90/120/144 Hz rendering.
 */
final class MatchCameraRig {
    static final int DEFAULT_ANGLE_DEGREES = 53;
    static final int DEFAULT_DISTANCE = 103;
    static final int DEFAULT_FOV_DEGREES = 38;
    static final int MIN_ANGLE_DEGREES = 30, MAX_ANGLE_DEGREES = 65;
    static final int MIN_DISTANCE = 65, MAX_DISTANCE = 135;
    static final int MIN_FOV_DEGREES = 28, MAX_FOV_DEGREES = 55;

    private static final float FOLLOW_RATE = 5.0f;
    private static final float ZOOM_RATE = 3.8f;
    private static final float MAX_STEP_SECONDS = 0.12f;
    private static final float MIN_FOCUS_X = 4f;
    private static final float MAX_FOCUS_X = PlayMatch.LEN - 4f;
    private static final float MIN_FOCUS_Z = 4f;
    private static final float MAX_FOCUS_Z = PlayMatch.WID - 4f;
    private static final float MAX_GOAL_ZOOM = 1f;

    private float focusX = PlayMatch.LEN * 0.5f;
    private float focusZ = PlayMatch.WID * 0.5f;
    private float goalZoom;
    private int angleDegrees = DEFAULT_ANGLE_DEGREES;
    private int distance = DEFAULT_DISTANCE;
    private int fovDegrees = DEFAULT_FOV_DEGREES;
    private boolean followBall = true;
    private boolean adaptiveGoalZoom = true;
    private float lastSimulationTime = Float.NaN;

    void configure(int angle, int distance, int fov, boolean follow, boolean adaptiveZoom) {
        angleDegrees = clamp(angle, MIN_ANGLE_DEGREES, MAX_ANGLE_DEGREES);
        this.distance = clamp(distance, MIN_DISTANCE, MAX_DISTANCE);
        fovDegrees = clamp(fov, MIN_FOV_DEGREES, MAX_FOV_DEGREES);
        followBall = follow;
        adaptiveGoalZoom = adaptiveZoom;
        if (!adaptiveGoalZoom) goalZoom = 0f;
    }

    void update(float ballX, float ballZ, float simulationTime) {
        float safeBallX = finite(ballX, focusX);
        float targetX = followBall
                ? clamp(safeBallX, MIN_FOCUS_X, MAX_FOCUS_X) : PlayMatch.LEN * 0.5f;
        float targetZ = followBall
                ? clamp(finite(ballZ, focusZ), MIN_FOCUS_Z, MAX_FOCUS_Z) : PlayMatch.WID * 0.5f;
        float goalDistance = Math.min(safeBallX, PlayMatch.LEN - safeBallX);
        // Adaptive zoom can be disabled independently from manual angle and distance.
        float targetZoom = adaptiveGoalZoom
                ? clamp((28f - goalDistance) / 22f, 0f, MAX_GOAL_ZOOM) : 0f;
        float time = finite(simulationTime, Float.isFinite(lastSimulationTime)
                ? lastSimulationTime : 0f);

        if (!Float.isFinite(lastSimulationTime)) {
            lastSimulationTime = time;
            goalZoom = targetZoom;
            return;
        }
        if (time < lastSimulationTime) {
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
    int angleDegrees() { return angleDegrees; }
    int distance() { return distance; }
    int fovDegrees() { return fovDegrees; }
    boolean followsBall() { return followBall; }
    boolean adaptiveGoalZoom() { return adaptiveGoalZoom; }

    float cameraHeight() {
        float effectiveDistance = distance - 8f * goalZoom;
        return (float) (effectiveDistance * Math.sin(Math.toRadians(angleDegrees)));
    }

    float cameraDepth() {
        float effectiveDistance = distance - 8f * goalZoom;
        return (float) (effectiveDistance * Math.cos(Math.toRadians(angleDegrees)));
    }

    float cameraFov() { return fovDegrees; }

    private static float finite(float value, float fallback) {
        return Float.isFinite(value) ? value : fallback;
    }

    private static float clamp(float value, float minimum, float maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static int clamp(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
}