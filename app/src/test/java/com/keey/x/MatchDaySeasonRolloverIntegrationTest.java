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

/** End-to-end season rollover tests using a complete minimal career/world fixture. */
public class MatchDaySeasonRolloverIntegrationTest {
    private JSONObject sampleMatchStats() throws Exception {
        return MatchStatsSnapshot.create("season-1:comp-113:round-1:5-6",
                MatchStatsSnapshot.MODE_ENGINE_SIM, MatchEngine.MODEL,
                5, 6, 1766332800000L, 2, 0,
                new JSONObject().put("xg_home", 1.25).put("xg_away", 0.35),
                new JSONObject().put("5:c1001", new JSONObject().put("goals", 1)
                        .put("display_name", "Historical Striker")),
                new JSONObject().put("team_stats", MatchStatsSnapshot.UNAVAILABLE)
                        .put("player_stats", MatchStatsSnapshot.MODEL_ESTIMATE)
                        .put("xg", MatchStatsSnapshot.MODEL_ESTIMATE));
    }

    private SaveFileCodec.SaveDocument fixture() throws Exception {
        JSONObject world = new JSONObject()
                .put("competition", 113)
                .put("season", 1)
                .put("cal", new JSONObject().put("date", "2026-07-01"))
                .put("clubs", new JSONObject()
                        .put("5", new JSONObject().put("name", "Club Five"))
                        .put("6", new JSONObject().put("name", "Club Six")))
                .put("players", new JSONObject()
                        .put("77", new JSONObject().put("id", "77").put("name", "World Player")
                                .put("club", 5).put("age", 24)));
        JSONObject finance = new JSONObject()
                .put("budget", 100.0)
                .put("start", 100.0)
                .put("ledger", new JSONArray());

        JSONArray schedule = new JSONArray()
                .put(new JSONObject().put("fixture", 1).put("match_list", new JSONArray()
                        .put(new JSONObject().put("home_team_id", 5).put("away_team_id", 6))))
                .put(new JSONObject().put("fixture", 2).put("match_list", new JSONArray()
                        .put(new JSONObject().put("home_team_id", 6).put("away_team_id", 5))));
        JSONObject played = new JSONObject()
                .put("1", new JSONObject().put("matches", new JSONArray()
                        .put(new JSONObject().put("home_team_id", 5).put("away_team_id", 6)
                                .put("home_goals", 2).put("away_goals", 0)))
                        .put("match_stats_v1", sampleMatchStats()))
                .put("2", new JSONObject().put("matches", new JSONArray()
                        .put(new JSONObject().put("home_team_id", 6).put("away_team_id", 5)
                                .put("home_goals", 1).put("away_goals", 1))));
        JSONObject state = new JSONObject()
                .put("season", 1).put("competition", 113).put("fixture", 3)
                .put("completed", true).put("schedule_v2", schedule).put("played", played)
                .put("members", new JSONObject().put("113", new JSONArray().put(5).put(6)));

        JSONArray rows = new JSONArray().put(new JSONArray().put(1001L).put(1)
                .put(new JSONObject().put("_iml_years", 0)
                        .put("games", 7).put("goal", 4).put("assist", 3).toString()));
        JSONObject meta = new JSONObject()
                .put("iml_world_v1", world.toString())
                .put("iml_finance_v1", finance.toString())
                .put("my_league_state_v1", state.toString());
        JSONObject root = new JSONObject()
                .put("format", "73ml-save").put("schema", 1)
                .put("summary", new JSONObject().put("season", 1).put("team", 5)
                        .put("comp", 113).put("team_name", "Club Five")
                        .put("date", "2026-07-01").put("rounds", 2))
                .put("meta", meta)
                .put("tables", new JSONObject()
                        .put("gameplayers", new JSONObject()
                                .put("cols", new JSONArray().put("id").put("serial").put("json"))
                                .put("rows", rows))
                        .put("squads", new JSONObject()
                                .put("cols", new JSONArray().put("id").put("json"))
                                .put("rows", new JSONArray())));
        return SaveFileCodec.read(new ByteArrayInputStream(root.toString().getBytes(StandardCharsets.UTF_8)));
    }

