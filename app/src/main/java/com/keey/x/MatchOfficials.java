package com.keey.x;

/**
 * Deterministic match officials for the spectator simulation.
 * Coordinates use the same 105 x 68 metre pitch as PlayMatch.
 */
final class MatchOfficials {
    static final int REFEREE = 0;
    static final int ASSISTANT_TOP = 1;
    static final int ASSISTANT_BOTTOM = 2;
    static final int COUNT = 3;

    private static final float SIDELINE_OFFSET = 1.65f;
    private static final float REFEREE_SPEED = 6.8f;
    private static final float ASSISTANT_SPEED = 7.4f;

    private final float[] x = new float[COUNT];
    private final float[] y = new float[COUNT];
    private final float[] previousX = new float[COUNT];
    private final float[] previousY = new float[COUNT];
    private final float[] yaw = new float[COUNT];
    private final float[] speed = new float[COUNT];
    private boolean initialized;
    private int flagAssistant = -1;
    private float flagUntil;

    void update(PlayMatch match) {
        if (match == null) throw new IllegalArgumentException("Match state is required");
        if (!initialized) {
            x[REFEREE] = PlayMatch.LEN * 0.5f - 3f;
            y[REFEREE] = PlayMatch.WID * 0.5f + 4f;
            x[ASSISTANT_TOP] = PlayMatch.LEN * 0.25f;
            y[ASSISTANT_TOP] = -SIDELINE_OFFSET;
            x[ASSISTANT_BOTTOM] = PlayMatch.LEN * 0.75f;
            y[ASSISTANT_BOTTOM] = PlayMatch.WID + SIDELINE_OFFSET;
            System.arraycopy(x, 0, previousX, 0, COUNT);
            System.arraycopy(y, 0, previousY, 0, COUNT);
            initialized = true;
        } else {
            System.arraycopy(x, 0, previousX, 0, COUNT);
            System.arraycopy(y, 0, previousY, 0, COUNT);
        }

        int attackingTeam = match.owner >= 0 ? PlayMatch.team(match.owner)
                : match.lastTouchPlayer() >= 0 ? PlayMatch.team(match.lastTouchPlayer())
                : match.bx < PlayMatch.LEN * 0.5f ? 0 : 1;
        float attackDirection = attackingTeam == 0 ? 1f : -1f;
        float offsideLine = secondLastDefenderX(match, attackingTeam);

        float side = match.by < PlayMatch.WID * 0.5f ? 1f : -1f;
        float refereeTargetX = clamp(match.bx - attackDirection * 3.4f, 1.4f, PlayMatch.LEN - 1.4f);
        float refereeTargetY = match.by + side * 3.6f;
        if (refereeTargetY < 2f || refereeTargetY > PlayMatch.WID - 2f)
            refereeTargetY = match.by - side * 3.6f;
        refereeTargetY = clamp(refereeTargetY, 2f, PlayMatch.WID - 2f);

        moveToward(REFEREE, refereeTargetX, refereeTargetY, REFEREE_SPEED * PlayMatch.DT);
        moveToward(ASSISTANT_TOP, offsideLine, -SIDELINE_OFFSET,
                ASSISTANT_SPEED * PlayMatch.DT);
        moveToward(ASSISTANT_BOTTOM, offsideLine, PlayMatch.WID + SIDELINE_OFFSET,
                ASSISTANT_SPEED * PlayMatch.DT);

        for (int i = 0; i < COUNT; i++) {
            float dx = x[i] - previousX[i], dy = y[i] - previousY[i];
            speed[i] = (float) Math.sqrt(dx * dx + dy * dy) / PlayMatch.DT;
            yaw[i] = (float) Math.atan2(match.by - y[i], match.bx - x[i]);
        }
    }

    private static float secondLastDefenderX(PlayMatch match, int attackingTeam) {
        int start = attackingTeam == 0 ? 11 : 0;
        float first = attackingTeam == 0 ? Float.NEGATIVE_INFINITY : Float.POSITIVE_INFINITY;
        float second = first;
        for (int i = start; i < start + 11; i++) {
            float value = match.x[i];
            if (!Float.isFinite(value)) continue;
            if (attackingTeam == 0) {
                if (value > first) { second = first; first = value; }
                else if (value > second) second = value;
            } else {
                if (value < first) { second = first; first = value; }
                else if (value < second) second = value;
            }
        }
        if (!Float.isFinite(second)) return PlayMatch.LEN * 0.5f;
        return clamp(second, 0f, PlayMatch.LEN);
    }

    private void moveToward(int official, float targetX, float targetY, float maxStep) {
        float dx = targetX - x[official], dy = targetY - y[official];
        float distance = (float) Math.sqrt(dx * dx + dy * dy);
        if (distance <= maxStep || distance < 1e-5f) {
            x[official] = targetX;
            y[official] = targetY;
        } else {
            x[official] += dx / distance * maxStep;
            y[official] += dy / distance * maxStep;
        }
    }

    void signalOffside(float receiverY, float matchClock) {
        flagAssistant = receiverY < PlayMatch.WID * 0.5f
                ? ASSISTANT_TOP : ASSISTANT_BOTTOM;
        flagUntil = Math.max(0f, matchClock) + 1.8f;
    }

    int raisedAssistant(float matchClock) {
        return flagAssistant >= ASSISTANT_TOP && matchClock <= flagUntil
                ? flagAssistant : -1;
    }

    float renderX(int official, float alpha) {
        checkIndex(official);
        return lerp(previousX[official], x[official], clamp(alpha, 0f, 1f));
    }

    float renderY(int official, float alpha) {
        checkIndex(official);
        return lerp(previousY[official], y[official], clamp(alpha, 0f, 1f));
    }

    float renderYaw(int official) {
        checkIndex(official);
        return yaw[official];
    }

    float speedMetersPerSecond(int official) {
        checkIndex(official);
        return speed[official];
    }

    private static void checkIndex(int index) {
        if (index < 0 || index >= COUNT) throw new IllegalArgumentException("Official index is invalid");
    }

    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }
    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
