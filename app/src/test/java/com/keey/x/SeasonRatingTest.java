package com.keey.x;

import static org.junit.Assert.*;

import java.util.List;
import org.json.JSONArray;
import org.junit.Test;

public class SeasonRatingTest {
    // scope, season, fixture, team_id, player, opponent, rating, minutes
    private static JSONArray rows(String json) throws Exception { return new JSONArray(json); }

    @Test public void averagesPerPlayerForSeasonAndScopeWithMinimumApps() throws Exception {
        JSONArray r = rows("[" +
                "[\"119:108\",7,1,196,\"n1\",108,8.0,90]," +
                "[\"119:108\",7,2,196,\"n1\",108,7.0,90]," +
                "[\"119:108\",7,1,195,\"n2\",108,9.0,90]," +      // hanya 1 laga
                "[\"119:108\",6,1,196,\"n1\",108,1.0,90]," +      // musim lain
                "[\"116:4219\",7,1,196,\"n1\",108,1.0,90]," +     // liga lain
                "[\"119:108\",7,3,196,\"n1\",108,6.0,0]" +        // tidak main
                "]");
        List<SeasonData.Rated> out = SeasonData.aggregateRatings(r, 7, "119:", 2);
        assertEquals(1, out.size());
        assertEquals("n1", out.get(0).key);
        assertEquals(2, out.get(0).apps);
        assertEquals(7.5, out.get(0).avg, 0.0001);
        assertEquals(196, out.get(0).team);
    }

    @Test public void sortedByAverageThenAppearances() throws Exception {
        JSONArray r = rows("[" +
                "[\"119:108\",7,1,1,\"n1\",2,7.0,90],[\"119:108\",7,2,1,\"n1\",2,7.0,90]," +
                "[\"119:108\",7,1,2,\"n2\",2,7.0,90],[\"119:108\",7,2,2,\"n2\",2,7.0,90],[\"119:108\",7,3,2,\"n2\",2,7.0,90]," +
                "[\"119:108\",7,1,3,\"n3\",2,8.0,90],[\"119:108\",7,2,3,\"n3\",2,8.0,90]]");
        List<SeasonData.Rated> out = SeasonData.aggregateRatings(r, 7, "119:", 2);
        assertEquals("n3", out.get(0).key);
        assertEquals("n2", out.get(1).key);
        assertEquals("n1", out.get(2).key);
    }

    @Test public void nullRowsGiveEmptyList() {
        assertTrue(SeasonData.aggregateRatings(null, 7, "119:", 1).isEmpty());
    }

    // scope, season, fixture, team_id, player, opponent, rating, minutes, started, goals, assists
    @Test public void playerSeasonSumsGoalsAssistsAndSkipsUnplayed() throws Exception {
        JSONArray r = rows("[" +
                "[\"119:108\",7,1,196,\"n1\",108,8.0,90,1,2,0]," +
                "[\"119:108\",7,2,196,\"n1\",108,7.0,60,1,0,1]," +
                "[\"119:108\",7,3,196,\"n1\",108,6.0,0,0,5,5]," +    // tidak main
                "[\"119:108\",6,1,196,\"n1\",108,9.0,90,1,9,9]," +   // musim lain
                "[\"116:4219\",7,1,196,\"n1\",108,9.0,90,1,9,9]," +  // liga lain
                "[\"119:108\",7,1,195,\"n2\",108,9.0,90,1,9,9]" +    // pemain lain
                "]");
        SeasonData.PlayerSeason p = SeasonData.aggregatePlayer(r, 7, "119:", "n1");
        assertEquals(2, p.apps);
        assertEquals(2, p.goals);
        assertEquals(1, p.assists);
        assertEquals(7.5, p.avg, 0.0001);
        assertEquals(0, SeasonData.aggregatePlayer(r, 7, "119:", "n9").apps);
    }
}
