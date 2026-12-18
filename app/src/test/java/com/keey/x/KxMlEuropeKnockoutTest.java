package com.keey.x;

import static org.junit.Assert.*;

import org.json.JSONObject;
import org.junit.Test;

public class KxMlEuropeKnockoutTest {
    private static SeasonData.Tie tie(String json) throws Exception {
        return SeasonData.parseTie("qf", new JSONObject(json));
    }

    @Test public void aggregateSumsPlayedLegsPerTeam() throws Exception {
        SeasonData.Tie t = tie("{\"a\":174,\"b\":247,\"legs\":["
                + "{\"home\":174,\"away\":247,\"hg\":1,\"ag\":0},"
                + "{\"home\":247,\"away\":174,\"hg\":2,\"ag\":2}],\"winner\":174}");
        assertEquals(3, t.aggregate(174));
        assertEquals(2, t.aggregate(247));
        assertEquals(174, t.winner);
        assertTrue(t.anyPlayed());
    }

    @Test public void unplayedLegsAreNotCountedAndWinnerStaysUnset() throws Exception {
        SeasonData.Tie t = tie("{\"a\":2187,\"b\":108,\"legs\":["
                + "{\"home\":2187,\"away\":108,\"hg\":null,\"ag\":null},"
                + "{\"home\":108,\"away\":2187,\"hg\":null,\"ag\":null}],\"winner\":null}");
        assertFalse(t.anyPlayed());
        assertEquals(0, t.aggregate(108));
        assertEquals(-1, t.winner);
    }

    @Test public void extraTimeAndPenaltiesAreKeptAsStored() throws Exception {
        SeasonData.Tie t = tie("{\"a\":1,\"b\":2,\"legs\":[],\"et\":[1,0],\"pens\":[4,3],\"winner\":1}");
        assertEquals("1-0", t.extraTime);
        assertEquals("4-3", t.penalties);
    }

    @Test public void stageNamesAreLocalized() {
        assertEquals("16 besar", SeasonData.koStageName("r16"));
        assertEquals("Semifinal", SeasonData.koStageName("sf"));
        assertEquals("Final", SeasonData.koStageName("f"));
    }
}
