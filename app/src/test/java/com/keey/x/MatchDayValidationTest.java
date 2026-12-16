package com.keey.x;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class MatchDayValidationTest {
    @Test public void acceptsCompleteRoundWithOneUserFixture() throws Exception {
        JSONArray round = new JSONArray()
                .put(new JSONObject().put("home_team_id", 10).put("away_team_id", 11))
                .put(new JSONObject().put("home_team_id", 12).put("away_team_id", 13));
        MatchDay.validateRoundFixture(round, 10, 1);
    }

    @Test public void rejectsMissingUserFixture() throws Exception {
        JSONArray round = new JSONArray()
                .put(new JSONObject().put("home_team_id", 12).put("away_team_id", 13));
        try { MatchDay.validateRoundFixture(round, 10, 1); fail("must reject"); }
        catch (IllegalStateException expected) { assertTrue(expected.getMessage().contains("tepat satu")); }
    }

    @Test public void rejectsDuplicateClubInRound() throws Exception {
        JSONArray round = new JSONArray()
                .put(new JSONObject().put("home_team_id", 10).put("away_team_id", 11))
                .put(new JSONObject().put("home_team_id", 11).put("away_team_id", 12));
        try { MatchDay.validateRoundFixture(round, 10, 1); fail("must reject"); }
        catch (IllegalStateException expected) { assertTrue(expected.getMessage().contains("lebih dari sekali")); }
    }

    @Test public void rejectsEmptyRound() {
        try { MatchDay.validateRoundFixture(new JSONArray(), 10, 1); fail("must reject"); }
        catch (IllegalStateException expected) { assertTrue(expected.getMessage().contains("kosong")); }
    }
}
