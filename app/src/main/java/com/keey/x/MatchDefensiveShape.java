package com.keey.x;

/**
 * Deterministic, allocation-free opponent assignment for zonal man-marking.
 * Defenders take priority over midfielders and forwards; each opponent is assigned
 * to at most one marker. The ball carrier is left to the pressing player.
 */
final class MatchDefensiveShape {
    private static final float MAX_MARK_DISTANCE = 24f;

    private MatchDefensiveShape() { }

    static void assignMarks(int defendingTeam, int carrier,
            float[] x, float[] y, boolean[] keeper, String[] group,
            int[] result, boolean[] opponentAssigned) {
        if (defendingTeam != 0 && defendingTeam != 1)
            throw new IllegalArgumentException("Defending team must be 0 or 1");
        if (x == null || y == null || keeper == null || group == null
                || result == null || opponentAssigned == null
                || x.length < PlayMatch.N || y.length < PlayMatch.N
                || keeper.length < PlayMatch.N || group.length < PlayMatch.N
                || result.length < PlayMatch.N || opponentAssigned.length < 11) {
            throw new IllegalArgumentException("Marking arrays must cover both teams");
        }

        for (int i = 0; i < PlayMatch.N; i++) result[i] = -1;
        for (int i = 0; i < 11; i++) opponentAssigned[i] = false;

        int ownStart = defendingTeam * 11;
        int opponentStart = (1 - defendingTeam) * 11;
        if (carrier >= 0 && carrier < PlayMatch.N
                && PlayMatch.team(carrier) == defendingTeam) return;

        // Build the back line first, then midfield cover, then the forward press.
        // Stable slot order resolves exact ties and keeps replays deterministic.
        for (int role = 0; role < 3; role++) {
            for (int slot = 1; slot < 11; slot++) {
                int player = ownStart + slot;
                if (keeper[player] || roleRank(group[player]) != role) continue;

                int bestOpponent = -1;
                float bestScore = Float.POSITIVE_INFINITY;
                for (int candidateSlot = 1; candidateSlot < 11; candidateSlot++) {
                    if (opponentAssigned[candidateSlot]) continue;
                    int opponent = opponentStart + candidateSlot;
                    if (keeper[opponent] || opponent == carrier) continue;
                    float distance = PlayMatch.dist(x[player], y[player],
                            x[opponent], y[opponent]);
                    if (!Float.isFinite(distance) || distance > MAX_MARK_DISTANCE) continue;

                    float threatProgress = Math.max(0f,
                            (x[opponent] - PlayMatch.LEN * 0.5f)
                                    * direction(1 - defendingTeam));
                    float score = distance + rolePenalty(group[player], group[opponent])
                            - Math.min(35f, threatProgress) * 0.035f;
                    if (score < bestScore) {
                        bestScore = score;
                        bestOpponent = opponent;
                    }
                }
                if (bestOpponent >= 0) {
                    result[player] = bestOpponent;
                    opponentAssigned[bestOpponent - opponentStart] = true;
                }
            }
        }
    }

    /** Goal-side position: a marker stays between the attacker and their own goal. */
    static float goalSideX(int defendingTeam, float opponentX, float gap) {
        if (!Float.isFinite(opponentX) || !Float.isFinite(gap)) return PlayMatch.LEN * 0.5f;
        float safeGap = clamp(gap, 0.8f, 5.0f);
        return clamp(opponentX - direction(defendingTeam) * safeGap,
                0.5f, PlayMatch.LEN - 0.5f);
    }

    /**
     * Compress the defensive block laterally as the ball approaches the team's own goal.
     * The whole line also slides toward the ball side, while role weighting keeps forwards
     * higher and centre-backs compact. The formula is mirrored for both directions of play.
     */
    static float compactLaneY(float baseY, float ballY, float ballX,
            int defendingTeam, String group) {
        if (!Float.isFinite(baseY) || !Float.isFinite(ballY) || !Float.isFinite(ballX)
                || (defendingTeam != 0 && defendingTeam != 1)) {
            return PlayMatch.WID * 0.5f;
        }
        float goalX = defendingTeam == 0 ? 0f : PlayMatch.LEN;
        float goalDistance = Math.abs(ballX - goalX);
        float threat = 1f - clamp(goalDistance / 60f, 0f, 1f);
        float roleWeight = roleRank(group) == 0 ? 1f : roleRank(group) == 1 ? 0.76f : 0.48f;
        float compression = (0.06f + threat * 0.24f) * roleWeight;
        float ballSideShift = 0.10f + threat * 0.12f;
        float centre = PlayMatch.WID * 0.5f;
        float lane = centre + (baseY - centre) * (1f - compression)
                + (ballY - centre) * ballSideShift;
        return clamp(lane, 1f, PlayMatch.WID - 1f);
    }

    /** Blend with the zonal shape: centre-backs track tightly, forwards preserve more shape. */
    static float markBlend(String group) {
        switch (roleRank(group)) {
            case 0: return 0.68f;
            case 1: return 0.52f;
            default: return 0.34f;
        }
    }

    private static int roleRank(String group) {
        if (group == null) return 1;
        switch (group.toUpperCase(java.util.Locale.ROOT)) {
            case "DF": case "CB": case "LB": case "RB": case "LWB": case "RWB":
                return 0;
            case "FW": case "CF": case "SS": case "LWF": case "RWF":
                return 2;
            default:
                return 1;
        }
    }

    private static float rolePenalty(String marker, String opponent) {
        int markerRole = roleRank(marker);
        int opponentRole = roleRank(opponent);
        if (markerRole == 0) return opponentRole == 2 ? 0f : opponentRole == 1 ? 2.2f : 6.5f;
        if (markerRole == 1) return opponentRole == 1 ? 0f : opponentRole == 2 ? 1.0f : 3.8f;
        return opponentRole == 0 ? 0.4f : opponentRole == 1 ? 1.0f : 2.2f;
    }

    private static float direction(int team) {
        return team == 0 ? 1f : -1f;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
