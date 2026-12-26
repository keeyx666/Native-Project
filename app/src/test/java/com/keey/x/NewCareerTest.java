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
import static org.junit.Assert.fail;

public class NewCareerTest {
    private static SaveFileCodec.SaveDocument doc(JSONObject root) throws Exception {
        return SaveFileCodec.read(new ByteArrayInputStream(root.toString().getBytes(StandardCharsets.UTF_8)));
    }

    private static NewCareer.Options opts(int league, int club) {
        NewCareer.Options o = new NewCareer.Options();
        o.league = league;
        o.club = club;
        o.coachName = "Keey";
        return o;
    }

    @Test public void localMatchPreservesLastBenchSlotAndExcludesReserves() throws Exception {
        NativeCareerRepository repo = new NativeCareerRepository(doc(NewCareer.build(opts(0, 2))));
        JSONObject team = LocalMatch.teamPayload(repo, "KeeyX", 1, "Coach");
        LocalMatch.validateTeamPayload(team);
        assertEquals(11, team.getJSONArray("xi").length());
        JSONArray bench = team.getJSONArray("bench");
        assertEquals(13, bench.length());
        NativeCareerRepository.SquadView squad = repo.squad();
        assertEquals("c" + squad.cardOf(squad.listIndexOfSlot(23)), bench.getJSONObject(12).getString("k"));

        bench.put(new JSONObject().put("k", "extra").put("g", "MF").put("ca", 120));
        try {
            LocalMatch.validateTeamPayload(team);
            fail("A fourteenth substitute must be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("13"));
        }
    }

    @Test public void everyLeaguePlaysAFullSeason() throws Exception {
        for (int lg = 0; lg < NewCareer.LEAGUES.length; lg++) {
            NativeCareerRepository r = new NativeCareerRepository(doc(NewCareer.build(opts(lg, 2))));
            assertNull(r.readOnlyReason());
            SeasonData sd = SeasonData.of(r);
            int n = NewCareer.LEAGUES[lg].clubs.length;
            assertEquals(2 * (n - 1), sd.totalRounds(sd.myState()));
            assertEquals(30, r.playerCount());
            assertEquals(11, MatchDay.xiIndexes(r).size());
            assertEquals(13, MatchDay.benchIndexes(r).size());
            assertEquals(24, MatchDay.xiIndexes(r).size() + MatchDay.benchIndexes(r).size());
            int expectedRounds = 2 * (n - 1);
            for (int round = 0; round < expectedRounds; round++) {
                assertEquals(round + 1, MatchDay.nextRound(r));
                MatchDay.Report report = MatchDay.playNextRound(r, null, null);
                assertEquals(round + 1 == expectedRounds, report.seasonFinished);
            }
            // Read before nextRound(), which retries a failed automatic rollover.
            assertEquals(2, r.summary().getInt("season"));
            JSONObject active = r.metaObject("my_league_state_v1");
            assertEquals(2, active.getInt("season"));
            assertEquals(0, active.getJSONObject("played").length());
            assertEquals(expectedRounds, active.getJSONArray("schedule_v2").length());
            JSONObject archive = r.metaObject("my_league_history_1");
            assertTrue(archive.getBoolean("archived"));
            JSONObject played = archive.getJSONObject("played");
            assertEquals(expectedRounds, played.length());
            for (int round = 1; round <= expectedRounds; round++) {
                JSONObject entry = played.getJSONObject(String.valueOf(round));
                assertEquals(n / 2, entry.getJSONArray("matches").length());
                JSONObject snapshot = MatchStatsSnapshot.parse(entry.getJSONObject("match_stats_v1"));
                assertTrue(snapshot.getString("match_id").startsWith(
                        "season-1:comp-" + sd.competition() + ":round-" + round + ":"));
            }
            assertEquals(n, SeasonData.of(r).standings(archive, sd.competition()).size());
            assertEquals(0, MatchDay.rolloverCompletedSeason(r));
            assertEquals(1, MatchDay.nextRound(r));
            MatchDay.playNextRound(r, null, null);
            assertEquals(1, r.metaObject("my_league_state_v1").getJSONObject("played").length());
            assertEquals(expectedRounds, r.metaObject("my_league_history_1").getJSONObject("played").length());
        }
    }

    @Test public void rolloverRejectsRepeatedHomeLegEvenWhenPairCountIsCorrect() throws Exception {
        java.util.List<Long> clubs = java.util.Arrays.asList(101L, 102L);
        JSONArray schedule = NewCareer.schedule(clubs, new java.util.Random(42L));
        MatchDay.validateNextSeasonSchedule(schedule, clubs);
        JSONObject first = schedule.getJSONObject(0).getJSONArray("match_list").getJSONObject(0);
        schedule.getJSONObject(1).getJSONArray("match_list").put(0, new JSONObject(first.toString()));
        try {
            MatchDay.validateNextSeasonSchedule(schedule, clubs);
            fail("The second fixture must reverse the first fixture's home and away clubs");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains("kandang/tandang"));
        }
    }

