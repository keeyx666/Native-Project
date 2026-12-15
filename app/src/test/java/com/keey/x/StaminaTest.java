package com.keey.x;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class StaminaTest {
    static List<MatchEngine.Player> team(String p, double ca) {
        List<MatchEngine.Player> l = new ArrayList<>();
        String[] g = {"GK","DF","DF","DF","DF","MF","MF","MF","FW","FW","FW"};
        for (int i = 0; i < 11; i++) l.add(new MatchEngine.Player(p + i, g[i], ca));
        return l;
    }

    static List<MatchEngine.Player> bench() {
        List<MatchEngine.Player> b = new ArrayList<>();
        b.add(new MatchEngine.Player("b1", "DF", 125));
        b.add(new MatchEngine.Player("b2", "MF", 128));
        b.add(new MatchEngine.Player("b3", "FW", 126));
        return b;
    }

    @Test public void noPlanEqualsAuto() {
        assertEquals(1.0, Stamina.fitness(team("a", 130), bench(), new ArrayList<>(), 1.0), 1e-9);
    }

    @Test public void earlySubBeatsLateSub() {
        List<MatchEngine.Player> xi = team("a", 130), b = bench();
        List<Stamina.Sub> early = new ArrayList<>(), late = new ArrayList<>(), one = new ArrayList<>();
        // tiga pergantian lebih awal dari rencana otomatis (65/75/85) harus lebih bugar
        early.add(new Stamina.Sub(46, "a5", b.get(1)));
        early.add(new Stamina.Sub(55, "a8", b.get(2)));
        early.add(new Stamina.Sub(65, "a1", b.get(0)));
        // tiga pergantian di menit 89 harus lebih buruk dari rencana otomatis
        late.add(new Stamina.Sub(89, "a5", b.get(1)));
        late.add(new Stamina.Sub(89, "a8", b.get(2)));
        late.add(new Stamina.Sub(89, "a1", b.get(0)));
        one.add(new Stamina.Sub(46, "a5", b.get(1)));
        assertTrue(Stamina.fitness(xi, b, early, 1.0) > 1.0);
        assertTrue(Stamina.fitness(xi, b, late, 1.0) < 1.0);
        // satu pergantian dini tetap lebih baik daripada satu pergantian terlambat
        List<Stamina.Sub> oneLate = new ArrayList<>();
        oneLate.add(new Stamina.Sub(89, "a5", b.get(1)));
        assertTrue(Stamina.fitness(xi, b, one, 1.0) > Stamina.fitness(xi, b, oneLate, 1.0));
    }

    @Test public void scorerNeverSubbedOffBeforeGoal() {
        List<MatchEngine.Player> xi = team("a", 130), b = bench();
        List<Stamina.Sub> plan = new ArrayList<>();
        plan.add(new Stamina.Sub(46, "a8", b.get(2)));
        Tactics t = new Tactics("4-3-3", "Seimbang", 0).withPlan(1.0, plan);
        for (int i = 0; i < 500; i++) {
            MatchEngine.Result r = MatchEngine.play(xi, team("z", 120), MatchEngine.seed(5, i, 1, 2), t, null);
            for (MatchEngine.Goal g : r.goals)
                if (g.side == 0 && "a8".equals(g.scorer)) assertTrue(g.minute < 46);
        }
    }

    @Test public void simShowsSubstitution() {
        List<MatchEngine.Player> xi = team("a", 130), b = bench();
        List<Stamina.Sub> plan = new ArrayList<>();
        plan.add(new Stamina.Sub(60, "a5", b.get(1)));
        MatchEngine.Result r = MatchEngine.play(xi, team("z", 120), 99L);
        LiveMatchSim sim = new LiveMatchSim(xi, team("z", 120), r, new java.util.HashMap<>(), null, null, plan, null);
        boolean saw = false;
        while (!sim.finished()) { sim.step(); if (sim.event != null && sim.event.startsWith("Pergantian")) saw = true; }
        assertTrue(saw);
        assertEquals(r.home, sim.homeGoals);
        assertEquals(r.away, sim.awayGoals);
    }
}
