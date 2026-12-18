package com.keey.x;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import static org.junit.Assert.*;

public class NativeSquadRepositoryTest {
    private SaveFileCodec.SaveDocument fixture() throws Exception {
        JSONObject p1 = new JSONObject().put("gameplayer_id", new JSONObject().put("id", 101).put("serial", 1)).put("uniform_number", 9);
        JSONObject p2 = new JSONObject().put("gameplayer_id", new JSONObject().put("id", 102).put("serial", 2)).put("uniform_number", 10);
        JSONArray order = new JSONArray().put(0).put(1);
        JSONObject formation = new JSONObject().put("formation_offensive", new JSONArray().put(new JSONObject().put("position_x", 50).put("position_y", 50)))
                .put("formation_defensive", new JSONArray().put(new JSONObject().put("position_x", 40).put("position_y", 60)))
                .put("is_position_edited", new JSONArray().put("NO").put("NO")).put("team_style", "Balanced");
        JSONObject match = new JSONObject().put("order", order).put("captain", 0);
        JSONObject gamePlan = new JSONObject().put("match_plan_settings", match).put("formation", new JSONArray().put(formation));
        JSONObject squadData = new JSONObject().put("player_list", new JSONArray().put(p1).put(p2))
                .put("squad_gameplan", gamePlan);
        JSONObject squad = new JSONObject().put("name", "First Team").put("squad_data", squadData);
        JSONObject tables = new JSONObject().put("squads", new JSONObject().put("cols", new JSONArray().put("id").put("json")).put("rows", new JSONArray().put(new JSONArray().put("club-1").put(squad))));
        JSONObject root = new JSONObject().put("format", "73ml-save").put("schema", 6).put("tables", tables);
        return SaveFileCodec.read(new ByteArrayInputStream(root.toString().getBytes(StandardCharsets.UTF_8)));
    }

    @Test public void assignsAndSwapsSlotsWithoutDuplicates() throws Exception {
        NativeSquadRepository repo = new NativeSquadRepository(fixture());
        repo.assignPlayerToSlot(102, 2, 0);
        assertEquals(0, repo.getSlotForPlayer(1));
        assertEquals(1, repo.getSlotForPlayer(0));
    }

    @Test public void reserveAndCaptainArePersistedInDocument() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativeSquadRepository repo = new NativeSquadRepository(doc);
        repo.movePlayerToReserve(101, 1);
        repo.setCaptain(102, 2);
        assertEquals(NativeSquadRepository.RESERVE_SLOT, repo.getSlotForPlayer(0));
        assertEquals(1, repo.getCaptainPlayerListIndex());
    }

    @Test public void formationCoordinatesAreBoundedAndSaved() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativeSquadRepository repo = new NativeSquadRepository(doc);
        repo.setFormationPosition(0, false, 0, 25, 75);
        assertEquals(25, repo.getFormationPoint(0, false, 0).optInt("position_x"));
        assertEquals(75, repo.getFormationPoint(0, false, 0).optInt("position_y"));
        try { repo.setFormationPosition(0, false, 0, 101, 50); fail("expected bounds validation"); }
        catch (IllegalArgumentException expected) { }
    }

    @Test public void rejectsUnknownPlayerAndInvalidSlot() throws Exception {
        NativeSquadRepository repo = new NativeSquadRepository(fixture());
        try { repo.assignPlayerToSlot(999, 1, 0); fail("expected missing player"); }
        catch (org.json.JSONException expected) { }
        repo.assignPlayerToSlot(101, 1, 23);
        assertEquals(23, repo.getSlotForPlayer(0));
        try { repo.assignPlayerToSlot(101, 1, 24); fail("expected invalid slot"); }
        catch (IllegalArgumentException expected) { }
    }
}
