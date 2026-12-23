package com.keey.x;

import org.junit.Test;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import static org.junit.Assert.*;

public class AIMatchSimulationTest {
    private static List<MatchEngine.Player> team(String prefix, double ca) {
        List<MatchEngine.Player> result = new ArrayList<>();
        String[] groups = {"GK","DF","DF","DF","DF","MF","MF","MF","FW","FW","FW"};
        for (int i = 0; i < 11; i++) result.add(new MatchEngine.Player(prefix + i, groups[i], ca));
        return result;
    }
    private static AIMatchSimulation match(long seed, boolean mineIsHome) {
        return new AIMatchSimulation(team("c", 165), team("n", 150), new HashMap<>(), seed,
                Tactics.neutral(), null, mineIsHome, 100L, 200L);
    }

    @Test public void skipRunsTheAutonomousMatchToFullTimeAndBuildsRealGoalEvents() {
        AIMatchSimulation sim = match(1201L, true);
        try {
            sim.result();
            fail("Result must not be available before full time");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains("peluit akhir"));
        }
        sim.finishNow();
        MatchEngine.Result result = sim.result();
        assertTrue(sim.isFinished());
        assertEquals(90, sim.minute());
        assertEquals(sim.homeGoals(), result.home);
        assertEquals(sim.awayGoals(), result.away);
        assertEquals(result.home + result.away, result.goals.size());
    }

    @Test public void awayFixtureMapsTheUserTeamToTheAwayScoreCorrectly() {
        AIMatchSimulation sim = match(1202L, false);
        sim.finishNow();
        MatchEngine.Result result = sim.result();
        assertEquals(sim.homeGoals(), result.home);
        assertEquals(sim.awayGoals(), result.away);
        assertEquals(result.home + result.away, result.goals.size());
    }

    @Test public void sameSeedProducesTheSameAutonomousScoreAndGoalLog() {
        AIMatchSimulation first = match(1203L, true);
        AIMatchSimulation second = match(1203L, true);
        first.finishNow();
        second.finishNow();
        MatchEngine.Result a = first.result(), b = second.result();
        assertEquals(a.home, b.home);
        assertEquals(a.away, b.away);
        assertEquals(a.goals.size(), b.goals.size());
        for (int i = 0; i < a.goals.size(); i++) {
            assertEquals(a.goals.get(i).side, b.goals.get(i).side);
            assertEquals(a.goals.get(i).minute, b.goals.get(i).minute);
            assertEquals(a.goals.get(i).scorer, b.goals.get(i).scorer);
            assertEquals(a.goals.get(i).assist, b.goals.get(i).assist);
        }
    }

    @Test public void finalStatisticsAreMarkedAsActualSimulationCounters() throws Exception {
        AIMatchSimulation sim = match(1204L, true);
        sim.finishNow();
        org.json.JSONObject stats = sim.statisticsSnapshot();
        assertEquals(MatchStatsSnapshot.ACTUAL,
                stats.getJSONObject("provenance").getString("player_stats"));
        assertEquals(MatchStatsSnapshot.ACTUAL,
                stats.getJSONObject("provenance").getString("team_stats"));
    }

    @Test public void watchedAndSkippedMatchesHaveIdenticalFullTimeResultsForSameSeed() {
        AIMatchSimulation watched = match(1205L, true);
        AIMatchSimulation skipped = match(1205L, true);

        int guard = 0;
        while (!watched.isFinished() && guard++ < 40000) watched.step();
        assertTrue("Tonton harus mencapai full-time", watched.isFinished());
        skipped.finishNow();

        MatchEngine.Result a = watched.result();
        MatchEngine.Result b = skipped.result();
        assertEquals(a.seed, b.seed);
        assertEquals(a.home, b.home);
        assertEquals(a.away, b.away);
        assertEquals(a.goals.size(), b.goals.size());
        for (int i = 0; i < a.goals.size(); i++) {
            MatchEngine.Goal ga = a.goals.get(i), gb = b.goals.get(i);
            assertEquals(ga.side, gb.side);
            assertEquals(ga.minute, gb.minute);
            assertEquals(ga.scorer, gb.scorer);
            assertEquals(ga.assist, gb.assist);
        }
    }

}