    @Test public void modelEstimatedGoalSnapshotCapturesNamesAtMatchTime() throws Exception {
        java.util.List<MatchEngine.Goal> goals = java.util.Collections.singletonList(
                new MatchEngine.Goal(0, 12, "c1001", "n2002"));
        MatchEngine.Result result = new MatchEngine.Result(1, 0, 0.7, 0.1, goals, 77L);
        java.util.Map<String, String> names = new java.util.HashMap<>();
        names.put("c1001", "Club Striker");
        names.put("n2002", "World Assist");
        JSONObject snapshot = MatchDay.snapshotForResult(1, 113, 1, 5, 6,
                result, false, null, names, 1766332800000L);
        JSONObject players = MatchStatsSnapshot.parse(snapshot).getJSONObject("player_stats");
        assertEquals("Club Striker", players.getJSONObject("5:c1001").getString("display_name"));
        assertEquals("World Assist", players.getJSONObject("5:n2002").getString("display_name"));
        assertEquals(MatchStatsSnapshot.MODEL_ESTIMATE,
                snapshot.getJSONObject("provenance").getString("player_stats"));
    }

    @Test public void actualCareerStatsCountSubstituteByStablePlayerId() throws Exception {
        NativeCareerRepository repo = new NativeCareerRepository(fixture());
        JSONObject players = new JSONObject()
                .put("5:c1001", new JSONObject().put("minutes_played", 24)
                        .put("goals", 1).put("assists", 1).put("display_name", "Substitute"));
        JSONObject liveStats = new JSONObject()
                .put("player_stats", players)
                .put("provenance", new JSONObject()
                        .put("player_stats", MatchStatsSnapshot.ACTUAL));

        assertEquals(1, MatchDay.applyActualPlayerCareerStats(repo, 5, liveStats));
        JSONObject career = repo.player(0);
        // Existing career totals are cumulative; an actual appearance adds to them.
        assertEquals(8, career.getInt("games"));
        assertEquals(5, career.getInt("goal"));
        assertEquals(4, career.getInt("assist"));

        // Repeating the same persisted match is blocked by played[round] before this updater is called.
    }

    @Test public void emptyActualSnapshotDoesNotFallBackToSimulatedCareerCounts() throws Exception {
        JSONObject liveStats = new JSONObject()
                .put("player_stats", new JSONObject())
                .put("provenance", new JSONObject()
                        .put("player_stats", MatchStatsSnapshot.ACTUAL));
        assertTrue(MatchDay.hasActualPlayerStats(liveStats));
        assertEquals(0, MatchDay.applyActualPlayerCareerStats(
                new NativeCareerRepository(fixture()), 5, liveStats));
    }

    @Test public void modelEstimatedStatsDoNotReplaceActualCareerUpdater() throws Exception {
        NativeCareerRepository repo = new NativeCareerRepository(fixture());
        JSONObject liveStats = new JSONObject()
                .put("player_stats", new JSONObject().put("5:c1001",
                        new JSONObject().put("minutes_played", 90).put("goals", 2)))
                .put("provenance", new JSONObject()
                        .put("player_stats", MatchStatsSnapshot.MODEL_ESTIMATE));
        assertEquals(0, MatchDay.applyActualPlayerCareerStats(repo, 5, liveStats));
        // Model estimates must not alter the existing cumulative actual totals.
        JSONObject unchangedCareer = repo.player(0);
        assertEquals(7, unchangedCareer.getInt("games"));
        assertEquals(4, unchangedCareer.getInt("goal"));
        assertEquals(3, unchangedCareer.getInt("assist"));
    }

