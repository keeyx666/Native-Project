package com.keey.x;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.json.JSONArray;
import org.json.JSONObject;

public class SeasonDataTest {
    @Test public void cleanClubNameStripsKitColorCodeButKeepsRomanNumeralAndShortNames() {
        assertEquals("Bilbao", SeasonData.cleanClubName("Bilbao BR"));
        assertEquals("Vigo II", SeasonData.cleanClubName("Vigo AB II"));
        assertEquals("Valladolid MB", SeasonData.cleanClubName("Valladolid MB"));
        assertEquals("AZ", SeasonData.cleanClubName("AZ"));
        assertEquals("", SeasonData.cleanClubName(null));
        assertEquals("Real Sociedad", SeasonData.cleanClubName("  Real Sociedad  "));
    }

    @Test public void leagueCatalogResolvesNameAndCountry() {
        assertEquals("Premier League", SeasonData.leagueName(113));
        assertEquals("La Liga", SeasonData.leagueName(119));
        assertEquals("Serie A", SeasonData.leagueName(116));
        assertEquals("Ligue 1", SeasonData.leagueName(122));
        assertTrue(SeasonData.leagueName(999999).startsWith("Liga"));
        assertEquals("", SeasonData.leagueCountry(999999));
    }

    @Test public void availableLeaguesIncludesCustomSaveCompetitionsDeterministically() throws Exception {
        JSONObject savedLeagues = new JSONObject()
                .put("999001", new JSONObject())
                .put("119", new JSONObject())
                .put("900310", new JSONObject())
                .put("not-a-number", new JSONObject())
                .put("0", new JSONObject())
                .put("-2", new JSONObject())
                .put("999002", "not an object");

        java.util.List<Long> ids = new java.util.ArrayList<>(
                java.util.Arrays.asList(113L, 119L));
        SeasonData.appendDynamicLeagueIds(ids, savedLeagues);

        assertEquals(java.util.Arrays.asList(113L, 119L, 900310L, 999001L), ids);
    }

    @Test public void europeNamesAreOriginalLabels() {
        // Tidak boleh memakai nama resmi; cukup label internal yang konsisten.
        assertTrue(SeasonData.europeName("ucl").length() > 0);
        assertTrue(SeasonData.europeName("uel").length() > 0);
    }

    @Test public void clubNamesCatalogHasRealNames() {
        assertEquals("FC Barcelona", ClubNames.real(108));
        assertEquals("Real Madrid", ClubNames.real(109));
        assertEquals("Atlético Madrid", ClubNames.real(172));
        assertTrue("katalog klub minimal 140 nama", ClubNames.size() >= 140);
    }
    @Test public void playedRoundValidationRequiresExactScheduledFixtures() throws Exception {
        JSONArray scheduled = new JSONArray()
                .put(new JSONObject().put("home_team_id", 10).put("away_team_id", 20))
                .put(new JSONObject().put("home_team_id", 30).put("away_team_id", 40));
        JSONArray played = new JSONArray()
                .put(new JSONObject().put("home_team_id", 10).put("away_team_id", 20)
                        .put("home_goals", 2).put("away_goals", 1))
                .put(new JSONObject().put("home_team_id", 30).put("away_team_id", 40)
                        .put("home_goals", 0).put("away_goals", 0));
        assertTrue(SeasonData.validPlayedRoundMatches(scheduled, played, 10));
    }

    @Test public void playedRoundValidationRejectsDuplicateMissingAndInvalidFixtures() throws Exception {
        JSONArray scheduled = new JSONArray()
                .put(new JSONObject().put("home_team_id", 10).put("away_team_id", 20))
                .put(new JSONObject().put("home_team_id", 30).put("away_team_id", 40));
        JSONObject valid = new JSONObject().put("home_team_id", 10).put("away_team_id", 20)
                .put("home_goals", 1).put("away_goals", 0);
        JSONArray duplicate = new JSONArray().put(valid)
                .put(new JSONObject(valid.toString()));
        assertTrue(!SeasonData.validPlayedRoundMatches(scheduled, duplicate, 10));

        JSONArray missing = new JSONArray().put(valid);
        assertTrue(!SeasonData.validPlayedRoundMatches(scheduled, missing, 10));

        JSONArray wrongPair = new JSONArray().put(valid)
                .put(new JSONObject().put("home_team_id", 40).put("away_team_id", 30)
                        .put("home_goals", 0).put("away_goals", 0));
        assertTrue(!SeasonData.validPlayedRoundMatches(scheduled, wrongPair, 10));

        JSONArray excessiveScore = new JSONArray().put(valid)
                .put(new JSONObject().put("home_team_id", 30).put("away_team_id", 40)
                        .put("home_goals", 31).put("away_goals", 0));
        assertTrue(!SeasonData.validPlayedRoundMatches(scheduled, excessiveScore, 10));
    }

}
