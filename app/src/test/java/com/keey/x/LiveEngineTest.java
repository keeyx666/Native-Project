package com.keey.x;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class LiveEngineTest {
    static List<MatchEngine.Player> team(String p, double ca, int from, int to) {
        List<MatchEngine.Player> l = new ArrayList<>();
        String[] g = {"GK","DF","DF","DF","DF","MF","MF","MF","FW","FW","FW","MF","MF","MF","MF","MF"};
        for (int i = from; i < to; i++) l.add(new MatchEngine.Player(p + i, g[i], ca));
        return l;
    }

    @Test public void deterministicAndEventsOnlyAffectFuture() {
        List<LiveEngine.Event> none = new ArrayList<>(), ev = new ArrayList<>();
        ev.add(LiveEngine.Event.tactic(60, 0, "5-3-2", "Bertahan"));
        for (long s = 0; s < 200; s++) {
            MatchEngine.Result a = LiveEngine.play(team("h:", 120, 0, 11), null, null, team("a:", 120, 0, 11), null, null, s, none, 59);
            MatchEngine.Result b = LiveEngine.play(team("h:", 120, 0, 11), null, null, team("a:", 120, 0, 11), null, null, s, ev, 59);
            assertEquals(a.goals.size(), b.goals.size());
        }
    }

    @Test public void attackingBeatsDefendingOverManyMatches() {
        List<LiveEngine.Event> atk = new ArrayList<>(), def = new ArrayList<>();
        atk.add(LiveEngine.Event.tactic(1, 0, "4-3-3", "Menyerang"));
        def.add(LiveEngine.Event.tactic(1, 0, "5-3-2", "Bertahan"));
        int a = 0, d = 0;
        for (long s = 0; s < 1500; s++) {
            a += LiveEngine.play(team("h:", 120, 0, 11), null, null, team("a:", 120, 0, 11), null, null, s, atk, 90).home;
            d += LiveEngine.play(team("h:", 120, 0, 11), null, null, team("a:", 120, 0, 11), null, null, s, def, 90).home;
        }
        assertTrue(a > d);
    }

    @Test public void onlyBenchPlayersCanComeOnAndMaxFiveSubs() {
        List<MatchEngine.Player> bench = team("h:", 120, 11, 16);
        List<LiveEngine.Event> ev = new ArrayList<>();
        ev.add(LiveEngine.Event.sub(30, 0, "h:8", new MatchEngine.Player("h:99", "FW", 300)));
        assertEquals("h:8", LiveEngine.onField(team("h:", 120, 0, 11), bench, ev, 0, 90).get(8).key);
        ev.clear();
        for (int i = 0; i < 6; i++) ev.add(LiveEngine.Event.sub(30 + i, 0, "h:" + (5 + i), bench.get(Math.min(i, 4))));
        assertEquals(11, LiveEngine.onField(team("h:", 120, 0, 11), bench, ev, 0, 90).size());
    }
}
