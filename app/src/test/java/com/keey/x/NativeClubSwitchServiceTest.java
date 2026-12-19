package com.keey.x;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.*;

public class NativeClubSwitchServiceTest {
    private SaveFileCodec.SaveDocument fixture(boolean played) throws Exception {
        JSONObject clubs = new JSONObject()
                .put("10", new JSONObject().put("name", "Old FC").put("league", "League A")
                        .put("budget", 100).put("level", 1))
                .put("20", new JSONObject().put("name", "New FC").put("league", "League A")
                        .put("budget", 200).put("level", 2));
        JSONObject players = new JSONObject()
                .put("p1", new JSONObject().put("club", 10).put("name", "Player One"))
                .put("p2", new JSONObject().put("club", 20).put("name", "Player Two"));
        JSONArray schedule = new JSONArray().put(new JSONObject().put("fixture", 1)
                .put("match_list", new JSONArray()
                        .put(new JSONObject().put("home_team_id", 10).put("away_team_id", 20)
                                .put("home_goals", 0).put("away_goals", 0))));
        JSONObject state = new JSONObject().put("team_id", 10).put("competition_id", 1)
                .put("season", 1).put("fixture", 1).put("completed", false)
                .put("members", new JSONObject().put("1", new JSONArray().put(10).put(20)))
                .put("played", played ? new JSONObject().put("1", new JSONObject()
                        .put("matches", new JSONArray().put(new JSONObject()
                                .put("home_team_id", 10).put("away_team_id", 20)
                                .put("home_goals", 1).put("away_goals", 0)))) : new JSONObject())
                .put("schedule_v2", schedule);
        JSONObject meta = new JSONObject()
                .put("iml_world_v1", new JSONObject().put("competition", 1)
                        .put("clubs", clubs).put("players", players).toString())
                .put("my_league_state_v1", state.toString());
        JSONObject squad = new JSONObject().put("squad_data", new JSONObject())
                .put("base_team", new JSONArray().put(new JSONObject().put("base_team_id", 10)
                        .put("team_name", "Old FC").put("team_name_short", "OLD")));
        JSONObject root = new JSONObject().put("format", "73ml-save").put("schema", 6)
                .put("summary", new JSONObject().put("team", 10).put("comp", 1)
                        .put("team_name", "Old FC").put("league_name", "League A").put("finished", false))
                .put("meta", meta)
                .put("tables", new JSONObject()
                        .put("gameplayers", new JSONObject().put("cols", new JSONArray().put("id").put("serial").put("json")).put("rows", new JSONArray()))
                        .put("squads", new JSONObject().put("cols", new JSONArray().put("id").put("json"))
                                .put("rows", new JSONArray().put(new JSONArray().put(1).put(squad.toString())))));
        return SaveFileCodec.read(new ByteArrayInputStream(root.toString().getBytes(StandardCharsets.UTF_8)));
    }