    @Test public void sourceClubIdUsesSourceWorldCatalogBeforePesFallback() throws Exception {
        JSONObject world = new JSONObject().put("clubs", new JSONObject()
                .put("99001", new JSONObject().put("name", "Deportivo Alavés"))
                .put("99002", new JSONObject().put("name", "Real Betis")));
        assertEquals(99001L, NewCareer.sourceClubId(world, "Deportivo Alavés", 4145L));
        assertEquals(99002L, NewCareer.sourceClubId(world, "Real Betis", 194L));
        assertEquals(4145L, NewCareer.sourceClubId(world, "Unknown Club", 4145L));
    }

    @Test public void realSquadUsesClubRosterArraysWhenPlayerClubFieldIsMissing() throws Exception {
        JSONObject players = new JSONObject();
        JSONArray roster = new JSONArray();
        for (int i = 0; i < NewCareer.SQUAD_SIZE; i++) {
            String pid = "pes-player-" + i;
            players.put(pid, new JSONObject().put("name", "Official Player " + i)
                    .put("ovr", 60 + i).put("pos", GameData.POS[i % GameData.POS.length]));
            roster.put(pid);
        }
        JSONObject world = new JSONObject().put("players", players)
                .put("clubs", new JSONObject().put("99001",
                        new JSONObject().put("name", "Deportivo Alavés")
                                .put("squad", new JSONObject().put("player_ids", roster))));
        assertEquals(NewCareer.SQUAD_SIZE, NewCareer.realSquad(world, 99001L).size());
    }

    @Test public void realSquadFindsSlugKeyedClubRecordByEmbeddedId() throws Exception {
        JSONObject players = new JSONObject();
        JSONArray roster = new JSONArray();
        for (int i = 0; i < NewCareer.SQUAD_SIZE; i++) {
            String pid = "slug-player-" + i;
            players.put(pid, new JSONObject().put("name", "Slug Player " + i).put("ovr", 65));
            roster.put(pid);
        }
        JSONObject world = new JSONObject().put("players", players)
                .put("clubs", new JSONObject().put("deportivo-alaves",
                        new JSONObject().put("id", 99003L).put("name", "Alavés").put("roster", roster)));
        assertEquals(99003L, NewCareer.sourceClubId(world, "Deportivo Alavés", 4145L));
        assertEquals(NewCareer.SQUAD_SIZE, NewCareer.realSquad(world, 99003L).size());
    }

    @Test public void realSquadStillSupportsDirectPlayerClubField() throws Exception {
        JSONObject players = new JSONObject();
        for (int i = 0; i < NewCareer.SQUAD_SIZE; i++) {
            players.put("direct-" + i, new JSONObject().put("name", "Direct Player " + i)
                    .put("club", 99002L).put("ovr", 60 + i));
        }
        assertEquals(NewCareer.SQUAD_SIZE,
                NewCareer.realSquad(new JSONObject().put("players", players), 99002L).size());
    }

    @Test public void officialSourceGateRejectsMissingOrGeneratedWorlds() throws Exception {
        assertFalse(NewCareer.isOfficialSourceWorld(null));
        assertFalse(NewCareer.isOfficialSourceWorld(new JSONObject().put("players", new JSONObject())));
        assertFalse(NewCareer.isOfficialSourceWorld(new JSONObject()
                .put("players", new JSONObject()).put("keeyx_generated", true)));
        assertTrue(NewCareer.isOfficialSourceWorld(new JSONObject()
                .put("players", new JSONObject().put("p1", new JSONObject().put("name", "Official")))
                .put("keeyx_generated", false)));
    }

    @Test public void generatedCareerMarksItsRosterAsGenerated() throws Exception {
        JSONObject root = NewCareer.build(opts(0, 0));
        JSONObject world = new JSONObject(root.getJSONObject("meta").getString("iml_world_v1"));
        assertTrue(world.optBoolean("keeyx_generated", false));
    }

