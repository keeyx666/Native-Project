package com.keey.x;

import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.*;

public class ClubSeasonStatsTest {
    private JSONObject snapshot(long home, long away, int hg, int ag, String provenance) throws Exception {
        return MatchStatsSnapshot.create("s1:" + home + "-" + away,
                MatchStatsSnapshot.MODE_PLAYED, "keeyx-play-v1", home, away,
                1766332800000L, hg, ag, new JSONObject(),
                new JSONObject(), new JSONObject().put("team_stats", provenance));
    }

    @Test public void aggregatesHomeAndAwayActualResultsForRequestedClub() throws Exception {
        JSONObject played = new JSONObject()
                .put("1", new JSONObject().put("match_stats_v1", snapshot(10, 11, 2, 0, MatchStatsSnapshot.ACTUAL)))
                .put("2", new JSONObject().put("match_stats_v1", snapshot(12, 10, 1, 1, MatchStatsSnapshot.ACTUAL)))
                .put("3", new JSONObject().put("match_stats_v1", snapshot(10, 13, 0, 3, MatchStatsSnapshot.ACTUAL)));
        ClubSeasonStats stats = ClubSeasonStats.from(new JSONObject().put("played", played), 4, 10);
        assertNotNull(stats);
        assertEquals(3, stats.matches);
        assertEquals(1, stats.wins);
        assertEquals(1, stats.draws);
        assertEquals(1, stats.losses);
        assertEquals(3, stats.goalsFor);
        assertEquals(4, stats.goalsAgainst);
        assertEquals(4, stats.points());
        assertEquals(-1, stats.goalDifference());
        assertEquals("M S K", stats.recentForm);
    }

    @Test public void excludesSimulatedMalformedAndUnrelatedSnapshots() throws Exception {
        JSONObject played = new JSONObject()
                .put("1", new JSONObject().put("match_stats_v1", snapshot(10, 11, 2, 0, MatchStatsSnapshot.MODEL_ESTIMATE)))
                .put("2", new JSONObject().put("match_stats_v1", snapshot(12, 13, 1, 0, MatchStatsSnapshot.ACTUAL)))
                .put("3", new JSONObject().put("match_stats_v1", new JSONObject().put("schema_version", 999)));
        assertNull(ClubSeasonStats.from(new JSONObject().put("played", played), 4, 10));
    }

    @Test public void recentFormUsesRoundOrderAndKeepsOnlyFiveActualResults() throws Exception {
        JSONObject played = new JSONObject()
                .put("8", new JSONObject().put("match_stats_v1", snapshot(10, 18, 1, 0, MatchStatsSnapshot.ACTUAL)))
                .put("2", new JSONObject().put("match_stats_v1", snapshot(10, 12, 0, 0, MatchStatsSnapshot.ACTUAL)))
                .put("6", new JSONObject().put("match_stats_v1", snapshot(10, 16, 0, 1, MatchStatsSnapshot.ACTUAL)))
                .put("1", new JSONObject().put("match_stats_v1", snapshot(10, 11, 2, 0, MatchStatsSnapshot.ACTUAL)))
                .put("5", new JSONObject().put("match_stats_v1", snapshot(10, 15, 1, 1, MatchStatsSnapshot.ACTUAL)))
                .put("7", new JSONObject().put("match_stats_v1", snapshot(10, 17, 0, 2, MatchStatsSnapshot.ACTUAL)))
                .put("3", new JSONObject().put("match_stats_v1", snapshot(10, 13, 3, 0, MatchStatsSnapshot.ACTUAL)));
        ClubSeasonStats stats = ClubSeasonStats.from(new JSONObject().put("played", played), 4, 10);
        assertNotNull(stats);
        assertEquals("M S K K M", stats.recentForm);
    }

    @Test public void rejectsMissingOrMismatchedArchiveIdentity() throws Exception {
        assertNull(ClubSeasonStats.from(new JSONObject().put("played", new JSONObject()), 0, 10));
        assertNull(ClubSeasonStats.from(new JSONObject().put("played", new JSONObject()), 4, 0));
        JSONObject archive = new JSONObject().put("season", 3).put("team", 10)
                .put("played", new JSONObject());
        assertNull(ClubSeasonStats.from(archive, 4, 10));
        archive.put("season", 4).put("team", 11);
        assertNull(ClubSeasonStats.from(archive, 4, 10));
    }
}
