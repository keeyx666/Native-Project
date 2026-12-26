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
    @Test public void matchesCanonicalServerLiveEngineGoldenVector() {
        List<MatchEngine.Player> home = team("h:", 120, 0, 11);
        List<MatchEngine.Player> away = team("a:", 110, 0, 11);
        String[] benchGroups = {"GK","DF","DF","DF","MF","MF","MF","MF","FW","FW","FW","FW"};
        List<MatchEngine.Player> homeBench = new ArrayList<>(), awayBench = new ArrayList<>();
        for (int i = 0; i < benchGroups.length; i++) {
            homeBench.add(new MatchEngine.Player("h:b" + i, benchGroups[i], 120));
            awayBench.add(new MatchEngine.Player("a:b" + i, benchGroups[i], 110));
        }
        Tactics homeTactics = new Tactics("4-3-3", "Seimbang", 0);
        Tactics awayTactics = new Tactics("5-3-2", "Bertahan", 0);
        List<LiveEngine.Event> events = new ArrayList<>();
        events.add(LiveEngine.Event.tactic(8, 0, "4-4-2", "Menyerang"));
        events.add(LiveEngine.Event.sub(30, 1, "a:p8",
                new MatchEngine.Player("a:b8", "FW", 110)));
        events.add(LiveEngine.Event.tactic(55, 0, "3-5-2", "Bertahan"));
        events.add(LiveEngine.Event.tactic(70, 1, "4-2-3-1", "Serang balik"));

        long seed = LocalMatch.seedOf(123456789L, 987654321L);
        MatchEngine.Result result = LiveEngine.play(
                home, homeBench, homeTactics, away, awayBench, awayTactics,
                seed, events, 90);

        assertEquals(2, result.home);
        assertEquals(1, result.away);
        assertEquals(3, result.goals.size());
        assertEquals(1, result.goals.get(0).side);
        assertEquals(31, result.goals.get(0).minute);
        assertEquals("a:p6", result.goals.get(0).scorer);
        assertNull(result.goals.get(0).assist);
        assertEquals(0, result.goals.get(1).side);
        assertEquals(40, result.goals.get(1).minute);
        assertEquals("h:p1", result.goals.get(1).scorer);
        assertEquals("h:p6", result.goals.get(1).assist);
        assertEquals(0, result.goals.get(2).side);
        assertEquals(79, result.goals.get(2).minute);
        assertEquals("h:p8", result.goals.get(2).scorer);
        assertEquals("h:p7", result.goals.get(2).assist);
    }

}
