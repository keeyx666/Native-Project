package com.keey.x;

import org.junit.Test;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import static org.junit.Assert.*;

public class PlayMatchTest {
    static List<MatchEngine.Player> team(String p, double ca) {
        List<MatchEngine.Player> l = new ArrayList<>();
        String[] g = {"GK","DF","DF","DF","DF","MF","MF","MF","FW","FW","FW"};
        for (int i = 0; i < 11; i++) l.add(new MatchEngine.Player(p + i, g[i], ca));
        return l;
    }

    static PlayMatch run(double mine, double cpu, long seed) {
        PlayMatch m = new PlayMatch(team("c", mine), team("n", cpu), new HashMap<>(), seed);
        int guard = 0;
        while (!m.finished && guard++ < 40000) {
            m.step();
            assertFalse(Float.isNaN(m.bx) || Float.isNaN(m.by));
            assertTrue(m.bx > -3 && m.bx < PlayMatch.LEN + 3 && m.by > -3 && m.by < PlayMatch.WID + 3);
        }
        assertTrue(m.finished);
        assertEquals(m.score[0] + m.score[1], m.goals.size());
        return m;
    }

    @Test public void aiMatchesFinishWithSaneScores() {
        int total = 0, maxGoals = 0, s0 = 0, s1 = 0;
        for (int s = 0; s < 30; s++) {
            PlayMatch m = run(180, 150, s);
            total += m.score[0] + m.score[1];
            maxGoals = Math.max(maxGoals, m.score[0] + m.score[1]);
            s0 += m.score[0];
            s1 += m.score[1];
        }
        System.out.println("rata2 gol/laga=" + (total / 30.0) + " maks=" + maxGoals + " kuat=" + s0 + " lemah=" + s1);
        assertTrue("terlalu sedikit gol", total >= 15);
        assertTrue("terlalu banyak gol", maxGoals <= 14);
        assertTrue("tim kuat harus unggul", s0 > s1);
    }

    @Test public void resultMapsToHomeAway() {
        PlayMatch m = run(170, 140, 7);
        MatchEngine.Result asAway = m.toResult(false, 1);
        assertEquals(m.score[0], asAway.away);
        assertEquals(m.score[1], asAway.home);
    }
}
