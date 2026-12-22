package com.keey.x;

import static org.junit.Assert.*;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/** Compatibility checks for old saves and untrusted embedded match-stat snapshots. */
public class SaveFileCodecLegacyMatchStatsTest {
    private static JSONObject legacySave(JSONObject meta) throws Exception {
        JSONObject table = new JSONObject()
                .put("cols", new JSONArray().put("id").put("name"))
                .put("rows", new JSONArray().put(new JSONArray().put(7).put("Legacy Player")));
        JSONObject save = new JSONObject()
                .put("format", "73ml-save")
                .put("schema", 6)
                .put("summary", new JSONObject().put("club", "Legacy Club"))
                .put("tables", new JSONObject().put("players", table));
        if (meta != null) save.put("meta", meta);
        return save;
    }

    private static SaveFileCodec.SaveDocument roundTrip(JSONObject source) throws Exception {
        SaveFileCodec.SaveDocument imported = SaveFileCodec.read(new ByteArrayInputStream(
                source.toString().getBytes(StandardCharsets.UTF_8)));
        ByteArrayOutputStream exported = new ByteArrayOutputStream();
        SaveFileCodec.write(imported, exported);
        return SaveFileCodec.readXsave(new ByteArrayInputStream(exported.toByteArray()));
    }

    @Test public void legacySaveWithoutMatchSnapshotsRemainsImportableAndDoesNotInventStats()
            throws Exception {
        JSONObject oldPlayed = new JSONObject()
                .put("1", new JSONObject().put("home_score", 2).put("away_score", 0));
        JSONObject oldLeague = new JSONObject().put("played", oldPlayed);
        SaveFileCodec.SaveDocument reopened = roundTrip(legacySave(new JSONObject()
                .put("my_league_state_v1", oldLeague.toString())));

        JSONObject storedMeta = reopened.getData().getJSONObject("meta");
        JSONObject storedLeague = new JSONObject(storedMeta.getString("my_league_state_v1"));
        JSONObject oldMatch = storedLeague.getJSONObject("played").getJSONObject("1");
        assertEquals(2, oldMatch.getInt("home_score"));
        assertFalse("Old match must remain without a fabricated snapshot",
                oldMatch.has("match_stats_v1"));
    }

    @Test public void malformedEmbeddedSnapshotDoesNotBecomeTrustedAfterXsaveRoundTrip()
            throws Exception {
        JSONObject malformed = new JSONObject()
                .put("schema_version", 1)
                .put("match_id", "legacy-corrupt")
                .put("mode", "played")
                .put("engine_model", "unknown")
                .put("home_team_id", 10)
                .put("away_team_id", 11)
                .put("captured_at_epoch_ms", 1766332800000L)
                .put("score", new JSONObject().put("home", 2).put("away", 1))
                .put("team_stats", new JSONObject().put("shots_home", 4))
                .put("player_stats", new JSONObject().put("10:12345",
                        new JSONObject().put("goals", 1)))
                .put("provenance", new JSONObject().put("team_stats", "actual"));
        JSONObject match = new JSONObject().put("match_stats_v1", malformed);
        JSONObject league = new JSONObject().put("played", new JSONObject().put("1", match));
        SaveFileCodec.SaveDocument reopened = roundTrip(legacySave(new JSONObject()
                .put("my_league_state_v1", league.toString())));

        JSONObject storedLeague = new JSONObject(reopened.getData().getJSONObject("meta")
                .getString("my_league_state_v1"));
        JSONObject stored = storedLeague.getJSONObject("played").getJSONObject("1")
                .getJSONObject("match_stats_v1");
        try {
            MatchStatsSnapshot.parse(stored);
            fail("Malformed legacy numeric player identity must not be trusted");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("dinormalisasi"));
        }
    }
}
