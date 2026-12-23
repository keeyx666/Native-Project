package com.keey.x;

/**
 * Offside-position test for the fixed 105 x 68 metre match pitch.
 * This evaluates the receiver's position at the instant the teammate plays the ball.
 */
final class MatchOffside {
    static final float EPSILON_METERS = 0.02f;
    private static final float HALF_WAY = PlayMatch.LEN * 0.5f;

    private MatchOffside() { }

    static boolean isInOffsidePosition(float[] playerX, int receiver, int attackingTeam, float ballX) {
        if (playerX == null || playerX.length != PlayMatch.N)
            throw new IllegalArgumentException("Expected all 22 player positions");
        if (receiver < 0 || receiver >= PlayMatch.N)
            throw new IllegalArgumentException("Receiver index is outside the pitch");
        if (attackingTeam != 0 && attackingTeam != 1)
            throw new IllegalArgumentException("Attacking team must be 0 or 1");
        if ((receiver < 11 ? 0 : 1) != attackingTeam) return false;
        if (!Float.isFinite(ballX) || !Float.isFinite(playerX[receiver]))
            throw new IllegalArgumentException("Offside positions must be finite");

        float receiverX = playerX[receiver];
        float secondLastDefender;
        if (attackingTeam == 0) {
            if (receiverX <= HALF_WAY + EPSILON_METERS
                    || receiverX <= ballX + EPSILON_METERS) return false;
            float last = Float.NEGATIVE_INFINITY;
            secondLastDefender = Float.NEGATIVE_INFINITY;
            for (int i = 11; i < PlayMatch.N; i++) {
                float x = finitePosition(playerX[i]);
                if (x > last) {
                    secondLastDefender = last;
                    last = x;
                } else if (x > secondLastDefender) {
                    secondLastDefender = x;
                }
            }
            return receiverX > secondLastDefender + EPSILON_METERS;
        }

        if (receiverX >= HALF_WAY - EPSILON_METERS
                || receiverX >= ballX - EPSILON_METERS) return false;
        float first = Float.POSITIVE_INFINITY;
        secondLastDefender = Float.POSITIVE_INFINITY;
        for (int i = 0; i < 11; i++) {
            float x = finitePosition(playerX[i]);
            if (x < first) {
                secondLastDefender = first;
                first = x;
            } else if (x < secondLastDefender) {
                secondLastDefender = x;
            }
        }
        return receiverX < secondLastDefender - EPSILON_METERS;
    }

    private static float finitePosition(float value) {
        if (!Float.isFinite(value))
            throw new IllegalArgumentException("All defender positions must be finite");
        return value;
    }
}
