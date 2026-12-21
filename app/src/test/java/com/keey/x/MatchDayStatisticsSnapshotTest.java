package com.keey.x;

import org.json.JSONObject;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

public class MatchDayStatisticsSnapshotTest {
    private List<MatchEngine.Player> team(String prefix) {
        List<MatchEngine.Player> players = new ArrayList<>();
        String[] groups = {"GK","DF","DF","DF","DF","MF","MF","MF","FW","FW","FW"};
        for (int i = 0; i < 11; i++) players.add(new MatchEngine.Player(prefix + (100 + i), groups[i], 150));
        return players;
    }

    @Test public void engineSimulationLabelsXgAsEstimate() throws Exception {
        MatchEngine.Result result = MatchEngine.play(team("c"), team("n"), 12345L);
        JSONObject snapshot = MatchDay.snapshotForResult(2, 113, 4, 10, 20, result,
                false, 1766332800000L);
        assertEquals(MatchStatsSnapshot.MODE_ENGINE_SIM, snapshot.getString("mode"));
        assertEquals(MatchStatsSnapshot.MODEL_ESTIMATE,
                snapshot.getJSONObject("provenance").getString("xg"));
        assertTrue(snapshot.getJSONObject("team_stats").getDouble("xg_home") >= 0);
    }

    @Test public void liveResultDoesNotInventXgAndUsesStablePlayerIds() throws Exception {
        MatchEngine.Result result = MatchEngine.play(team("c"), team("n"), 12345L);
        JSONObject snapshot = MatchDay.snapshotForResult(2, 113, 4, 10, 20, result,
                true, 1766332800000L);
        assertEquals(MatchStatsSnapshot.MODE_PLAYED, snapshot.getString("mode"));
        assertTrue(snapshot.getJSONObject("team_stats").isNull("xg_home"));
        assertEquals(MatchStatsSnapshot.UNAVAILABLE,
                snapshot.getJSONObject("provenance").getString("xg"));
        JSONObject players = snapshot.getJSONObject("player_stats");
        java.util.Iterator<String> keys = players.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            assertTrue(key.startsWith("10:c") || key.startsWith("20:n"));
        }
    }

    @Test public void snapshotCarriesSeasonCompetitionAndFixtureIdentity() throws Exception {
        MatchEngine.Result result = MatchEngine.play(team("c"), team("n"), 12345L);
        JSONObject snapshot = MatchDay.snapshotForResult(3, 119, 7, 10, 20, result,
                false, 1766332800000L);
        assertEquals("season-3:comp-119:round-7:10-20", snapshot.getString("match_id"));
    }
}