    @Test public void completedSeasonRollsOverArchivesAndAdvancesBothPlayerStores() throws Exception {
        NativeCareerRepository repo = new NativeCareerRepository(fixture());

        try {
            assertEquals(1, MatchDay.rolloverCompletedSeason(repo));
        } catch (IllegalStateException failure) {
            throw new AssertionError("Rollover ditolak: " + failure.getMessage(), failure);
        }

        JSONObject summary = repo.summary();
        JSONObject state = repo.metaObject("my_league_state_v1");
        JSONObject world = repo.metaObject("iml_world_v1");
        JSONObject archive = repo.metaObject("my_league_history_1");
        JSONObject progress = repo.metaObject("my_league_age_progression_v1");

        assertEquals(2, summary.getInt("season"));
        assertEquals("2027-07-01", summary.getString("date"));
        assertEquals(2, state.getInt("season"));
        assertFalse(state.getBoolean("completed"));
        assertEquals(2, state.getJSONArray("schedule_v2").length());
        assertEquals(0, state.getJSONObject("played").length());
        assertTrue(archive.getBoolean("archived"));
        assertEquals(1, archive.getInt("season"));
        JSONObject archivedMatchStats = archive.getJSONObject("played").getJSONObject("1")
                .getJSONObject("match_stats_v1");
        assertEquals("season-1:comp-113:round-1:5-6",
                MatchStatsSnapshot.parse(archivedMatchStats).getString("match_id"));
        assertEquals(1.25, archivedMatchStats.getJSONObject("team_stats").getDouble("xg_home"), 0.0);
        assertEquals("Historical Striker", archivedMatchStats.getJSONObject("player_stats")
                .getJSONObject("5:c1001").getString("display_name"));
        assertEquals(25, world.getJSONObject("players").getJSONObject("77").getInt("age"));
        assertEquals(2, world.getInt("season"));
        assertEquals("2027-07-01", world.getJSONObject("cal").getString("date"));
        JSONObject careerAfterRollover = repo.player(0);
        assertEquals(1, careerAfterRollover.getInt("_iml_years"));
        assertEquals(7, careerAfterRollover.getInt("games"));
        assertEquals(4, careerAfterRollover.getInt("goal"));
        assertEquals(3, careerAfterRollover.getInt("assist"));
        assertEquals(2, progress.getInt("last_season"));
        assertEquals(2, progress.getInt("world_last_season"));

        // Repeating a completed rollover is safe and cannot age either store twice.
        assertEquals(0, MatchDay.rolloverCompletedSeason(repo));
        assertEquals(25, repo.metaObject("iml_world_v1")
                .getJSONObject("players").getJSONObject("77").getInt("age"));
        JSONObject careerAfterRetry = repo.player(0);
        assertEquals(1, careerAfterRetry.getInt("_iml_years"));
        assertEquals(7, careerAfterRetry.getInt("games"));
        assertEquals(4, careerAfterRetry.getInt("goal"));
        assertEquals(3, careerAfterRetry.getInt("assist"));

        // Season 2 appearances add to the same career totals; rollover never resets them.
        JSONObject nextSeasonStats = new JSONObject()
                .put("player_stats", new JSONObject().put("5:c1001",
                        new JSONObject().put("minutes_played", 30)
                                .put("goals", 1).put("assists", 1)))
                .put("provenance", new JSONObject()
                        .put("player_stats", MatchStatsSnapshot.ACTUAL));
        assertEquals(1, MatchDay.applyActualPlayerCareerStats(repo, 5, nextSeasonStats));
        JSONObject careerAfterSecondSeasonMatch = repo.player(0);
        assertEquals(8, careerAfterSecondSeasonMatch.getInt("games"));
        assertEquals(5, careerAfterSecondSeasonMatch.getInt("goal"));
        assertEquals(4, careerAfterSecondSeasonMatch.getInt("assist"));
    }

    @Test public void rejectsFractionalWorldAgeBeforeChangingSeason() throws Exception {
        NativeCareerRepository repo = new NativeCareerRepository(fixture());
        JSONObject world = repo.metaObject("iml_world_v1");
        world.getJSONObject("players").getJSONObject("77").put("age", 24.5);
        repo.putMeta("iml_world_v1", world);

        org.junit.Assert.assertThrows(IllegalStateException.class,
                () -> MatchDay.rolloverCompletedSeason(repo));
        assertNull(repo.metaObject("my_league_history_1"));
        assertEquals(1, repo.summary().getInt("season"));
        assertEquals(24.5, repo.metaObject("iml_world_v1")
                .getJSONObject("players").getJSONObject("77").getDouble("age"), 0.0);
        assertEquals(0, new JSONObject(repo.player(0).toString()).getInt("_iml_years"));
    }

