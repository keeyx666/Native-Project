package com.keey.x;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class NativeCareerRepositoryTest {
    private static JSONArray params(int pos, int age46, int attr) {
        JSONArray a = new JSONArray();
        for (int i = 0; i < 64; i++) a.put(0);
        try {
            a.put(0, pos);
            for (int i = 14; i <= 40; i++) a.put(i, attr);
            a.put(33, 5);
            a.put(46, age46);
            a.put(47, 180);
            a.put(48, 75);
        } catch (Exception e) { throw new RuntimeException(e); }
        return a;
    }

    private static JSONObject player(long card, int pos) throws Exception {
        return new JSONObject()
                .put("gameplayer_id", new JSONObject().put("id", card).put("serial", 1))
                .put("parameters", params(pos, 28, 60))
                .put("_careerplan_base_parameters", params(pos, 28, 60))
                .put("play_style", new JSONArray().put(0).put(0))
                .put("_iml_ca", new JSONObject().put("ca", 170).put("pa", 180))
                .put("_iml_contract", new JSONObject().put("wage", 10).put("until", 20))
                .put("_iml_years", 0)
                .put("_nation_id", 236);
    }

    private SaveFileCodec.SaveDocument fixture() throws Exception {
        JSONArray rows = new JSONArray()
                .put(new JSONArray().put(1001L).put(1).put(player(1001L, 0).toString()))
                .put(new JSONArray().put(1002L).put(1).put(player(1002L, 12).toString()));
        JSONObject world = new JSONObject().put("players", new JSONObject()
                .put("77", new JSONObject().put("id", "77").put("name", "Kiper Satu").put("card", 1001L)
                        .put("pos", "GK").put("ca", 170).put("pa", 180)));
        JSONObject squad = new JSONObject().put("squad_data", new JSONObject()
                .put("player_list", new JSONArray()
                        .put(new JSONObject().put("gameplayer_id", new JSONObject().put("id", 1001L).put("serial", 1)).put("uniform_number", 1))
                        .put(new JSONObject().put("gameplayer_id", new JSONObject().put("id", 1002L).put("serial", 1)).put("uniform_number", 9)))
                .put("squad_gameplan", new JSONObject()
                        .put("match_plan_settings", new JSONObject().put("order", new JSONArray().put(0).put(11)).put("captain", 0))
                        .put("formation", new JSONArray().put(new JSONObject()
                                .put("formation_offensive", new JSONArray().put(new JSONObject().put("role", 0).put("position_x", 3).put("position_y", 52)))
                                .put("formation_defensive", new JSONArray().put(new JSONObject().put("role", 0).put("position_x", 2).put("position_y", 52)))
                                .put("is_position_edited", new JSONArray().put("NO").put("NO"))))));
        JSONObject meta = new JSONObject()
                .put("iml_world_v1", world.toString())
                .put("iml_finance_v1", new JSONObject().put("budget", 100.0).toString())
                .put("iml_coach_v1", new JSONObject().put("name", "Keey")
                        .put("attributes", new JSONObject().put("coaching", 10).put("youth", 20))
                        .put("wallet", new JSONObject().put("balance_eur", 5)).toString())
                .put("iml_health_v1", new JSONObject().put("cards", new JSONObject()
                        .put("1002", new JSONObject().put("fatigue", 30).put("injury", new JSONObject().put("days", 3)))).toString())
                .put("iml_honors_v1", new JSONArray().put(new JSONObject().put("season", 1).put("team", 5)
                        .put("trophies", new JSONArray().put(NativeCareerRepository.TROPHY_LEAGUE_CN))).toString());
        JSONObject root = new JSONObject()
                .put("format", "73ml-save").put("schema", 1)
                .put("summary", new JSONObject().put("season", 1).put("team", 5))
                .put("meta", meta)
                .put("tables", new JSONObject()
                        .put("gameplayers", new JSONObject().put("cols", new JSONArray().put("id").put("serial").put("json")).put("rows", rows))
                        .put("squads", new JSONObject().put("cols", new JSONArray().put("id").put("json")).put("rows", new JSONArray().put(new JSONArray().put(1).put(squad.toString())))));
        return SaveFileCodec.read(new ByteArrayInputStream(root.toString().getBytes(StandardCharsets.UTF_8)));
    }

    @Test public void resolvesNamesFromWorldData() throws Exception {
        NativeCareerRepository r = new NativeCareerRepository(fixture());
        assertEquals("Kiper Satu", r.displayName(0));
        assertEquals("", r.resolvedName(1));
        assertEquals("KeeyX #1002", r.displayName(1));
    }

    @Test public void ageMappingRoundTripsForSupportedAges() throws Exception {
        JSONObject p = player(1L, 0);
        for (int age = 16; age <= 40; age++) {
            NativeCareerRepository.applyAge(p, age);
            assertEquals(age, NativeCareerRepository.age(p));
        }
    }

    @Test public void bulkActionsFollowLegacyRules() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativeCareerRepository r = new NativeCareerRepository(doc);
        assertEquals(1, r.healAll());
        assertFalse(r.isInjured("1002"));
        assertEquals(2 * 26, r.boostAll(99));
        assertEquals(5, NativeCareerRepository.param(r.player(0), 33));
        int[] res = r.caPaAll(100, 50);
        assertEquals(2, res[0]);
        assertEquals(NativeCareerRepository.CAPA_MIN, NativeCareerRepository.caPa(r.player(0))[0]);
        assertEquals(NativeCareerRepository.CAPA_MIN, NativeCareerRepository.caPa(r.player(0))[1]);
        assertEquals(2, r.contractAll(60));
        r.addBudget(1e9);
        assertEquals(1e9 + 100, r.budget(), 0.001);
        r.maxCoach();
        assertEquals(90, r.coach().getJSONObject("attributes").getInt("youth"));
        assertTrue(doc.isDirty());
        // World record follows CA/PA edits.
        assertEquals(NativeCareerRepository.CAPA_MIN, r.worldRecord("1001").getInt("ca"));
    }

    @Test public void squadSwapAndUniformNumberSwap() throws Exception {
        NativeCareerRepository r = new NativeCareerRepository(fixture());
        assertNull(r.swapPlayers("1001", "1002"));
        NativeCareerRepository.SquadView v = r.squad();
        assertEquals(11, v.slotOf(0));
        assertEquals(0, v.slotOf(1));
        assertEquals("Kiper Satu", r.setUniformNumber(1, 1));
        v = r.squad();
        assertEquals(9, v.list.getJSONObject(0).getInt("uniform_number"));
        assertEquals(1, v.list.getJSONObject(1).getInt("uniform_number"));
    }

    @Test public void formationPointEditIsSavedAndReserve() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativeCareerRepository r = new NativeCareerRepository(doc);
        assertEquals(1, r.formationPresetCount());
        r.setFormationPoint(0, false, 0, 4, 48);
        // Tersimpan ke baris save (dibaca ulang dari dokumen), bukan hanya salinan.
        JSONObject p = new NativeCareerRepository(doc).formationPoints(0, false).getJSONObject(0);
        assertEquals(4, p.getInt("position_x"));
        assertEquals(48, p.getInt("position_y"));
        assertEquals(2, r.formationPoints(0, true).getJSONObject(0).getInt("position_x"));
        assertNull(r.reservePlayer("1002"));
        assertEquals(255, r.squad().slotOf(1));
        assertNull(r.placePlayer("1002", 11));
        assertEquals(11, r.squad().slotOf(1));
    }

    @Test(expected = IllegalArgumentException.class)
    public void formationPointRejectsOutOfRange() throws Exception {
        new NativeCareerRepository(fixture()).setFormationPoint(0, false, 0, 101, 50);
    }

    @Test public void trophyToggleUpdatesHonors() throws Exception {
        NativeCareerRepository r = new NativeCareerRepository(fixture());
        JSONObject season = r.honors().getJSONObject(0);
        assertTrue(r.hasTrophy(season, "league"));
        assertNull(r.toggleTrophy(0, "league"));
        assertFalse(r.hasTrophy(r.honors().getJSONObject(0), "league"));
        assertNull(r.toggleTrophy(0, "top4"));
        assertTrue(r.hasTrophy(r.honors().getJSONObject(0), "top4"));
    }

    private static JSONArray ratingRow(int season, String scope, String player) throws Exception {
        return new JSONArray().put(scope).put(season).put(1).put(10).put(player)
                .put(20).put(8.1).put(90).put(1).put(0).put(0);
    }

    private static JSONObject ratingArchive(int season, JSONArray archivedRows) throws Exception {
        return new JSONObject().put("season", season).put("competition", 119).put("team", 5)
                .put("archived", true).put("player_ratings_archived", true)
                .put("player_ratings", archivedRows);
    }

    @Test public void cleanArchiveRemovesOnlyRatingsCoveredByCompleteSeasonArchive() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject root = doc.getData();
        root.getJSONObject("summary").put("season", 4);
        JSONArray archivedRow = ratingRow(1, "119:5", "p1");
        JSONArray rows = new JSONArray()
                .put(archivedRow)
                .put(ratingRow(2, "119:5", "p2"))
                .put(ratingRow(1, "116:5", "p3"))
                .put(ratingRow(4, "119:5", "p4"));
        root.getJSONObject("tables").put("iml_player_ratings",
                new JSONObject().put("cols", new JSONArray()).put("rows", rows));
        root.getJSONObject("meta").put("my_league_history_1",
                ratingArchive(1, new JSONArray().put(new JSONArray(archivedRow.toString()))).toString());

        NativeCareerRepository repo = new NativeCareerRepository(doc);
        int cleaned = repo.cleanArchive();
        assertEquals(1, cleaned);
        JSONArray kept = repo.ratingRows();
        assertEquals(3, kept.length());
        assertEquals("p2", kept.getJSONArray(0).optString(4));
        assertEquals("p3", kept.getJSONArray(1).optString(4));
        assertEquals("p4", kept.getJSONArray(2).optString(4));
    }

    @Test public void ratingRowsIncludingArchivesRestoresOldSeasonsWithoutDuplicates() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject root = doc.getData();
        JSONArray oldRow = ratingRow(1, "119:5", "p1");
        JSONArray currentRow = ratingRow(4, "119:5", "p1");
        root.getJSONObject("tables").put("iml_player_ratings",
                new JSONObject().put("cols", new JSONArray())
                        .put("rows", new JSONArray().put(oldRow).put(currentRow)));
        root.getJSONObject("meta").put("my_league_history_1",
                ratingArchive(1, new JSONArray().put(new JSONArray(oldRow.toString()))).toString());

        JSONArray merged = new NativeCareerRepository(doc).ratingRowsIncludingArchives();
        assertEquals(2, merged.length());
        assertEquals(1, merged.getJSONArray(0).optInt(1));
        assertEquals(4, merged.getJSONArray(1).optInt(1));
    }

    @Test public void cleanArchivePreservesRatingsWhenArchiveIsMissingOrIncomplete() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject root = doc.getData();
        root.getJSONObject("summary").put("season", 4);
        JSONArray first = ratingRow(1, "119:5", "p1");
        JSONArray second = ratingRow(1, "119:5", "p2");
        root.getJSONObject("tables").put("iml_player_ratings",
                new JSONObject().put("cols", new JSONArray()).put("rows", new JSONArray().put(first).put(second)));
        root.getJSONObject("meta").put("my_league_history_1",
                ratingArchive(1, new JSONArray().put(new JSONArray(first.toString()))).toString());

        NativeCareerRepository repo = new NativeCareerRepository(doc);
        assertEquals(0, repo.cleanArchive());
        assertEquals(2, repo.ratingRows().length());
    }
}
