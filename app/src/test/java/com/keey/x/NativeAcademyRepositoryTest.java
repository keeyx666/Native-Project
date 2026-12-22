package com.keey.x;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class NativeAcademyRepositoryTest {
    private static JSONObject candidate() throws Exception {
        JSONArray params = new JSONArray();
        for (int i = 0; i < 64; i++) params.put(0);
        params.put(0, 8);
        params.put(14, 50);
        params.put(46, 15);
        params.put(47, 176);
        params.put(48, 69);
        return new JSONObject()
                .put("name", "Oliver Dalrymple")
                .put("gameplayer_id", new JSONObject().put("id", 8538600L).put("serial", 0))
                .put("parameters", params)
                .put("_overall", 60)
                .put("_nation_id", 204)
                .put("_iml_ca", new JSONObject().put("ca", 74).put("pa", 91))
                .put("_iml_contract", new JSONObject().put("wage", 5).put("until", 9))
                .put("_iml_youth", new JSONObject().put("season", 7)
                        .put("date", "2033-01-10").put("profile", new JSONObject().put("v", 2)));
    }

    private SaveFileCodec.SaveDocument fixture() throws Exception {
        JSONObject existingPlayer = new JSONObject()
                .put("gameplayer_id", new JSONObject().put("id", 1001).put("serial", 1500000001L))
                .put("name", "Existing")
                .put("parameters", new JSONArray().put(0));
        JSONArray gpRows = new JSONArray().put(new JSONArray()
                .put(1001).put(1500000001L).put(existingPlayer.toString()));
        JSONObject squad = new JSONObject().put("squad_data", new JSONObject()
                .put("player_list", new JSONArray().put(new JSONObject()
                        .put("gameplayer_id", new JSONObject().put("id", 1001).put("serial", 1500000001L))
                        .put("uniform_number", 1)))
                .put("squad_gameplan", new JSONObject().put("match_plan_settings",
                        new JSONObject().put("order", new JSONArray().put(0)).put("captain", 0))));
        JSONObject youthCandidate = new JSONObject().put("doc", candidate()).put("gap", 19.3);
        JSONObject youthSeason = new JSONObject().put("date", "2033-01-10")
                .put("drawn", new JSONArray())
                .put("waiting", new JSONObject().put("8538600", youthCandidate));
        JSONObject youth = new JSONObject().put("seasons",
                new JSONObject().put("7-w", youthSeason)).put("persons", new JSONArray());

        JSONObject world = new JSONObject()
                .put("season", 7)
                .put("players", new JSONObject().put("77", new JSONObject()
                        .put("id", "77").put("name", "Existing").put("card", 1001)
                        .put("club", 5).put("status", "active")))
                .put("clubs", new JSONObject().put("5", new JSONObject()
                        .put("name", "KeeyX FC").put("payroll", 10).put("wage_cap", 100)
                        .put("budget", 500)));
        JSONObject finance = new JSONObject().put("budget", 500)
                .put("relationships", new JSONObject().put("players", new JSONObject()));
        JSONObject meta = new JSONObject()
                .put("iml_youth_v1", youth.toString())
                .put("iml_world_v1", world.toString())
                .put("iml_finance_v1", finance.toString())
                .put("iml_health_v1", new JSONObject().put("cards", new JSONObject()).toString());
        JSONObject root = new JSONObject().put("format", "73ml-save").put("schema", 1)
                .put("summary", new JSONObject().put("season", 7).put("team", 5))
                .put("meta", meta)
                .put("tables", new JSONObject()
                        .put("gameplayers", new JSONObject().put("cols",
                                new JSONArray().put("id").put("serial").put("json")).put("rows", gpRows))
                        .put("squads", new JSONObject().put("cols",
                                new JSONArray().put("id").put("json"))
                                .put("rows", new JSONArray().put(new JSONArray().put(1).put(squad.toString())))));
        return SaveFileCodec.read(new ByteArrayInputStream(
                root.toString().getBytes(StandardCharsets.UTF_8)));
    }

    @Test public void listsWaitingCandidatesWithoutMutatingSave() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        String before = doc.getData().toString();
        JSONArray candidates = new NativeAcademyRepository(doc).listWaitingCandidates();
        assertEquals(1, candidates.length());
        assertEquals("Oliver Dalrymple", candidates.getJSONObject(0).getString("name"));
        assertEquals("8538600", candidates.getJSONObject(0).getString("candidate_id"));
        assertEquals(before, doc.getData().toString());
    }

    @Test public void recruitmentCommitsAllSaveReferencesTogether() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject result = new NativeAcademyRepository(doc).recruit("7-w", "8538600", 5);
        assertTrue(result.getBoolean("committed"));
        assertEquals(1500000002L, result.getLong("serial"));
        assertEquals(2, result.getInt("shirt_number"));

        JSONObject root = doc.getData();
        JSONObject tables = root.getJSONObject("tables");
        JSONArray gpRows = tables.getJSONObject("gameplayers").getJSONArray("rows");
        assertEquals(2, gpRows.length());
        assertEquals(8538600L, gpRows.getJSONArray(1).getLong(0));
        assertEquals(1500000002L, gpRows.getJSONArray(1).getLong(1));

        JSONObject meta = root.getJSONObject("meta");
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        JSONObject worldPlayer = world.getJSONObject("players").getJSONObject("78");
        assertEquals("Oliver Dalrymple", worldPlayer.getString("name"));
        assertEquals(5, worldPlayer.getLong("club"));
        assertEquals(8538600L, worldPlayer.getLong("card"));
        assertEquals(74, worldPlayer.getInt("ca"));
        assertEquals(91, worldPlayer.getInt("pa"));
        assertEquals(15.0, world.getJSONObject("clubs").getJSONObject("5").getDouble("payroll"), 0.001);

        JSONObject finance = new JSONObject(meta.getString("iml_finance_v1"));
        assertEquals(8538600L, finance.getJSONObject("relationships").getJSONObject("players")
                .getJSONObject("78").getLong("card"));
        JSONObject health = new JSONObject(meta.getString("iml_health_v1"));
        assertTrue(health.getJSONObject("cards").has("8538600"));

        JSONObject youth = new JSONObject(meta.getString("iml_youth_v1"));
        JSONObject season = youth.getJSONObject("seasons").getJSONObject("7-w");
        assertFalse(season.getJSONObject("waiting").has("8538600"));
        assertEquals("joined", season.getJSONArray("drawn").getJSONObject(0).getString("state"));

        JSONObject savedSquad = new JSONObject(tables.getJSONObject("squads").getJSONArray("rows")
                .getJSONArray(0).getString(1));
        JSONArray playerList = savedSquad.getJSONObject("squad_data").getJSONArray("player_list");
        assertEquals(2, playerList.length());
        assertEquals(8538600L, playerList.getJSONObject(1).getJSONObject("gameplayer_id").getLong("id"));
        assertEquals(255, savedSquad.getJSONObject("squad_data").getJSONObject("squad_gameplan")
                .getJSONObject("match_plan_settings").getJSONArray("order").getInt(1));
        assertTrue(SaveIntegrity.hasReason(root, SaveIntegrity.ACADEMY));
        assertTrue(doc.isDirty());
    }

    @Test public void rejectsDuplicateRecruitmentWithoutPartialMutation() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativeAcademyRepository repo = new NativeAcademyRepository(doc);
        repo.recruit("7-w", "8538600", 5);
        String before = doc.getData().toString();
        try {
            repo.recruit("7-w", "8538600", 5);
            fail("Expected already-recruited candidate rejection");
        } catch (org.json.JSONException expected) {
            assertTrue(expected.getMessage().contains("tidak lagi tersedia"));
            assertEquals(before, doc.getData().toString());
        }
    }

    @Test public void rejectsPayrollOverflowWithoutPartialMutation() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject meta = doc.getData().getJSONObject("meta");
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        world.getJSONObject("clubs").getJSONObject("5").put("wage_cap", 14);
        meta.put("iml_world_v1", world.toString());
        doc.getData().put("meta", meta);
        String before = doc.getData().toString();
        try {
            new NativeAcademyRepository(doc).recruit("7-w", "8538600", 5);
            fail("Expected payroll cap rejection");
        } catch (org.json.JSONException expected) {
            assertTrue(expected.getMessage().contains("payroll"));
            assertEquals(before, doc.getData().toString());
        }
    }

    @Test public void rejectsMismatchedCandidateIdentityWithoutMutation() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject meta = doc.getData().getJSONObject("meta");
        JSONObject youth = new JSONObject(meta.getString("iml_youth_v1"));
        JSONObject waiting = youth.getJSONObject("seasons").getJSONObject("7-w").getJSONObject("waiting");
        waiting.getJSONObject("8538600").getJSONObject("doc").getJSONObject("gameplayer_id").put("id", 9999);
        meta.put("iml_youth_v1", youth.toString());
        doc.getData().put("meta", meta);
        String before = doc.getData().toString();
        try {
            new NativeAcademyRepository(doc).recruit("7-w", "8538600", 5);
            fail("Expected identity mismatch rejection");
        } catch (org.json.JSONException expected) {
            assertTrue(expected.getMessage().contains("tidak cocok"));
            assertEquals(before, doc.getData().toString());
        }
    }
 
    @Test public void incompleteWaitingCandidateIsVisibleButCannotBeRecruited() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject meta = doc.getData().getJSONObject("meta");
        JSONObject youth = new JSONObject(meta.getString("iml_youth_v1"));
        JSONObject waiting = youth.getJSONObject("seasons").getJSONObject("7-w").getJSONObject("waiting");
        waiting.getJSONObject("8538600").getJSONObject("doc").put("name", " ");
        meta.put("iml_youth_v1", youth.toString());
        doc.getData().put("meta", meta);

        String before = doc.getData().toString();
        JSONArray candidates = new NativeAcademyRepository(doc).listWaitingCandidates();
        assertEquals(1, candidates.length());
        assertFalse(candidates.getJSONObject(0).getBoolean("recruitable"));
        assertEquals("Data identitas atau atribut kandidat belum lengkap",
                candidates.getJSONObject(0).getString("blocked_reason"));
        assertEquals(before, doc.getData().toString());

        try {
            new NativeAcademyRepository(doc).recruit("7-w", "8538600", 5);
            fail("Expected missing candidate name rejection");
        } catch (org.json.JSONException expected) {
            assertTrue(expected.getMessage().contains("Nama kandidat"));
            assertEquals(before, doc.getData().toString());
        }
    }

    @Test public void missingSquadRollsBackEarlierClonedMutations() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject tables = doc.getData().getJSONObject("tables");
        tables.remove("squads");
        String before = doc.getData().toString();
        try {
            new NativeAcademyRepository(doc).recruit("7-w", "8538600", 5);
            fail("Expected missing squad rejection");
        } catch (org.json.JSONException expected) {
            assertEquals(before, doc.getData().toString());
            assertFalse(doc.isDirty());
        }
    }

    @Test public void malformedFinanceMetadataRollsBackGameplayerAndWorldChanges() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject meta = doc.getData().getJSONObject("meta");
        meta.put("iml_finance_v1", "{invalid-json");
        String before = doc.getData().toString();
        try {
            new NativeAcademyRepository(doc).recruit("7-w", "8538600", 5);
            fail("Expected malformed finance metadata rejection");
        } catch (org.json.JSONException expected) {
            assertEquals(before, doc.getData().toString());
            assertFalse(doc.isDirty());
        }
    }

    @Test public void malformedHealthMetadataRollsBackAllEarlierChanges() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject meta = doc.getData().getJSONObject("meta");
        meta.put("iml_health_v1", "{invalid-json");
        String before = doc.getData().toString();
        try {
            new NativeAcademyRepository(doc).recruit("7-w", "8538600", 5);
            fail("Expected malformed health metadata rejection");
        } catch (org.json.JSONException expected) {
            assertEquals(before, doc.getData().toString());
            assertFalse(doc.isDirty());
        }
    }
    @Test public void recruitmentUsesDynamicSquadJsonColumnAndAcceptsObjectValue() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject tables = doc.getData().getJSONObject("tables");
        JSONObject squadTable = tables.getJSONObject("squads");
        JSONArray original = squadTable.getJSONArray("rows").getJSONArray(0);
        JSONObject squadJson = new JSONObject(original.getString(1));
        squadTable.put("cols", new JSONArray().put("legacy_tag").put("json").put("id"));
        squadTable.put("rows", new JSONArray().put(new JSONArray()
                .put("preserved").put(squadJson).put(1)));

        JSONObject result = new NativeAcademyRepository(doc).recruit("7-w", "8538600", 5);
        assertTrue(result.getBoolean("committed"));
        JSONArray savedRow = doc.getData().getJSONObject("tables")
                .getJSONObject("squads").getJSONArray("rows").getJSONArray(0);
        assertEquals("preserved", savedRow.getString(0));
        assertTrue(savedRow.opt(1) instanceof JSONObject);
        assertEquals(2, savedRow.getJSONObject(1).getJSONObject("squad_data")
                .getJSONArray("player_list").length());
        assertEquals(1, savedRow.getInt(2));
    }

}
