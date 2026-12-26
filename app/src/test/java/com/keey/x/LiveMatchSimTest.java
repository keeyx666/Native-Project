package com.keey.x;

import org.junit.Test;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import static org.junit.Assert.*;

public class LiveMatchSimTest {
    static List<MatchEngine.Player> team(String p, double ca) {
        List<MatchEngine.Player> l = new ArrayList<>();
        String[] g = {"GK","DF","DF","DF","DF","MF","MF","MF","FW","FW","FW"};
        for (int i = 0; i < 11; i++) l.add(new MatchEngine.Player(p + i, g[i], ca));
        return l;
    }

    @Test public void finalScoreMatchesEngineForManySeeds() {
        for (int s = 0; s < 300; s++) {
            List<MatchEngine.Player> h = team("h", 160 + s % 40), a = team("a", 140);
            MatchEngine.Result r = MatchEngine.play(h, a, MatchEngine.seed(9, s, 1, 2));
            LiveMatchSim sim = new LiveMatchSim(h, a, r, new HashMap<>());
            int guard = 0;
            while (!sim.finished() && guard++ < 10000) {
                sim.step();
                for (int i = 0; i < LiveMatchSim.N; i++) assertTrue(sim.x[i] >= 0 && sim.x[i] <= 1 && sim.y[i] >= 0 && sim.y[i] <= 1);
            }
            assertTrue(sim.finished());
            assertEquals("seed " + s, r.home, sim.homeGoals);
            assertEquals("seed " + s, r.away, sim.awayGoals);
        }
    }

    @Test public void playerNamesUseNormalCaseInMatchPresentation() {
        List<MatchEngine.Player> home = team("h", 150);
        List<MatchEngine.Player> away = team("a", 150);
        MatchEngine.Result result = MatchEngine.play(home, away, 42L);
        HashMap<String, String> names = new HashMap<>();
        names.put("h0", "LIONEL MESSI");
        names.put("h1", "Joško Gvardiol");
        names.put("h2", "A. HUGHES");
        LiveMatchSim sim = new LiveMatchSim(home, away, result, names);

        assertEquals("Lionel Messi", sim.nameOf(0));
        assertEquals("Joško Gvardiol", sim.nameOf(1));
        assertEquals("A. Hughes", sim.nameOf(2));
        assertEquals("Messi", LiveMatchSim.shortName(sim.nameOf(0)));
        assertEquals("Hughes", LiveMatchSim.shortName("A. HUGHES"));
    }

    @Test public void sameSeedSameMovement() {
        MatchEngine.Result r = MatchEngine.play(team("h", 150), team("a", 150), 42L);
        LiveMatchSim a = new LiveMatchSim(team("h", 150), team("a", 150), r, new HashMap<>());
        LiveMatchSim b = new LiveMatchSim(team("h", 150), team("a", 150), r, new HashMap<>());
        for (int t = 0; t < 2000; t++) { a.step(); b.step(); }
        assertEquals(a.bx, b.bx, 0f);
        assertEquals(a.x[7], b.x[7], 0f);
    }
}
