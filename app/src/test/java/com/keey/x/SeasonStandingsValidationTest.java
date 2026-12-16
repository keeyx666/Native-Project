package com.keey.x;

import org.json.JSONObject;
import org.junit.Test;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import static org.junit.Assert.*;

public class SeasonStandingsValidationTest {
    private final Set<Long> teams = new HashSet<>(Arrays.asList(10L, 11L, 12L));

    @Test public void acceptsValidFixtureResult() throws Exception {
        assertTrue(SeasonData.validStandingResult(
                new JSONObject().put("home_team_id", 10).put("away_team_id", 11)
                        .put("home_goals", 2).put("away_goals", 1), teams));
    }

    @Test public void rejectsMissingClubAndSelfFixture() throws Exception {
        assertFalse(SeasonData.validStandingResult(
                new JSONObject().put("home_team_id", 10).put("away_team_id", 99)
                        .put("home_goals", 1).put("away_goals", 0), teams));
        assertFalse(SeasonData.validStandingResult(
                new JSONObject().put("home_team_id", 10).put("away_team_id", 10)
                        .put("home_goals", 1).put("away_goals", 0), teams));
    }

    @Test public void rejectsInvalidScoreRange() throws Exception {
        assertFalse(SeasonData.validStandingResult(
                new JSONObject().put("home_team_id", 10).put("away_team_id", 11)
                        .put("home_goals", -1).put("away_goals", 0), teams));
        assertFalse(SeasonData.validStandingResult(
                new JSONObject().put("home_team_id", 10).put("away_team_id", 11)
                        .put("home_goals", 31).put("away_goals", 0), teams));
    }
}
