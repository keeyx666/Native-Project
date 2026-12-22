package com.keey.x;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class MatchDaySeasonArchiveTest {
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
        return new JSONObject().put("season", 3).put("schedule_v2", schedule).put("played", played);
    }
    @Test public void archiveSnapshotPreservesResultsAndAddsMetadata() throws Exception {
        JSONObject state = completeState();
        JSONObject summary = new JSONObject().put("season", 3).put("team", 10)
                .put("points", 6).put("team_name", "Old Club");
        JSONObject archive = MatchDay.buildSeasonArchiveSnapshot(state, summary, 3, 113, 10);
        assertTrue(archive.optBoolean("archived"));
        assertEquals(3, archive.optInt("season"));
        assertEquals(113, archive.optLong("competition"));
        assertEquals(10, archive.optLong("team"));
        assertEquals(2, archive.getJSONObject("played").length());
        assertEquals(6, archive.getJSONObject("career_summary").optInt("points"));
        assertEquals("Old Club", archive.getJSONObject("career_summary").optString("team_name"));
        assertFalse(state.has("archived"));
    }
    @Test public void rejectsIncompleteOrInvalidArchiveIdentity() throws Exception {
        JSONObject incomplete = completeState();
        incomplete.getJSONObject("played").remove("2");
        try { MatchDay.buildSeasonArchiveSnapshot(incomplete, new JSONObject(), 3, 113, 10); fail(); }
        catch (IllegalStateException expected) { }
        try { MatchDay.buildSeasonArchiveSnapshot(completeState(), new JSONObject(), 3, 0, 10); fail(); }
        catch (IllegalArgumentException expected) { }
        try {
            MatchDay.buildSeasonArchiveSnapshot(completeState(),
                    new JSONObject().put("season", 3).put("team", 12), 3, 113, 10);
            fail();
        } catch (IllegalArgumentException expected) { }
    }
}
