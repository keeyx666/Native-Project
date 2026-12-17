package com.keey.x;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class MatchDayRolloverPreflightTest {
    private JSONObject match(long h, long a, int hg, int ag) throws Exception {
        return new JSONObject().put("home_team_id", h).put("away_team_id", a)
                .put("home_goals", hg).put("away_goals", ag);
    }
    private JSONObject state() throws Exception {
        JSONArray schedule = new JSONArray()
                .put(new JSONObject().put("fixture", 1).put("match_list", new JSONArray().put(match(10, 11, -1, -1))))
                .put(new JSONObject().put("fixture", 2).put("match_list", new JSONArray().put(match(11, 10, -1, -1))));
        JSONObject played = new JSONObject()
                .put("1", new JSONObject().put("matches", new JSONArray().put(match(10, 11, 1, 0))))
                .put("2", new JSONObject().put("matches", new JSONArray().put(match(11, 10, 0, 1))));
        return new JSONObject().put("season", 3).put("competition", 113)
                .put("schedule_v2", schedule).put("played", played);
    }
    private JSONObject archive() throws Exception {
        return new JSONObject().put("season", 3).put("team", 10).put("archived", true);
    }
    private JSONObject world() throws Exception {
        return new JSONObject().put("competition", 113)
                .put("clubs", new JSONObject().put("10", new JSONObject().put("name", "Club")))
                .put("players", new JSONObject().put("700", new JSONObject().put("club", 10)));
    }
    private JSONObject finance() throws Exception {
        return new JSONObject().put("budget", 100).put("start", 100).put("ledger", new JSONArray());
    }
    @Test public void acceptsCompleteCoreDataWithoutMutatingInputs() throws Exception {
        JSONObject state = state(), world = world(), finance = finance(), archive = archive();
        assertTrue(MatchDay.rolloverCoreDataReady(state, world, finance, archive, 10, 3));
        assertFalse(state.has("completed"));
        assertEquals(1, world.getJSONObject("clubs").length());
        assertEquals(100, finance.optInt("budget"));
    }
    @Test public void rejectsMissingOrMismatchedCoreData() throws Exception {
        assertFalse(MatchDay.rolloverCoreDataReady(state(), world(), finance(), archive(), 10, 4));
        JSONObject brokenFinance = finance();
        brokenFinance.remove("ledger");
        assertFalse(MatchDay.rolloverCoreDataReady(state(), world(), brokenFinance, archive(), 10, 3));
        JSONObject brokenWorld = world();
        brokenWorld.put("competition", 999);
        assertFalse(MatchDay.rolloverCoreDataReady(state(), brokenWorld, finance(), archive(), 10, 3));
    }
}
