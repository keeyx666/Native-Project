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

    @Test public void removePlayerPurgesWorldFinanceHealthAndSquadReferencesAtomically() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject root = doc.getData();
        JSONObject meta = root.getJSONObject("meta");
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        world.put("clubs", new JSONObject().put("5", new JSONObject()
                .put("squad", new JSONArray().put("77"))));
        meta.put("iml_world_v1", world.toString());
        JSONObject finance = new JSONObject(meta.getString("iml_finance_v1"));
        finance.put("relationships", new JSONObject().put("players", new JSONObject()
                .put("77", new JSONObject().put("card", 1001L))));
        meta.put("iml_finance_v1", finance.toString());

        NativeCareerRepository repo = new NativeCareerRepository(doc);
        assertEquals(1, repo.removePlayersByCard(java.util.Collections.singletonList("1001")));

        NativeCareerRepository after = new NativeCareerRepository(doc);
        assertEquals(1, after.playerCount());
        assertEquals("1002", after.cardAt(0));
        JSONObject savedWorld = new JSONObject(doc.getData().getJSONObject("meta").getString("iml_world_v1"));
        assertFalse(savedWorld.getJSONObject("players").has("77"));
        assertEquals(0, savedWorld.getJSONObject("clubs").getJSONObject("5").getJSONArray("squad").length());
        JSONObject savedFinance = new JSONObject(doc.getData().getJSONObject("meta").getString("iml_finance_v1"));
        assertFalse(savedFinance.getJSONObject("relationships").getJSONObject("players").has("77"));
        JSONObject savedHealth = new JSONObject(doc.getData().getJSONObject("meta").getString("iml_health_v1"));
        assertTrue(savedHealth.getJSONObject("cards").has("1002"));
        JSONObject squad = new JSONObject(doc.getData().getJSONObject("tables").getJSONObject("squads")
                .getJSONArray("rows").getJSONArray(0).getString(1));
        JSONArray list = squad.getJSONObject("squad_data").getJSONArray("player_list");
        assertEquals(1, list.length());
        assertEquals(1002L, list.getJSONObject(0).getJSONObject("gameplayer_id").getLong("id"));
        JSONArray order = squad.getJSONObject("squad_data").getJSONObject("squad_gameplan")
                .getJSONObject("match_plan_settings").getJSONArray("order");
        assertEquals(11, order.getInt(0));
        assertEquals(255, order.getInt(1));
        assertTrue(doc.isDirty());
        assertTrue(SaveIntegrity.hasReason(doc.getData(), SaveIntegrity.PLAYER));
        assertTrue(SaveIntegrity.hasReason(doc.getData(), SaveIntegrity.SQUAD));
    }

    @Test public void dedupeKeepsHighestOverallAndFirstOnTies() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject root = doc.getData();
        JSONArray rows = root.getJSONObject("tables").getJSONObject("gameplayers").getJSONArray("rows");
        JSONObject second = new JSONObject(rows.getJSONArray(1).getString(2));
        second.put("_overall", 92);
        rows.getJSONArray(1).put(2, second.toString());
        JSONObject first = new JSONObject(rows.getJSONArray(0).getString(2));
        first.put("_overall", 70);
        rows.getJSONArray(0).put(2, first.toString());

        JSONObject meta = root.getJSONObject("meta");
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        JSONObject players = world.getJSONObject("players");
        players.put("88", new JSONObject().put("id", "88").put("name", "Kiper Satu")
                .put("card", 1002L).put("club", 5));
        meta.put("iml_world_v1", world.toString());

        NativeCareerRepository repo = new NativeCareerRepository(doc);
        assertEquals(1, repo.deduplicatePlayersByName());
        NativeCareerRepository after = new NativeCareerRepository(doc);
        assertEquals(1, after.playerCount());
        assertEquals("1002", after.cardAt(0));
        assertEquals("Kiper Satu", after.displayName(0));
    }

    @Test public void completedSeasonArchivePersistsIdempotentlyAndRejectsConflicts() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        doc.getData().getJSONObject("summary").put("comp", 113);
        doc.markDirty();
        NativeCareerRepository repo = new NativeCareerRepository(doc);

        JSONObject schedule = new JSONObject();
        JSONArray rounds = new JSONArray()
                .put(new JSONObject().put("fixture", 1).put("match_list", new JSONArray()
                        .put(new JSONObject().put("home_team_id", 5).put("away_team_id", 6)
                                .put("home_goals", -1).put("away_goals", -1))))
                .put(new JSONObject().put("fixture", 2).put("match_list", new JSONArray()
                        .put(new JSONObject().put("home_team_id", 6).put("away_team_id", 5)
                                .put("home_goals", -1).put("away_goals", -1))));
        JSONObject played = new JSONObject()
                .put("1", new JSONObject().put("matches", new JSONArray()
                        .put(new JSONObject().put("home_team_id", 5).put("away_team_id", 6)
                                .put("home_goals", 2).put("away_goals", 0))))
                .put("2", new JSONObject().put("matches", new JSONArray()
                        .put(new JSONObject().put("home_team_id", 6).put("away_team_id", 5)
                                .put("home_goals", 1).put("away_goals", 1))));
        repo.putMeta("my_league_state_v1", new JSONObject()
                .put("schedule_v2", rounds).put("played", played));

        JSONObject first = MatchDay.archiveCompletedSeason(repo);
        assertTrue(first.getBoolean("archived"));
        assertEquals(1, first.getInt("season"));
        assertEquals(5, first.getLong("team"));
        JSONObject second = MatchDay.archiveCompletedSeason(repo);
        assertEquals(first.toString(), second.toString());

        repo.putMeta("my_league_history_1", new JSONObject()
                .put("season", 1).put("team", 99).put("archived", true));
        org.junit.Assert.assertThrows(IllegalStateException.class,
                () -> MatchDay.archiveCompletedSeason(repo));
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
    @Test public void readOnlyHealthAndWorldMutationsRejectWithoutChangingSave() throws Exception {
        assertReadOnlyRootMutationRejects(new ReadOnlyMutation() {
            public void run(NativeCareerRepository r) throws Exception { r.healAll(); }
        });
        assertReadOnlyRootMutationRejects(new ReadOnlyMutation() {
            public void run(NativeCareerRepository r) throws Exception { r.healOne("1002"); }
        });
        assertReadOnlyRootMutationRejects(new ReadOnlyMutation() {
            public void run(NativeCareerRepository r) throws Exception { r.syncWorld(0); }
        });
    }

    @Test public void readOnlySquadAndArchiveMutationsRejectWithoutChangingSave() throws Exception {
        assertReadOnlyRootMutationRejects(new ReadOnlyMutation() {
            public void run(NativeCareerRepository r) throws Exception { r.placePlayer("1002", 11); }
        });
        assertReadOnlyRootMutationRejects(new ReadOnlyMutation() {
            public void run(NativeCareerRepository r) throws Exception { r.swapPlayers("1001", "1002"); }
        });
        assertReadOnlyRootMutationRejects(new ReadOnlyMutation() {
            public void run(NativeCareerRepository r) throws Exception { r.reservePlayer("1002"); }
        });
        assertReadOnlyRootMutationRejects(new ReadOnlyMutation() {
            public void run(NativeCareerRepository r) throws Exception { r.setCaptainCard("1002"); }
        });
        assertReadOnlyRootMutationRejects(new ReadOnlyMutation() {
            public void run(NativeCareerRepository r) throws Exception { r.setFormationPoint(0, false, 0, 4, 48); }
        });
        assertReadOnlyRootMutationRejects(new ReadOnlyMutation() {
            public void run(NativeCareerRepository r) throws Exception { r.cleanArchive(); }
        });
    }

    @Test public void readOnlyBulkPlayerMutationsRejectWithoutChangingSave() throws Exception {
        assertReadOnlyRootMutationRejects(new ReadOnlyMutation() {
            public void run(NativeCareerRepository r) throws Exception { r.boostAll(80); }
        });
        assertReadOnlyRootMutationRejects(new ReadOnlyMutation() {
            public void run(NativeCareerRepository r) throws Exception { r.caPaAll(300, 400); }
        });
        assertReadOnlyRootMutationRejects(new ReadOnlyMutation() {
            public void run(NativeCareerRepository r) throws Exception { r.contractAll(60); }
        });
        assertReadOnlyRootMutationRejects(new ReadOnlyMutation() {
            public void run(NativeCareerRepository r) throws Exception { r.ageAll(30); }
        });
        assertReadOnlyRootMutationRejects(new ReadOnlyMutation() {
            public void run(NativeCareerRepository r) throws Exception { r.setUniformNumber(0, 10); }
        });
    }

    private void assertReadOnlyRootMutationRejects(ReadOnlyMutation mutation) throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject root = doc.getData();
        root.put("schema", SaveGuard.KNOWN_SCHEMA_MAX + 1);
        String before = root.toString();
        NativeCareerRepository repository = new NativeCareerRepository(doc);
        assertTrue(repository.readOnlyReason() != null);
        try {
            mutation.run(repository);
            org.junit.Assert.fail("Mutasi harus ditolak pada save read-only");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains("Mode lihat saja"));
        }
        assertEquals(before, root.toString());
        assertFalse(doc.isDirty());
    }

    
    @Test public void readOnlyReadApisReturnDetachedJsonSnapshots() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject root = doc.getData();
        root.put("schema", SaveGuard.KNOWN_SCHEMA_MAX + 1);
        String before = root.toString();
        NativeCareerRepository r = new NativeCareerRepository(doc);

        r.metaKeysHolder().put("injected", "value");
        r.metaObject("iml_coach_v1").put("name", "Changed");
        r.metaArray("iml_honors_v1").put(new JSONObject().put("season", 999));
        r.coach().put("name", "Changed again");
        r.honors().put(new JSONObject().put("season", 1000));
        r.playerView(0).put("_overall", 999);
        r.summary().put("season", 777);
        JSONArray ratingRows = r.ratingRows();
        if (ratingRows != null) ratingRows.put(new JSONArray().put("injected"));
        SaveFileCodec.SaveDocument detached = r.document();
        detached.getData().put("injected", true);
        detached.getTables().put("injected", new JSONObject());

        assertEquals(before, root.toString());
        assertFalse(doc.isDirty());
        assertEquals("Keey", r.coach().getString("name"));
        assertEquals(1, r.honors().length());
        assertTrue(r.metaKeysHolder().has("iml_coach_v1"));
    }


    private static JSONArray archivedRatingRow(int season, String scope, String player) throws Exception {
        return new JSONArray().put(scope).put(season).put(1).put(10).put(player)
                .put(20).put(8.1).put(90).put(1).put(0).put(0);
    }

    @Test public void ratingRowsIncludingArchivesRestoresOldSeasonsWithoutDuplicates() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject root = doc.getData();
        JSONArray oldRow = archivedRatingRow(1, "119:5", "p1");
        JSONArray currentRow = archivedRatingRow(4, "119:5", "p1");
        root.getJSONObject("tables").put("iml_player_ratings",
                new JSONObject().put("cols", new JSONArray())
                        .put("rows", new JSONArray().put(oldRow).put(currentRow)));
        JSONObject archive = new JSONObject().put("season", 1).put("competition", 119).put("team", 5)
                .put("archived", true).put("player_ratings_archived", true)
                .put("player_ratings", new JSONArray().put(new JSONArray(oldRow.toString())));
        root.getJSONObject("meta").put("my_league_history_1", archive.toString());

        JSONArray merged = new NativeCareerRepository(doc).ratingRowsIncludingArchives();
        assertEquals(2, merged.length());
        assertEquals(1, merged.getJSONArray(0).optInt(1));
        assertEquals(4, merged.getJSONArray(1).optInt(1));
    }

    private interface ReadOnlyMutation {
        void run(NativeCareerRepository repository) throws Exception;
    }

    @Test public void pesdbSameIdUpdateKeepsInternalCardAndSynchronizesWorldRecord() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        JSONObject meta = doc.getData().getJSONObject("meta");
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        JSONObject worldPlayer = world.getJSONObject("players").getJSONObject("77");
        worldPlayer.put("wage", 10).put("until", 20);
        meta.put("iml_world_v1", world.toString());

        NativeCareerRepository repo = new NativeCareerRepository(doc);
        JSONObject current = repo.player(0);
        current.put("_pesdb_card_id", "123456");
        repo.writePlayerSynced(0, current);

        PesdbParser.Result result = new PesdbParser.Result();
        result.name = "Updated Keeper";
        result.card = "123456";
        result.ovr = 88;
        PesdbPlan plan = PesdbPlan.build(result,
                java.util.Collections.<String>emptySet(),
                java.util.Collections.<Integer>emptySet(),
                java.util.Collections.<Integer>emptySet(),
                java.util.Collections.<Integer>emptySet());
        KxPesdbSync.Pick pick = new KxPesdbSync.Pick("https://pesdb.net/player/123456", plan);

        JSONObject updated = repo.player(0);
        KxPesdbSync.apply(updated, repo.cardAt(0), pick, true);
        java.util.Map<Integer, JSONObject> stagedUpdates = new java.util.LinkedHashMap<>();
        stagedUpdates.put(0, updated);
        repo.writePlayersSyncedAtomically(stagedUpdates);

        NativeCareerRepository after = new NativeCareerRepository(doc);
        assertEquals("1001", after.cardAt(0));
        assertEquals("Updated Keeper", after.player(0).getString("name"));
        JSONObject syncedWorld = new JSONObject(doc.getData().getJSONObject("meta")
                .getString("iml_world_v1"));
        JSONObject synced = syncedWorld.getJSONObject("players").getJSONObject("77");
        assertEquals("1001", String.valueOf(synced.get("card")));
        assertEquals("Updated Keeper", synced.getString("name"));
        assertEquals("GK", synced.getString("pos"));
        assertEquals(180, synced.getInt("ca"));
        assertEquals(180, synced.getInt("pa"));
        assertEquals(10, synced.getInt("wage"));
        assertEquals(20, synced.getInt("until"));
    }

    @Test public void pesdbAtomicUpdateRejectsChangedInternalIdWithoutPartialMutation() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativeCareerRepository repo = new NativeCareerRepository(doc);
        String before = doc.getData().toString();
        JSONObject changed = repo.player(0);
        changed.getJSONObject("gameplayer_id").put("id", 9999L);
        java.util.Map<Integer, JSONObject> updates = new java.util.LinkedHashMap<>();
        updates.put(0, changed);

        try {
            repo.writePlayersSyncedAtomically(updates);
            org.junit.Assert.fail("changed internal ID must be rejected");
        } catch (org.json.JSONException expected) {
            assertTrue(expected.getMessage().contains("ID internal"));
        }
        assertEquals(before, doc.getData().toString());
        assertFalse(doc.isDirty());
    }

    @Test public void pesdbAtomicUpdateRejectsBadLaterIndexWithoutCommittingEarlierPlayer() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativeCareerRepository repo = new NativeCareerRepository(doc);
        String before = doc.getData().toString();
        JSONObject first = repo.player(0);
        first.put("name", "Should Not Commit");
        java.util.Map<Integer, JSONObject> updates = new java.util.LinkedHashMap<>();
        updates.put(0, first);
        updates.put(99, first);

        try {
            repo.writePlayersSyncedAtomically(updates);
            org.junit.Assert.fail("invalid later index must abort transaction");
        } catch (org.json.JSONException expected) {
            assertTrue(expected.getMessage().contains("Target update"));
        }
        assertEquals(before, doc.getData().toString());
        assertFalse(doc.isDirty());
    }

    @Test public void pesdbAtomicUpdateRejectsStalePesdbMappingWithoutMutation() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativeCareerRepository repo = new NativeCareerRepository(doc);
        JSONObject current = repo.player(0);
        current.put("_pesdb_card_id", "123456");
        repo.writePlayerSynced(0, current);
        String before = doc.getData().toString();

        JSONObject proposed = repo.player(0);
        proposed.put("name", "Stale Update");
        java.util.Map<Integer, JSONObject> updates = new java.util.LinkedHashMap<>();
        updates.put(0, proposed);
        java.util.Map<Integer, String> expected = new java.util.LinkedHashMap<>();
        expected.put(0, "654321");

        try {
            repo.writePlayersSyncedAtomically(updates, expected);
            org.junit.Assert.fail("stale PESDB mapping must be rejected");
        } catch (org.json.JSONException expectedFailure) {
            assertTrue(expectedFailure.getMessage().contains("berubah sejak preview"));
        }
        assertEquals(before, doc.getData().toString());
    }

    @Test public void pesdbAtomicUpdateRejectsChangedInternalSerialWithoutMutation() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativeCareerRepository repo = new NativeCareerRepository(doc);
        String before = doc.getData().toString();
        JSONObject proposed = repo.player(0);
        proposed.getJSONObject("gameplayer_id").put("serial", 99);
        java.util.Map<Integer, JSONObject> updates = new java.util.LinkedHashMap<>();
        updates.put(0, proposed);

        try {
            repo.writePlayersSyncedAtomically(updates);
            org.junit.Assert.fail("changed internal serial must be rejected");
        } catch (org.json.JSONException expectedFailure) {
            assertTrue(expectedFailure.getMessage().contains("Serial internal"));
        }
        assertEquals(before, doc.getData().toString());
    }

    @Test public void duplicateNameNormalizationMatchesAccentedAndPunctuatedNames() {
        assertEquals("jose", NativeCareerRepository.normalizePlayerName("José"));
        assertEquals("joaodasilva", NativeCareerRepository.normalizePlayerName("João da Silva"));
        assertEquals("kylianmbappe", NativeCareerRepository.normalizePlayerName("Kylian Mbappé"));
        assertEquals("", NativeCareerRepository.normalizePlayerName(" — "));
    }


}
