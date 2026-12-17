package com.keey.x;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class MatchDayResultIntegrityTest {
    private JSONObject match(long home, long away, int hg, int ag) throws Exception {
        return new JSONObject().put("home_team_id", home).put("away_team_id", away)
                .put("home_goals", hg).put("away_goals", ag);
    }

    @Test public void acceptsCompleteRoundWithOneUserFixture() throws Exception {
        JSONArray results = new JSONArray().put(match(10, 11, 2, 0)).put(match(12, 13, 1, 1));
        MatchDay.validateSimulatedResults(results, 10, 2, 1);
    }

    @Test public void rejectsMissingOrExtraResults() throws Exception {
        JSONArray results = new JSONArray().put(match(10, 11, 2, 0));
        try { MatchDay.validateSimulatedResults(results, 10, 2, 1); fail(); }
        catch (IllegalStateException expected) { }
        results.put(match(12, 13, 0, 0));
        results.put(match(14, 15, 1, 0));
        try { MatchDay.validateSimulatedResults(results, 10, 2, 1); fail(); }
        catch (IllegalStateException expected) { }
    }

    @Test public void rejectsDuplicateClubsAndInvalidScores() throws Exception {
        JSONArray duplicate = new JSONArray().put(match(10, 11, 1, 0)).put(match(11, 12, 0, 0));
        try { MatchDay.validateSimulatedResults(duplicate, 10, 2, 1); fail(); }
        catch (IllegalStateException expected) { }
        JSONArray invalid = new JSONArray().put(match(10, 11, 31, 0));
        try { MatchDay.validateSimulatedResults(invalid, 10, 1, 1); fail(); }
        catch (IllegalStateException expected) { }
    }

    @Test public void rejectsMissingUserFixture() throws Exception {
        JSONArray results = new JSONArray().put(match(11, 12, 0, 0));
        try { MatchDay.validateSimulatedResults(results, 10, 1, 1); fail(); }
        catch (IllegalStateException expected) { }
    }
}
