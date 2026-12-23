package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class MatchDefensiveShapeTest {
    private static void fill(float[] x, float[] y, boolean[] keeper, String[] group) {
        for (int i = 0; i < PlayMatch.N; i++) {
            x[i] = PlayMatch.team(i) == 0 ? 28f + (i % 11) * 1.8f
                    : 77f - (i % 11) * 1.8f;
            y[i] = 8f + (i % 11) * 5f;
            keeper[i] = i % 11 == 0;
            group[i] = i % 11 == 0 ? "GK"
                    : i % 11 <= 4 ? "DF" : i % 11 <= 7 ? "MF" : "FW";
        }
    }

    @Test public void assignmentsAreUniqueAndNeverIncludeEitherGoalkeeper() {
        float[] x = new float[PlayMatch.N], y = new float[PlayMatch.N];
        boolean[] keeper = new boolean[PlayMatch.N], used = new boolean[11];
        String[] group = new String[PlayMatch.N];
        int[] marks = new int[PlayMatch.N];
        fill(x, y, keeper, group);
        x[0] = 7f; y[0] = 34f;
        x[11] = 98f; y[11] = 34f;

        MatchDefensiveShape.assignMarks(0, 19, x, y, keeper, group, marks, used);

        boolean[] seen = new boolean[PlayMatch.N];
        for (int i = 1; i < 11; i++) {
            int opponent = marks[i];
            if (opponent < 0) continue;
            assertFalse(keeper[opponent]);
            assertEquals(1 - PlayMatch.team(i), PlayMatch.team(opponent));
            assertFalse("an opponent can only have one marker", seen[opponent]);
            seen[opponent] = true;
        }
        int assigned = 0;
        for (int i = 0; i < 11; i++) if (used[i]) assigned++;
        assertEquals(assigned, countMarks(marks, 0));
    }

    @Test public void defendingTeamDoesNotMarkItsOwnCarrier() {
        float[] x = new float[PlayMatch.N], y = new float[PlayMatch.N];
        boolean[] keeper = new boolean[PlayMatch.N], used = new boolean[11];
        String[] group = new String[PlayMatch.N];
        int[] marks = new int[PlayMatch.N];
        fill(x, y, keeper, group);

        MatchDefensiveShape.assignMarks(0, 8, x, y, keeper, group, marks, used);

        for (int i = 0; i < 11; i++) assertEquals(-1, marks[i]);
        for (int i = 0; i < 11; i++) assertFalse(used[i]);
    }

    @Test public void centreBackPrefersForwardAndAssignmentRemainsDeterministic() {
        float[] x = new float[PlayMatch.N], y = new float[PlayMatch.N];
        boolean[] keeper = new boolean[PlayMatch.N], used = new boolean[11];
        String[] group = new String[PlayMatch.N];
        int[] first = new int[PlayMatch.N], second = new int[PlayMatch.N];
        fill(x, y, keeper, group);
        // Place one forward and one defender equally close to the first centre-back.
        x[1] = 36f; y[1] = 30f;
        x[19] = 37f; y[19] = 30f; group[19] = "FW";
        x[12] = 35f; y[12] = 30f; group[12] = "DF";

        MatchDefensiveShape.assignMarks(0, -1, x, y, keeper, group, first, used);
        boolean[] usedAgain = new boolean[11];
        MatchDefensiveShape.assignMarks(0, -1, x, y, keeper, group, second, usedAgain);

        assertEquals(first[1], second[1]);
        assertEquals(19, first[1]);
    }

    @Test public void goalSideTargetsMirrorCorrectlyAndStayOnPitch() {
        assertEquals(37f, MatchDefensiveShape.goalSideX(0, 40f, 3f), 0.0001f);
        assertEquals(43f, MatchDefensiveShape.goalSideX(1, 40f, 3f), 0.0001f);
        assertEquals(0.5f, MatchDefensiveShape.goalSideX(0, -50f, 3f), 0f);
        assertEquals(PlayMatch.LEN - 0.5f,
                MatchDefensiveShape.goalSideX(1, 200f, 3f), 0f);
    }

    @Test public void backLineTracksTighterThanForwards() {
        assertTrue(MatchDefensiveShape.markBlend("DF")
                > MatchDefensiveShape.markBlend("MF"));
        assertTrue(MatchDefensiveShape.markBlend("MF")
                > MatchDefensiveShape.markBlend("FW"));
    }

    @Test public void distantOpponentsDoNotPullPlayersOutOfTheirZonalShape() {
        float[] x = new float[PlayMatch.N], y = new float[PlayMatch.N];
        boolean[] keeper = new boolean[PlayMatch.N], used = new boolean[11];
        String[] group = new String[PlayMatch.N];
        int[] marks = new int[PlayMatch.N];
        fill(x, y, keeper, group);
        for (int i = 11; i < 22; i++) { x[i] = 95f; y[i] = 60f; }

        MatchDefensiveShape.assignMarks(0, -1, x, y, keeper, group, marks, used);

        for (int i = 1; i < 11; i++) assertEquals(-1, marks[i]);
    }

    @Test public void defensiveBlockNarrowsWhenBallApproachesItsOwnGoal() {
        float nearTop = MatchDefensiveShape.compactLaneY(18f, 34f, 10f, 0, "DF");
        float nearBottom = MatchDefensiveShape.compactLaneY(50f, 34f, 10f, 0, "DF");
        float farTop = MatchDefensiveShape.compactLaneY(18f, 34f, 50f, 0, "DF");
        float farBottom = MatchDefensiveShape.compactLaneY(50f, 34f, 50f, 0, "DF");

        assertTrue(Math.abs(nearBottom - nearTop) < Math.abs(farBottom - farTop));
    }

    @Test public void defensiveCompressionIsMirroredForTheAwayTeam() {
        float home = MatchDefensiveShape.compactLaneY(18f, 52f, 10f, 0, "DF");
        float away = MatchDefensiveShape.compactLaneY(18f, 52f, 95f, 1, "DF");
        assertEquals(home, away, 0.0001f);
    }

    @Test public void defensiveBlockSlidesTowardBallSideAndStaysBounded() {
        float upper = MatchDefensiveShape.compactLaneY(34f, 8f, 12f, 0, "MF");
        float lower = MatchDefensiveShape.compactLaneY(34f, 60f, 12f, 0, "MF");
        assertTrue(upper < 34f);
        assertTrue(lower > 34f);
        assertEquals(34f, MatchDefensiveShape.compactLaneY(
                Float.NaN, 40f, 12f, 0, "DF"), 0f);
        assertTrue(MatchDefensiveShape.compactLaneY(
                0f, 1000f, -200f, 0, "DF") >= 1f);
        assertTrue(MatchDefensiveShape.compactLaneY(
                0f, 1000f, -200f, 0, "DF") <= PlayMatch.WID - 1f);
    }

    private static int countMarks(int[] marks, int team) {
        int count = 0;
        for (int i = team * 11; i < team * 11 + 11; i++) if (marks[i] >= 0) count++;
        return count;
    }
}
