package com.keey.x;

import org.junit.Test;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import static org.junit.Assert.*;

public class MatchWorldFrameTest {
    private static List<MatchEngine.Player> team(String prefix) {
        List<MatchEngine.Player> players = new ArrayList<>();
        String[] groups = {"GK","DF","DF","DF","DF","MF","MF","MF","FW","FW","FW"};
        for (int i = 0; i < 11; i++) players.add(new MatchEngine.Player(prefix + i, groups[i], 120));
        return players;
    }

    @Test public void capturesBothTeamsBallScoreAndControlUsingSameSnapshot() {
        PlayMatch game = new PlayMatch(team("h"), team("a"), new HashMap<>(), 42L);
        MatchWorldFrame target = new MatchWorldFrame();
        assertSame(target, target.capture(game, 0.5f));
        assertEquals(22, target.playerX.length);
        assertEquals(0, target.homeGoals);
        assertEquals(0, target.awayGoals);
        assertEquals(9, game.controlled);
        assertTrue(target.playerControlled[9]);
        assertEquals(game.bx, target.ballX, 0.0001f);
        assertEquals(game.by, target.ballZ, 0.0001f);
        assertTrue(target.ballInPlay);
        assertFalse(target.finished);
    }

    @Test public void interpolationIsBoundedAndNanAlphaUsesPreviousState() {
        PlayMatch game = new PlayMatch(team("h"), team("a"), new HashMap<>(), 43L);
        MatchWorldFrame frame = new MatchWorldFrame();
        frame.capture(game, Float.NaN);
        assertEquals(game.px[0], frame.playerX[0], 0f);
        assertEquals(game.py[0], frame.playerZ[0], 0f);
        frame.capture(game, 2f);
        assertEquals(game.x[0], frame.playerX[0], 0f);
        assertEquals(game.y[0], frame.playerZ[0], 0f);
    }

    @Test public void goalkeepersAreExplicitlyIdentifiedForRenderer() {
        PlayMatch game = new PlayMatch(team("h"), team("a"), new HashMap<>(), 44L);
        MatchWorldFrame frame = new MatchWorldFrame().capture(game, 1f);
        assertEquals(MatchWorldFrame.STATE_GOALKEEPER, frame.playerState[0]);
        assertEquals(MatchWorldFrame.STATE_GOALKEEPER, frame.playerState[11]);
        assertNotEquals(MatchWorldFrame.STATE_GOALKEEPER, frame.playerState[9]);
    }
}