    @Test public void sameLeagueSwitchSwapsRostersAndClubAssets() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture(false);
        NativeCareerRepository before = NativeCareerRepository.of(doc);
        NativeClubSwitchService.Result result = NativeClubSwitchService.switchClub(doc, 20, false);
        JSONObject meta = doc.getData().getJSONObject("meta");
        JSONObject world = new JSONObject(meta.getString("iml_world_v1"));
        assertEquals(20, doc.getData().getJSONObject("summary").getLong("team"));
        assertEquals(20, new JSONObject(meta.getString("my_league_state_v1")).getLong("team_id"));
        assertEquals(20, world.getJSONObject("players").getJSONObject("p1").getLong("club"));
        assertEquals(10, world.getJSONObject("players").getJSONObject("p2").getLong("club"));
        assertEquals(200, world.getJSONObject("clubs").getJSONObject("10").getInt("budget"));
        assertEquals(100, world.getJSONObject("clubs").getJSONObject("20").getInt("budget"));
        assertEquals(1, result.movedPlayers);
        assertEquals(1, result.receivedPlayers);
        assertFalse(result.crossCompetition);
        assertTrue(doc.isDirty());
        NativeCareerRepository after = NativeCareerRepository.of(doc);
        assertNotSame(before, after);
        assertEquals(20, after.summary().optLong("team"));
    }

    @Test public void crossCompetitionSwitchPromotesTargetWorldAndArchivesOldWorld() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture(false);
        JSONObject root = doc.getData();
        JSONObject meta = root.getJSONObject("meta");
        JSONObject oldState = new JSONObject(meta.getString("my_league_state_v1"));
        oldState.getJSONObject("members").put("2", new JSONArray().put(30).put(40));
        meta.put("my_league_state_v1", oldState.toString());
        JSONObject destination = new JSONObject()
                .put("competition", 2)
                .put("clubs", new JSONObject()
                        .put("30", new JSONObject().put("name", "Destination FC").put("league", "League B").put("budget", 300).put("level", 3))
                        .put("40", new JSONObject().put("name", "Other FC").put("league", "League B").put("budget", 400).put("level", 4)))
                .put("players", new JSONObject().put("p3", new JSONObject().put("club", 30).put("name", "Player Three")));
        meta.put("iml_world_lg_2", destination.toString());

        NativeClubSwitchService.Result result = NativeClubSwitchService.switchClub(doc, 30, false);
        JSONObject savedMeta = doc.getData().getJSONObject("meta");
        JSONObject promoted = new JSONObject(savedMeta.getString("iml_world_v1"));
        JSONObject archived = new JSONObject(savedMeta.getString("iml_world_lg_1"));
        assertEquals(2, promoted.getLong("competition"));
        assertEquals(1, archived.getLong("competition"));
        assertEquals(30, doc.getData().getJSONObject("summary").getLong("team"));
        assertEquals(2, new JSONObject(savedMeta.getString("my_league_state_v1")).getLong("competition_id"));
        assertEquals(30, promoted.getJSONObject("players").getJSONObject("p1").getLong("club"));
        assertEquals(10, archived.getJSONObject("players").getJSONObject("p3").getLong("club"));
        assertTrue(result.crossCompetition);
    }

    @Test public void archivedClubPickerResolvesCompetitionFromMetadataKey() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture(false);
        JSONObject meta = doc.getData().getJSONObject("meta");
        meta.put("iml_world_lg_22", new JSONObject().put("clubs", new JSONObject()
                .put("30", new JSONObject().put("name", "Archived Club").put("league", "Archive League")))
                .put("players", new JSONObject()).toString());

        NativeClubSwitchService.ClubOption found = null;
        for (NativeClubSwitchService.ClubOption option : NativeClubSwitchService.availableClubs(doc)) {
            if (option.id == 30) { found = option; break; }
        }
        assertNotNull(found);
        assertEquals(22, found.competition);
        assertEquals("Archive League", found.league);
    }

    @Test public void crossCompetitionArchivePreservesLegacyNewsDates() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture(false);
        JSONObject meta = doc.getData().getJSONObject("meta");
        JSONObject state = new JSONObject(meta.getString("my_league_state_v1"));
        state.put("played", new JSONObject().put("1", new JSONObject()
                .put("matches", new JSONArray().put(new JSONObject()
                        .put("home_team_id", 10).put("away_team_id", 20)
                        .put("home_goals", 2).put("away_goals", 1)))));
        meta.put("my_league_state_v1", state.toString());
        doc.getData().getJSONObject("summary").put("finished", true);

        JSONArray destinationSchedule = new JSONArray().put(new JSONObject().put("fixture", 1)
                .put("match_list", new JSONArray().put(new JSONObject()
                        .put("home_team_id", 30).put("away_team_id", 40)
                        .put("home_goals", 0).put("away_goals", 0))));
        JSONObject destination = new JSONObject().put("competition", 2)
                .put("clubs", new JSONObject()
                        .put("30", new JSONObject().put("name", "Destination FC").put("league", "League B").put("budget", 300))
                        .put("40", new JSONObject().put("name", "Other FC").put("league", "League B").put("budget", 400)))
                .put("players", new JSONObject().put("p3", new JSONObject().put("club", 30)));
        meta.put("iml_world_lg_2", destination.toString());

        JSONObject archivedDestination = new JSONObject().put("schedule_v2", destinationSchedule)
                .put("played", new JSONObject().put("1", new JSONObject()
                        .put("matches", new JSONArray().put(new JSONObject()
                                .put("home_team_id", 30).put("away_team_id", 40)
                                .put("home_goals", 1).put("away_goals", 0)))));
        JSONObject datedLeague = new JSONObject().put("played", new JSONObject().put("1",
                new JSONObject().put("date", "2026-12-01")));
        meta.put("iml_news_leagues_v1", new JSONObject().put("leagues", new JSONObject()
                .put("2", archivedDestination).put("99", datedLeague)).toString());

        NativeClubSwitchService.switchClub(doc, 30, false);
        JSONObject savedMeta = doc.getData().getJSONObject("meta");
        JSONObject news = new JSONObject(savedMeta.getString("iml_news_leagues_v1"));
        JSONObject archivedOld = news.getJSONObject("leagues").getJSONObject("1");
        assertEquals("2026-12-01", archivedOld.getJSONObject("played").getJSONObject("1").getString("date"));
    }

    @Test public void rejectsMidSeasonWithoutMutatingSave() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture(true);
        String before = doc.getData().toString();
        try {
            NativeClubSwitchService.switchClub(doc, 20, false);
            fail("Expected mid-season switch to be rejected");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains("awal musim"));
        }
        assertEquals(before, doc.getData().toString());
        assertFalse(doc.isDirty());
    }
}
