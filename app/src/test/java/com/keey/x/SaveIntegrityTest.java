package com.keey.x;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class SaveIntegrityTest {
    @Test public void everyEditKindBlocksCompetitiveAndKeepsUniqueReasons() throws Exception {
        JSONObject data = new JSONObject();
        assertFalse(SaveIntegrity.isMarked(data));
        SaveIntegrity.mark(data, SaveIntegrity.FINANCE);
        SaveIntegrity.mark(data, SaveIntegrity.PLAYER);
        SaveIntegrity.mark(data, SaveIntegrity.FINANCE);
        JSONObject i = data.getJSONObject("keeyx_integrity");
        assertTrue(i.getBoolean("player_editor_used"));
        assertTrue(i.getBoolean("editor_used"));
        assertFalse(i.getBoolean("competitive_eligible"));
        assertEquals(SaveIntegrity.FINANCE, i.getString("reason"));
        JSONArray r = i.getJSONArray("reasons");
        assertEquals(2, r.length());
        assertEquals(SaveIntegrity.FINANCE, r.getString(0));
        assertEquals(SaveIntegrity.PLAYER, r.getString(1));
        assertTrue(SaveIntegrity.isMarked(data));
    }

    @Test public void metaKeysMapToReasons() {
        assertEquals(SaveIntegrity.FINANCE, SaveIntegrity.reasonForMeta("iml_finance_v1"));
        assertEquals(SaveIntegrity.COACH, SaveIntegrity.reasonForMeta("iml_coach_v1"));
        assertEquals(SaveIntegrity.HISTORY, SaveIntegrity.reasonForMeta("iml_honors_v1"));
        assertEquals(SaveIntegrity.HISTORY, SaveIntegrity.reasonForMeta("my_league_history_8"));
        assertEquals(SaveIntegrity.HEALTH, SaveIntegrity.reasonForMeta("iml_health_v1"));
        assertEquals(SaveIntegrity.WORLD, SaveIntegrity.reasonForMeta("iml_world_lg_119"));
        assertEquals(SaveIntegrity.MATCH, SaveIntegrity.reasonForMeta("my_league_state_v1"));
        assertEquals(SaveIntegrity.OTHER, SaveIntegrity.reasonForMeta("lain"));
    }
}
