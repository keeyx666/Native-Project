package com.keey.x;

/**
 * Score-aware tactical response for the autonomous opponent in AI-vs-AI matches.
 * Values are deliberately bounded: the CPU changes risk and line height, not player ratings.
 */
final class MatchAiTactics {
    static final class Plan {
        final float attackPush;
        final float defencePush;
        final float passProbability;
        final float shotRange;
        final float chaseMultiplier;

        Plan(float attackPush, float defencePush, float passProbability,
                float shotRange, float chaseMultiplier) {
            this.attackPush = attackPush;
            this.defencePush = defencePush;
            this.passProbability = passProbability;
            this.shotRange = shotRange;
            this.chaseMultiplier = chaseMultiplier;
        }
    }

    private static final Plan BALANCED = new Plan(7.0f, -3.0f, 0.22f, 24.0f, 1.0f);

    static final class Pair {
        final Plan home;
        final Plan away;

        Pair(Plan home, Plan away) {
            this.home = home;
            this.away = away;
        }
    }

    private MatchAiTactics() { }

    /** Overlay score-state adjustments onto a team's selected tactical baseline. */
    static Plan combine(Plan baseline, Plan situation) {
        if (baseline == null) baseline = BALANCED;
        if (situation == null) situation = BALANCED;
        return new Plan(
                clamp(baseline.attackPush + situation.attackPush - BALANCED.attackPush, -20f, 20f),
                clamp(baseline.defencePush + situation.defencePush - BALANCED.defencePush, -20f, 20f),
                clamp(baseline.passProbability + situation.passProbability - BALANCED.passProbability, 0.04f, 0.85f),
                clamp(baseline.shotRange + situation.shotRange - BALANCED.shotRange, 12f, 40f),
                clamp(baseline.chaseMultiplier * situation.chaseMultiplier, 0.65f, 1.6f));
    }

    private static float clamp(float value, float minimum, float maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    /** Build both sides' plans from the same scoreline, preserving each team's perspective. */
    static Pair forTeams(int minute, int homeGoals, int awayGoals) {
        return new Pair(
                forState(minute, homeGoals, awayGoals),
                forState(minute, awayGoals, homeGoals));
    }

    /**
     * Return a deterministic plan for the CPU (team 1).
     * The score arguments are goals-for and goals-against from the CPU's perspective.
     */
    static Plan forState(int minute, int goalsFor, int goalsAgainst) {
        int m = Math.max(1, Math.min(90, minute));
        int difference = goalsFor - goalsAgainst;

        // Protect a lead late: keep a more compact defensive line and avoid forcing low-value shots.
        if (m >= 76 && difference > 0) {
            return new Plan(4.8f, -7.5f, 0.30f, 21.0f, 0.92f);
        }

        // Chase the match after 60': a trailing CPU commits more support and presses earlier.
        if (m >= 60 && difference < 0) {
            float urgency = difference <= -2 ? 1.0f : 0.0f;
            return new Plan(10.0f + 1.5f * urgency,
                    -0.5f + 1.5f * urgency,
                    0.26f + 0.03f * urgency,
                    27.0f + 2.0f * urgency,
                    1.10f + 0.08f * urgency);
        }

        // A level score late in the game nudges the CPU toward winning without abandoning shape.
        if (m >= 80 && difference == 0) {
            return new Plan(8.5f, -2.0f, 0.24f, 25.5f, 1.05f);
        }

        return BALANCED;
    }
}
