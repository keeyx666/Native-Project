package com.keey.x;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;

public class NativeSaveRepositoryTest {
    private SaveFileCodec.SaveDocument fixture(JSONObject player) throws Exception {
        JSONObject gameplayers = new JSONObject()
                .put("cols", new JSONArray().put("id").put("serial").put("json"))
                .put("rows", new JSONArray().put(new JSONArray()
                        .put("CARD-123").put(77).put(player.toString())));
        JSONObject root = new JSONObject()
                .put("format", "73ml-save")
                .put("schema", 1)
                .put("meta", new JSONObject())
                .put("tables", new JSONObject()
                        .put("gameplayers", gameplayers)
                        .put("squads", new JSONObject()
                                .put("cols", new JSONArray().put("squad_id").put("json"))
                                .put("rows", new JSONArray())));
        return SaveFileCodec.read(new ByteArrayInputStream(
                root.toString().getBytes(StandardCharsets.UTF_8)));
    }

    @Test public void readsPlayerNameAliases() throws Exception {
        NativeSaveRepository.PlayerRecord player = new NativeSaveRepository(
                fixture(new JSONObject().put("player_name", "Known Alias")
                        .put("_overall", 85).put("parameters", new JSONArray())))
                .getPlayers().get(0);
        assertEquals("Known Alias", player.name);
    }

    @Test public void preservesEmptyNameWhenSourceHasNoVerifiedName() throws Exception {
        NativeSaveRepository.PlayerRecord player = new NativeSaveRepository(
                fixture(new JSONObject().put("_overall", 85)
                        .put("parameters", new JSONArray())))
                .getPlayers().get(0);
        assertEquals("", player.name);
        assertEquals("CARD-123", player.card);
    }

    @Test public void rejectsWritesWhenSaveLayoutIsNotFullyRecognized() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture(new JSONObject()
                .put("name", "Read Only")
                .put("_overall", 85)
                .put("parameters", new JSONArray().put(50)));
        doc.getData().put("schema", SaveGuard.KNOWN_SCHEMA_MAX + 1);
        NativeSaveRepository repository = new NativeSaveRepository(doc);
        try {
            repository.setPlayerOverall("CARD-123", 90);
            org.junit.Assert.fail("Unknown/incomplete save layout must reject writes");
        } catch (IllegalStateException expected) {
            org.junit.Assert.assertTrue(expected.getMessage().contains("hanya dapat dibaca"));
        }
        assertEquals(85, new JSONObject(doc.getTables().getJSONObject("gameplayers")
                .getJSONArray("rows").getJSONArray(0).getString(2)).getInt("_overall"));
    }

}
