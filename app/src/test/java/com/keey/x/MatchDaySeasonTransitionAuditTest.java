package com.keey.x;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class MatchDaySeasonTransitionAuditTest {
    private JSONObject match(long h, long a, int hg, int ag) throws Exception {
        return new JSONObject().put("home_team_id", h).put("away_team_id", a)
                .put("home_goals", hg).put("away_goals", ag);
    }
    private JSONObject completeState() throws Exception {
        JSONArray schedule = new JSONArray()
                .put(new JSONObject().put("fixture", 1).put("match_list", new JSONArray().put(match(10, 11, -1, -1))))
                .put(new JSONObject().put("fixture", 2).put("match_list", new JSONArray().put(match(11, 10, -1, -1))));
        JSONObject played = new JSONObject()
                .put("1", new JSONObject().put("matches", new JSONArray().put(match(10, 11, 1, 0))))
                .put("2", new JSONObject().put("matches", new JSONArray().put(match(11, 10, 0, 1))));
        return new JSONObject().put("schedule_v2", schedule).put("played", played);
    }
    @Test public void allowsTransitionOnlyAfterCompleteSeasonAndUserFixtures() throws Exception {
        assertTrue(MatchDay.seasonTransitionReady(completeState(), 2, 10));
        JSONObject incomplete = completeState();
        incomplete.getJSONObject("played").remove("2");
        assertFalse(MatchDay.seasonTransitionReady(incomplete, 2, 10));
    }
    @Test public void rejectsWrongTeamAndMissingUserFixture() throws Exception {
        assertFalse(MatchDay.seasonTransitionReady(completeState(), 2, -1));
        JSONObject missing = completeState();
        missing.getJSONObject("played").put("2", new JSONObject().put("matches",
                new JSONArray().put(match(12, 13, 0, 0))));
        assertFalse(MatchDay.seasonTransitionReady(missing, 2, 10));
    }
}
