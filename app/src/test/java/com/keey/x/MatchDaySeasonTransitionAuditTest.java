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
    @Test public void careerAppearanceIndexesIncludesStartersAndSubstitutes() {
        java.util.List<MatchEngine.Player> xi = new java.util.ArrayList<>();
        java.util.Map<String, Integer> indexes = new java.util.HashMap<>();
        java.util.List<Integer> starters = new java.util.ArrayList<>();
        for (int i = 0; i < 11; i++) {
            String key = "c" + i;
            xi.add(new MatchEngine.Player(key, i == 0 ? "GK" : "MF", 120));
            indexes.put(key, i);
            starters.add(i);
        }
        indexes.put("c11", 11);
        indexes.put("c12", 12);
        indexes.put("c13", 13);
        java.util.List<Stamina.Sub> subs = new java.util.ArrayList<>();
        subs.add(new Stamina.Sub(60, "c5", new MatchEngine.Player("c11", "MF", 120)));
        subs.add(new Stamina.Sub(70, "c11", new MatchEngine.Player("c12", "MF", 120)));
        subs.add(new Stamina.Sub(80, "c12", new MatchEngine.Player("c13", "MF", 120)));

        java.util.List<Integer> appeared =
                MatchDay.careerAppearanceIndexes(starters, xi, subs, indexes);
        assertEquals(14, appeared.size());
        assertTrue(appeared.contains(5)); // starter tetap tercatat tampil
        assertTrue(appeared.contains(11));
        assertTrue(appeared.contains(12)); // pemain pengganti yang kemudian keluar
        assertTrue(appeared.contains(13)); // pergantian berantai terakhir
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
