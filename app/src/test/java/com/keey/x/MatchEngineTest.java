package com.keey.x;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class MatchEngineTest {
    static List<MatchEngine.Player> team(String p, double ca) {
        List<MatchEngine.Player> l = new ArrayList<>();
        String[] g = {"GK","DF","DF","DF","DF","MF","MF","MF","FW","FW","FW"};
        for (int i = 0; i < 11; i++) l.add(new MatchEngine.Player(p + i, g[i], ca));
        return l;
    }

    @Test public void deterministic() {
        long s = MatchEngine.seed(9, 1, 108, 120);
        MatchEngine.Result a = MatchEngine.play(team("a", 150), team("b", 120), s);
        MatchEngine.Result b = MatchEngine.play(team("a", 150), team("b", 120), s);
        assertEquals(a.home, b.home); assertEquals(a.away, b.away);
        assertEquals(a.home + a.away, a.goals.size());
    }

    @Test public void nonFiniteCaProducesFiniteGoalAndAssistWeights() {
        MatchEngine.Player nan = new MatchEngine.Player("nan", "FW", Double.NaN);
        MatchEngine.Player positiveInfinity = new MatchEngine.Player("inf", "MF", Double.POSITIVE_INFINITY);
        MatchEngine.Player negativeInfinity = new MatchEngine.Player("ninf", "DF", Double.NEGATIVE_INFINITY);

        assertTrue(Double.isFinite(MatchEngine.playerWeight(nan, false)));
        assertTrue(Double.isFinite(MatchEngine.playerWeight(positiveInfinity, true)));
        assertTrue(Double.isFinite(MatchEngine.playerWeight(negativeInfinity, false)));
        assertEquals(MatchEngine.DEFAULT_STRENGTH,
                MatchEngine.strength(java.util.Collections.singletonList(nan)), 0.0);
    }

    @Test public void strongerTeamWinsMoreOften() {
        int w = 0, l = 0;
        for (int i = 0; i < 400; i++) {
            MatchEngine.Result r = MatchEngine.play(team("a", 170), team("b", 110), MatchEngine.seed(1, i, 1, 2));
            if (r.home > r.away) w++; else if (r.home < r.away) l++;
        }
        assertTrue("menang " + w + " kalah " + l, w > l * 3);
    }
}