    @Test public void rejectsMismatchedSummaryAndStateSeasonBeforeMutation() throws Exception {
        NativeCareerRepository repo = new NativeCareerRepository(fixture());
        JSONObject state = repo.metaObject("my_league_state_v1");
        state.put("season", 2);
        repo.putMeta("my_league_state_v1", state);

        org.junit.Assert.assertThrows(IllegalStateException.class,
                () -> MatchDay.rolloverCompletedSeason(repo));
        assertNull(repo.metaObject("my_league_history_1"));
        assertEquals(1, repo.summary().getInt("season"));
        assertEquals(24, repo.metaObject("iml_world_v1")
                .getJSONObject("players").getJSONObject("77").getInt("age"));
    }

    @Test public void resumesAfterWorldAgeAndCalendarSavedButWorldMarkerDidNot() throws Exception {
        NativeCareerRepository repo = new NativeCareerRepository(fixture());
        assertEquals(1, repo.advancePlayerAgesForSeason(2));

        JSONObject world = repo.metaObject("iml_world_v1");
        world.getJSONObject("players").getJSONObject("77").put("age", 25);
        world.put("season", 2);
        world.getJSONObject("cal").put("date", "2027-07-01");
        repo.putMeta("iml_world_v1", world);

        JSONObject progress = repo.metaObject("my_league_age_progression_v1");
        assertEquals(2, progress.getInt("last_season"));
        // Simulasikan crash setelah data dunia tersimpan tetapi sebelum marker dunia.
        progress.put("world_last_season", 1);
        repo.putMeta("my_league_age_progression_v1", progress);

        assertEquals(0, MatchDay.rolloverCompletedSeason(repo));
        JSONObject savedWorld = repo.metaObject("iml_world_v1");
        JSONObject savedProgress = repo.metaObject("my_league_age_progression_v1");
        assertEquals(25, savedWorld.getJSONObject("players").getJSONObject("77").getInt("age"));
        assertEquals(2, savedWorld.getInt("season"));
        assertEquals("2027-07-01", savedWorld.getJSONObject("cal").getString("date"));
        assertEquals(2, savedProgress.getInt("last_season"));
        assertEquals(2, savedProgress.getInt("world_last_season"));
        assertEquals(2, repo.summary().getInt("season"));
        assertTrue(repo.metaObject("my_league_history_1").getBoolean("archived"));
        assertEquals(1, new JSONObject(repo.player(0).toString()).getInt("_iml_years"));
    }

    @Test public void resumesAfterCareerAgesAdvancedButWorldAgesDidNot() throws Exception {
        NativeCareerRepository repo = new NativeCareerRepository(fixture());

        assertEquals(1, repo.advancePlayerAgesForSeason(2));
        JSONObject interrupted = repo.metaObject("my_league_age_progression_v1");
        interrupted.put("world_last_season", 1);
        repo.putMeta("my_league_age_progression_v1", interrupted);
        assertEquals(1, new JSONObject(repo.player(0).toString()).getInt("_iml_years"));
        assertEquals(24, repo.metaObject("iml_world_v1")
                .getJSONObject("players").getJSONObject("77").getInt("age"));

        try {
            assertEquals(0, MatchDay.rolloverCompletedSeason(repo));
        } catch (IllegalStateException failure) {
            throw new AssertionError("Pemulihan rollover ditolak: " + failure.getMessage(), failure);
        }

        JSONObject world = repo.metaObject("iml_world_v1");
        JSONObject progress = repo.metaObject("my_league_age_progression_v1");
        assertEquals(1, new JSONObject(repo.player(0).toString()).getInt("_iml_years"));
        assertEquals(25, world.getJSONObject("players").getJSONObject("77").getInt("age"));
        assertEquals(2, world.getInt("season"));
        assertEquals(2, progress.getInt("last_season"));
        assertEquals(2, progress.getInt("world_last_season"));
        assertEquals(2, repo.summary().getInt("season"));
        assertTrue(repo.metaObject("my_league_history_1").getBoolean("archived"));
    }
}
