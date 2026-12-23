package com.keey.x;

import org.junit.Test;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import static org.junit.Assert.*;

public class MatchWorldFrameTest {
    private static List<MatchEngine.Player> team(String prefix, double ca) {
        List<MatchEngine.Player> players = new ArrayList<>();
        String[] groups = {"GK","DF","DF","DF","DF","MF","MF","MF","FW","FW","FW"};
        for (int i = 0; i < 11; i++) players.add(new MatchEngine.Player(prefix + i, groups[i], ca));
        return players;
    }
    private static LiveMatchSim simulation(long seed) {
        List<MatchEngine.Player> home = team("h", 150), away = team("a", 145);
        return new LiveMatchSim(home, away, MatchEngine.play(home, away, seed), new HashMap<>());
    }

    @Test public void capturesTwentyTwoAiPlayersAndBallInPitchMetres() {
        LiveMatchSim sim = simulation(42L);
        MatchWorldFrame target = new MatchWorldFrame();
        assertSame(target, target.capture(sim, 0.5f));
        assertEquals(22, target.playerX.length);
        assertTrue(target.playerX[0] >= 0f && target.playerX[0] <= PlayMatch.LEN);
        assertTrue(target.playerZ[21] >= 0f && target.playerZ[21] <= PlayMatch.WID);
        assertEquals(sim.bx * PlayMatch.LEN, target.ballX, 0.0001f);
        assertEquals(sim.by * PlayMatch.WID, target.ballZ, 0.0001f);
        assertEquals(0f, target.ballY, 0f);
        assertTrue(target.ballInPlay);
        assertFalse(target.finished);
    }

    @Test public void interpolationClampsAlphaAndNaNFallsBackToPreviousPosition() {
        LiveMatchSim sim = simulation(43L);
        sim.step();
        MatchWorldFrame frame = new MatchWorldFrame();
        frame.capture(sim, Float.NaN);
        assertEquals(sim.px[0] * PlayMatch.LEN, frame.playerX[0], 0f);
        assertEquals(sim.py[0] * PlayMatch.WID, frame.playerZ[0], 0f);
        frame.capture(sim, 2f);
        assertEquals(sim.x[0] * PlayMatch.LEN, frame.playerX[0], 0f);
        assertEquals(sim.y[0] * PlayMatch.WID, frame.playerZ[0], 0f);
    }

    @Test public void keepersHaveExplicitRendererState() {
        LiveMatchSim sim = simulation(44L);
        MatchWorldFrame frame = new MatchWorldFrame().capture(sim, 1f);
        assertEquals(MatchWorldFrame.STATE_GOALKEEPER, frame.playerState[0]);
        assertEquals(MatchWorldFrame.STATE_GOALKEEPER, frame.playerState[11]);
        assertNotEquals(MatchWorldFrame.STATE_GOALKEEPER, frame.playerState[9]);
    }

    @Test public void skipMatchFinishesTheFullAiTimelineAndKeepsAuthoritativeScore() {
        LiveMatchSim sim = simulation(45L);
        MatchEngine.Result expected = MatchEngine.play(team("h", 150), team("a", 145), 45L);
        sim.finishNow();
        assertTrue(sim.finished());
        assertEquals(LiveMatchSim.TICKS, sim.tick);
        assertEquals(expected.home, sim.homeGoals);
        assertEquals(expected.away, sim.awayGoals);
    }
    @Test public void ballFlightArcIsExposedAsInterpolatedWorldHeight() {
        LiveMatchSim sim = simulation(46L);
        boolean airborne = false;
        for (int i = 0; i < 80 && !sim.finished(); i++) {
            sim.step();
            if (sim.ballHeight > 0f) { airborne = true; break; }
        }
        assertTrue("AI pass or shot should produce a deterministic airborne segment", airborne);
        MatchWorldFrame frame = new MatchWorldFrame().capture(sim, 1f);
        assertEquals(sim.ballHeight, frame.ballY, 0.0001f);
        assertTrue(frame.ballAirborne);
    }

}