package com.keey.x;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class MatchDaySeasonCompletionTest {
    private JSONObject match(long h, long a, int hg, int ag) throws Exception {
        return new JSONObject().put("home_team_id", h).put("away_team_id", a)
                .put("home_goals", hg).put("away_goals", ag);
    }
    private JSONObject state(boolean includeSecondRound) throws Exception {
        JSONArray schedule = new JSONArray()
                .put(new JSONObject().put("fixture", 1).put("match_list",
                        new JSONArray().put(match(10, 11, -1, -1))))
                .put(new JSONObject().put("fixture", 2).put("match_list",
                        new JSONArray().put(match(11, 10, -1, -1))));
        JSONObject played = new JSONObject();
        played.put("1", new JSONObject().put("matches", new JSONArray().put(match(10, 11, 1, 0))));
        if (includeSecondRound)
            played.put("2", new JSONObject().put("matches", new JSONArray().put(match(11, 10, 0, 2))));
        return new JSONObject().put("schedule_v2", schedule).put("played", played);
    }
    @Test public void requiresEveryRound() throws Exception {
        assertFalse(MatchDay.isSeasonComplete(state(false), 2));
        assertTrue(MatchDay.isSeasonComplete(state(true), 2));
    }
    @Test public void rejectsResultThatDoesNotMatchSchedule() throws Exception {
        JSONObject s = state(true);
        s.getJSONObject("played").put("2", new JSONObject().put("matches",
                new JSONArray().put(match(12, 13, 0, 0))));
        assertFalse(MatchDay.isSeasonComplete(s, 2));
    }
    @Test public void rejectsInvalidRoundCountAndEmptyState() throws Exception {
        assertFalse(MatchDay.isSeasonComplete(null, 2));
        assertFalse(MatchDay.isSeasonComplete(state(true), 0));
    }
}