    @Test public void completeOfficialCareerPreservesOfficialRosterProvenance() throws Exception {
        NewCareer.Options o = opts(1, 0);
        o.requireOfficialSquads = true;
        JSONObject players = new JSONObject();
        for (int club = 0; club < NewCareer.LEAGUES[o.league].clubs.length; club++) {
            long clubId = NewCareer.clubId(o.league, club);
            for (int slot = 0; slot < NewCareer.SQUAD_SIZE; slot++) {
                String id = "official-" + club + "-" + slot;
                players.put(id, new JSONObject()
                        .put("id", id).put("card", id).put("club", clubId)
                        .put("name", "Official " + club + " Player " + slot)
                        .put("pos", GameData.POS[slot % GameData.POS.length])
                        .put("ovr", 65 + (slot % 15)).put("age", 25).put("nat", "ESP")
                        .put("status", "active"));
            }
        }
        o.sourceWorld = new JSONObject().put("players", players);
        JSONObject root = NewCareer.build(o);
        JSONObject world = new JSONObject(root.getJSONObject("meta").getString("iml_world_v1"));
        assertFalse(world.optBoolean("keeyx_generated", true));
        assertEquals(NewCareer.SQUAD_SIZE, NewCareer.realSquad(world,
                NewCareer.clubId(o.league, o.club)).size());
    }

    @Test public void selectedOfficialClubCanStartWhenOpponentRosterIsMissing() throws Exception {
        NewCareer.Options o = opts(1, 0);
        o.requireSelectedOfficialSquad = true;
        JSONObject players = new JSONObject();
        long selectedClub = NewCareer.clubId(o.league, o.club);
        for (int slot = 0; slot < NewCareer.SQUAD_SIZE; slot++) {
            String id = "selected-official-" + slot;
            players.put(id, new JSONObject().put("id", id).put("card", id).put("club", selectedClub)
                    .put("name", "Selected Official " + slot)
                    .put("pos", GameData.POS[slot % GameData.POS.length])
                    .put("ovr", 65 + (slot % 15)).put("age", 25).put("nat", "ESP").put("status", "active"));
        }
        o.sourceWorld = new JSONObject().put("players", players);
        JSONObject root = NewCareer.build(o);
        JSONObject world = new JSONObject(root.getJSONObject("meta").getString("iml_world_v1"));
        assertTrue(world.optBoolean("keeyx_generated", false));
        assertTrue(world.optBoolean("keeyx_mixed_rosters", false));
        assertEquals(1, world.optInt("keeyx_official_club_count"));
        assertEquals(NewCareer.SQUAD_SIZE, NewCareer.realSquad(world, selectedClub).size());
        long opponent = NewCareer.clubId(o.league, (o.club + 1) % NewCareer.LEAGUES[o.league].clubs.length);
        assertEquals(NewCareer.SQUAD_SIZE, NewCareer.realSquad(world, opponent).size());
    }

