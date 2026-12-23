package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class MatchBallPhysicsTest {
    @Test public void launchedBallFollowsGravityAndSettlesAfterBounce() {
        PlayMatch match = new PlayMatch(PlayMatchTest.team("h", 160),
                PlayMatchTest.team("a", 150), new java.util.HashMap<>(), 551L);
        MatchBallPhysics.launch(match, 16f, 0f, 6f);

        float initialHeight = match.ballHeight;
        for (int i = 0; i < 30; i++) MatchBallPhysics.advance(match);
        assertTrue("ball should rise after a lofted kick", match.ballHeight > initialHeight + 0.8f);
        assertTrue("gravity should reduce upward velocity", match.ballVz < 6f);

        for (int i = 0; i < 240; i++) MatchBallPhysics.advance(match);
        assertTrue(Float.isFinite(match.ballHeight));
        assertTrue(Float.isFinite(match.ballVz));
        assertTrue(match.ballHeight >= MatchBallPhysics.BALL_RADIUS);
    }

    @Test public void identicalLaunchesProduceIdenticalFlightSamples() {
        PlayMatch first = new PlayMatch(PlayMatchTest.team("h", 160),
                PlayMatchTest.team("a", 150), new java.util.HashMap<>(), 552L);
        PlayMatch second = new PlayMatch(PlayMatchTest.team("h", 160),
                PlayMatchTest.team("a", 150), new java.util.HashMap<>(), 552L);
        MatchBallPhysics.launch(first, 18f, -3f, 4.5f);
        MatchBallPhysics.launch(second, 18f, -3f, 4.5f);

        for (int i = 0; i < 180; i++) {
            MatchBallPhysics.advance(first);
            MatchBallPhysics.advance(second);
            assertEquals(first.ballHeight, second.ballHeight, 0f);
            assertEquals(first.ballVz, second.ballVz, 0f);
            assertEquals(first.bx, second.bx, 0f);
            assertEquals(first.by, second.by, 0f);
        }
    }

    @Test public void launchRejectsNullStateAndSanitizesNonFiniteVelocity() {
        try {
            MatchBallPhysics.launch(null, 1f, 0f, 1f);
            fail("Expected a null match to be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("Match state"));
        }

        PlayMatch match = new PlayMatch(PlayMatchTest.team("h", 160),
                PlayMatchTest.team("a", 150), new java.util.HashMap<>(), 553L);
        MatchBallPhysics.launch(match, Float.NaN, Float.POSITIVE_INFINITY, Float.NaN);
        assertEquals(0f, match.bvx, 0f);
        assertEquals(0f, match.bvy, 0f);
        assertEquals(0f, match.ballVz, 0f);
    }
}
