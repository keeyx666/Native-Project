package com.keey.x;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class TacticsTest {
    static List<MatchEngine.Player> team(String p, double ca) {
        List<MatchEngine.Player> l = new ArrayList<>();
        String[] g = {"GK","DF","DF","DF","DF","MF","MF","MF","FW","FW","FW"};
        for (int i = 0; i < 11; i++) l.add(new MatchEngine.Player(p + i, g[i], ca));
        return l;
    }

    @Test public void neutralTacticsKeepOldResults() {
        for (int i = 0; i < 100; i++) {
            long s = MatchEngine.seed(1, i, 1, 2);
            MatchEngine.Result a = MatchEngine.play(team("a", 150), team("b", 120), s);
            MatchEngine.Result b = MatchEngine.play(team("a", 150), team("b", 120), s, null, null);
            assertEquals(a.home, b.home);
            assertEquals(a.away, b.away);
        }
    }

    @Test public void attackingScoresMoreDefendingConcedesLess() {
        Tactics att = new Tactics("4-3-3", "Menyerang", 0), def = new Tactics("5-3-2", "Bertahan", 0);
        int ga = 0, gd = 0, ca = 0, cd = 0;
        for (int i = 0; i < 3000; i++) {
            long s = MatchEngine.seed(2, i, 1, 2);
            MatchEngine.Result a = MatchEngine.play(team("a", 130), team("b", 130), s, att, null);
            MatchEngine.Result d = MatchEngine.play(team("a", 130), team("b", 130), s, def, null);
            ga += a.home; ca += a.away; gd += d.home; cd += d.away;
        }
        assertTrue(ga > gd);
        assertTrue(cd < ca);
    }

    @Test public void coachBonusRange() {
        assertEquals(1.0, new Tactics("4-3-3", "Seimbang", 40).coachBonus(), 1e-9);
        assertEquals(1.04, new Tactics("4-3-3", "Seimbang", 90).coachBonus(), 1e-9);
    }

    @Test public void slotsAlwaysEleven() {
        for (String f : Tactics.FORMATIONS) assertEquals(11, Tactics.slots(f).length);
    }
}