    @Test public void selectedOfficialClubRejectsIfItsOwnRosterIsIncomplete() throws Exception {
        NewCareer.Options o = opts(1, 0);
        o.requireSelectedOfficialSquad = true;
        JSONObject players = new JSONObject();
        for (int slot = 0; slot < NewCareer.SQUAD_SIZE - 1; slot++) {
            String id = "partial-selected-" + slot;
            players.put(id, new JSONObject().put("id", id).put("card", id)
                    .put("club", NewCareer.clubId(o.league, o.club))
                    .put("name", "Partial " + slot).put("pos", GameData.POS[slot % GameData.POS.length])
                    .put("ovr", 65).put("age", 25).put("status", "active"));
        }
        o.sourceWorld = new JSONObject().put("players", players);
        try {
            NewCareer.build(o);
            fail("selected club must still require 30 official source players");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains(NewCareer.LEAGUES[o.league].clubs[o.club]));
            assertTrue(expected.getMessage().contains("29/30"));
        }
    }

    @Test public void officialCareerRejectsMissingSourceRoster() throws Exception {
        NewCareer.Options o = opts(0, 0);
        o.requireOfficialSquads = true;
        try {
            NewCareer.build(o);
            fail("official career must not generate synthetic squads without source data");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains("Skuad resmi"));
        }
    }

    @Test public void newCareerPreservesOnlyOfficialSourceRosterRecordsForLineupPreview() throws Exception {
        NewCareer.Options o = opts(0, 0);
        long selectedClub = NewCareer.clubId(o.league, o.club);
        int[] positions = {0, 2, 1, 3, 1, 5, 4, 5, 9, 10, 12};
        JSONObject players = new JSONObject();
        for (int i = 0; i < positions.length; i++) {
            String id = "release-source-" + i;
            players.put(id, new JSONObject().put("id", id).put("card", "release-card-" + i)
                    .put("club", selectedClub).put("name", "Release Source Player " + i)
                    .put("pos", positions[i]).put("ovr", 70 + i).put("age", 20 + i)
                    .put("status", "active"));
        }
        o.sourceWorld = new JSONObject().put("players", players);

        JSONObject root = NewCareer.build(o);
        JSONObject meta = root.getJSONObject("meta");
        JSONObject source = new JSONObject(meta.getString("iml_source_rosters_v1"));
        JSONObject clubs = source.getJSONObject("clubs");
        JSONObject selected = clubs.getJSONObject(String.valueOf(selectedClub));
        JSONArray preserved = selected.getJSONArray("players");

        assertEquals(11, preserved.length());
        assertEquals(11, selected.getInt("source_player_count"));
        assertFalse(selected.getBoolean("complete_30"));
        int[] expectedGroups = {0, 1, 1, 1, 1, 2, 2, 2, 3, 3, 3};
        for (int i = 0; i < preserved.length(); i++) {
            JSONObject player = preserved.getJSONObject(i);
            assertTrue(player.getString("name").startsWith("Release Source Player "));
            assertTrue(player.has("position"));
            assertTrue(player.getInt("overall") >= 70);
            if (i < expectedGroups.length) {
                int sourcePosition = -1;
                for (int pos = 0; pos < GameData.POS.length; pos++) {
                    if (GameData.POS[pos].equals(player.getString("position"))) {
                        sourcePosition = pos;
                        break;
                    }
                }
                assertEquals(expectedGroups[i], KxPesdbSync.group(sourcePosition));
            }
        }
        long opponent = NewCareer.clubId(o.league, (o.club + 1) % NewCareer.LEAGUES[o.league].clubs.length);
        assertFalse("Missing source clubs must not be populated with generated players",
                clubs.has(String.valueOf(opponent)));
    }

    @Test public void onlineUsesOriginalValuesNotEdits() throws Exception {
        NativeCareerRepository r = new NativeCareerRepository(doc(NewCareer.build(opts(0, 0))));
        int i = MatchDay.xiIndexes(r).get(3);
        double base = MatchDay.enginePlayer(r, i, true).ca;
        JSONObject p = r.player(i);
        NativeCareerRepository.applyCaPa(p, 900, 900);
        r.writePlayer(i, p);
        assertEquals(900, MatchDay.enginePlayer(r, i).ca, 0.001);
        assertEquals(base, MatchDay.enginePlayer(r, i, true).ca, 0.001);
        JSONObject t = r.player(i);
        t.getJSONObject(PlayerBase.KEY).put("ca", 400);
        assertFalse(PlayerBase.valid(t, r.cardAt(i)));
    }

    @Test public void matchStatsDoNotCountAsPlayerEdit() throws Exception {
        SaveFileCodec.SaveDocument d = doc(NewCareer.build(opts(1, 0)));
        MatchDay.playNextRound(new NativeCareerRepository(d), null, null);
        assertFalse(SaveIntegrity.hasReason(d.getData(), SaveIntegrity.PLAYER));
        assertTrue(SaveIntegrity.hasReason(d.getData(), SaveIntegrity.MATCH));
    }

    @Test public void editedSaveWithoutBaseIsBlockedOnline() throws Exception {
        JSONObject raw = NewCareer.build(opts(2, 0));
        JSONArray rows = raw.getJSONObject("tables").getJSONObject("gameplayers").getJSONArray("rows");
        for (int k = 0; k < rows.length(); k++) {
            JSONObject pj = new JSONObject(rows.getJSONArray(k).getString(2));
            pj.remove(PlayerBase.KEY);
            rows.getJSONArray(k).put(2, pj.toString());
        }
        assertEquals(NewCareer.SQUAD_SIZE, new NativeCareerRepository(doc(raw)).stampOnlineBases());
        NativeCareerRepository edited = new NativeCareerRepository(doc(raw));
        JSONObject p = edited.player(0);
        p.put("_overall", 99);
        edited.writePlayer(0, p);
        assertEquals(0, edited.stampOnlineBases());
        try {
            LocalMatch.teamPayload(edited, "X", 1, "", null, true);
            fail("save yang diedit tanpa nilai asli harus ditolak");
        } catch (IllegalStateException expected) { }
    }
}
