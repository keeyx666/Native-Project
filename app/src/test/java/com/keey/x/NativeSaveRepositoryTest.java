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
                .put("tables", new JSONObject().put("gameplayers", gameplayers));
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
}
