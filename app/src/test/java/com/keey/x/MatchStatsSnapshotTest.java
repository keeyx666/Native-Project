package com.keey.x;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class MatchStatsSnapshotTest {
    private JSONObject valid() throws Exception {
        return MatchStatsSnapshot.create("season-2:fixture-7", MatchStatsSnapshot.MODE_PLAYED,
                "keeyx-play-v1", 10, 11, 1766332800000L, 2, 1,
                new JSONObject().put("possession_home", JSONObject.NULL)
                        .put("shots_home", 0),
                new JSONObject().put("10:c1001", new JSONObject().put("goals", 1)),
                new JSONObject().put("shots_home", MatchStatsSnapshot.ACTUAL)
                        .put("xg_home", MatchStatsSnapshot.UNAVAILABLE));
    }

    @Test public void roundTripsAndKeepsNullDistinctFromZero() throws Exception {
        JSONObject parsed = MatchStatsSnapshot.parse(valid());
        JSONObject stats = parsed.getJSONObject("team_stats");
        assertTrue(stats.isNull("possession_home"));
        assertEquals(0, stats.getInt("shots_home"));
    }

    @Test public void rejectsSlotIndexAsPlayerIdentity() throws Exception {
        try {
            MatchStatsSnapshot.create("m1", "played", "engine", 1, 2, 1766332800000L, 0, 0,
                    new JSONObject(), new JSONObject().put("0", new JSONObject()),
                    new JSONObject());
            fail("slot index must not be accepted");
        } catch (IllegalArgumentException expected) { }
    }

    @Test public void rejectsUnnormalizedNumericPlayerId() throws Exception {
        try {
            MatchStatsSnapshot.create("m1", "played", "engine", 1, 2, 1766332800000L, 0, 0,
                    new JSONObject(), new JSONObject().put("1:12345", new JSONObject()),
                    new JSONObject());
            fail("numeric catalog IDs must be normalized with their source prefix");
        } catch (IllegalArgumentException expected) { }
    }

    @Test public void acceptsLegacyPlayerStatsWithoutHistoricalName() throws Exception {
        JSONObject parsed = MatchStatsSnapshot.parse(valid());
        assertFalse(parsed.getJSONObject("player_stats").getJSONObject("10:c1001").has("display_name"));
    }

    @Test public void rejectsInvalidHistoricalDisplayName() throws Exception {
        JSONObject raw = valid();
        raw.getJSONObject("player_stats").getJSONObject("10:c1001").put("display_name", 123);
        try { MatchStatsSnapshot.parse(raw); fail("display_name must be text"); }
        catch (IllegalArgumentException expected) { }
    }

    @Test public void rejectsUnsupportedSchema() throws Exception {
        JSONObject raw = valid();
        raw.put("schema_version", 99);
        try { MatchStatsSnapshot.parse(raw); fail(); }
        catch (IllegalArgumentException expected) { }
    }

    @Test public void rejectsDuplicateTeamIdentityAndInvalidScore() throws Exception {
        try {
            MatchStatsSnapshot.create("m1", "played", "engine", 1, 1, 1766332800000L, 0, 0,
                    new JSONObject(), new JSONObject(), new JSONObject());
            fail();
        } catch (IllegalArgumentException expected) { }
        try {
            MatchStatsSnapshot.create("m1", "played", "engine", 1, 2, 1766332800000L, -1, 0,
                    new JSONObject(), new JSONObject(), new JSONObject());
            fail();
        } catch (IllegalArgumentException expected) { }
    }

    @Test public void rejectsOversizedSnapshot() throws Exception {
        JSONObject large = new JSONObject().put("blob", new String(new char[MatchStatsSnapshot.MAX_JSON_CHARS]).replace('\0', 'x'));
        try {
            MatchStatsSnapshot.create("m1", "played", "engine", 1, 2, 1766332800000L, 0, 0,
                    large, new JSONObject(), new JSONObject());
            fail();
        } catch (IllegalArgumentException expected) { }
    }
}
