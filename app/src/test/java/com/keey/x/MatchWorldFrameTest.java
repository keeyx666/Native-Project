package com.keey.x;

import org.junit.Test;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import static org.junit.Assert.*;

public class MatchWorldFrameTest {
    private static List<MatchEngine.Player> team(String prefix, double ca) {
        List<MatchEngine.Player> out = new ArrayList<>();
        String[] groups = {"GK","DF","DF","DF","DF","MF","MF","MF","FW","FW","FW"};
        for (int i = 0; i < 11; i++) out.add(new MatchEngine.Player(prefix + i, groups[i], ca));
        return out;
    }
    private static AIMatchSimulation create(long seed, boolean mineIsHome) {
        return new AIMatchSimulation(team("c", 165), team("n", 150), new HashMap<>(),
                seed, Tactics.neutral(), null, mineIsHome, 100L, 200L);
    }

    @Test public void capturesTwentyTwoAiPlayersOnPitchAxes() {
        AIMatchSimulation match = create(1L, true);
        MatchWorldFrame frame = new MatchWorldFrame();
        assertSame(frame, frame.capture(match, 0.5f));
        assertEquals(22, frame.playerX.length);
        for (int i = 0; i < 22; i++) {
            assertTrue(frame.playerX[i] >= 0f && frame.playerX[i] <= PlayMatch.LEN);
            assertTrue(frame.playerZ[i] >= 0f && frame.playerZ[i] <= PlayMatch.WID);
        }
        assertTrue(frame.ballX >= 0f && frame.ballX <= PlayMatch.LEN);
        assertTrue(frame.ballZ >= 0f && frame.ballZ <= PlayMatch.WID);
        assertFalse(frame.finished);
        assertTrue(frame.ballInPlay);
    }

    @Test public void snapshotInterpolatesAndClampsAlpha() {
        AIMatchSimulation match = create(2L, true);
        match.step();
        PlayMatch sim = match.renderState();
        MatchWorldFrame frame = new MatchWorldFrame();
        frame.capture(match, Float.NaN);
        assertEquals(sim.px[0], frame.playerX[0], 0f);
        assertEquals(sim.py[0], frame.playerZ[0], 0f);
        frame.capture(match, 2f);
        assertEquals(sim.x[0], frame.playerX[0], 0f);
        assertEquals(sim.y[0], frame.playerZ[0], 0f);
    }

    @Test public void keepersHaveDedicatedAnimationState() {
        MatchWorldFrame frame = new MatchWorldFrame().capture(create(3L, true), 1f);
        assertEquals(MatchWorldFrame.STATE_GOALKEEPER, frame.playerState[0]);
        assertEquals(MatchWorldFrame.STATE_GOALKEEPER, frame.playerState[11]);
        assertNotEquals(MatchWorldFrame.STATE_GOALKEEPER, frame.playerState[9]);
    }

    @Test public void awayFixtureUsesHomeAwayScoreOrderInRendererSnapshot() {
        AIMatchSimulation match = create(4L, false);
        match.finishNow();
        MatchWorldFrame frame = new MatchWorldFrame().capture(match, 1f);
        assertEquals(match.homeGoals(), frame.homeGoals);
        assertEquals(match.awayGoals(), frame.awayGoals);
        assertTrue(frame.finished);
        assertFalse(frame.ballInPlay);
    }

    @Test public void capturesInterpolatedBallFlightHeightForThreeDimensionalRenderer() {
        AIMatchSimulation match = create(5L, true);
        PlayMatch engine = match.renderState();
        engine.previousBallHeight = 0.50f;
        engine.ballHeight = 1.50f;
        engine.ballVz = 2.0f;
        engine.ballSpin = 1.25f;

        MatchWorldFrame frame = new MatchWorldFrame().capture(match, 0.5f);
        assertEquals(1.0f, frame.ballY, 0.0001f);
        assertEquals(1.25f, frame.ballSpin, 0f);
        assertTrue(frame.ballAirborne);
    }

    @Test public void snapshotCarriesGoalCelebrationIdentityAndElapsedTime() {
        AIMatchSimulation match = create(7L, true);
        PlayMatch engine = match.renderState();
        engine.goalSeq = 3;
        engine.celebrationSequence = 3;
        engine.celebrationPlayer = 8;
        engine.celebrationElapsed = 0.75f;

        MatchWorldFrame frame = new MatchWorldFrame().capture(match, 1f);
        assertEquals(3, frame.celebrationSequence);
        assertEquals(8, frame.celebrationPlayer);
        assertEquals(0.75f, frame.celebrationSeconds, 0f);
    }

    @Test public void spectatorSnapshotCarriesActiveMatchActionEvent() {
        AIMatchSimulation match = create(8L, true);
        PlayMatch engine = match.renderState();
        engine.triggerAction(9, PlayMatch.ACTION_SHOT, 0.72f);
        engine.advanceAction();
        MatchWorldFrame frame = new MatchWorldFrame().capture(match, 1f);

        assertEquals(engine.actionSequence, frame.actionSequence);
        assertEquals(9, frame.actionPlayer);
        assertEquals(PlayMatch.ACTION_SHOT, frame.actionType);
        assertEquals(PlayMatch.DT, frame.actionSeconds, 0.000001f);
    }

    @Test public void spectatorFramePreservesGoalkeeperDiveDirection() {
        AIMatchSimulation match = create(9L, true);
        PlayMatch engine = match.renderState();
        engine.triggerAction(0, PlayMatch.ACTION_DIVE, 0.72f, -1f);
        MatchWorldFrame frame = new MatchWorldFrame().capture(match, 1f);
        assertEquals(PlayMatch.ACTION_DIVE, frame.actionType);
        assertEquals(0, frame.actionPlayer);
        assertEquals(-1f, frame.actionDirection, 0f);
    }

    @Test public void snapshotCarriesTheSecondPlayersBodyContactReaction() {
        AIMatchSimulation match = create(10L, true);
        PlayMatch engine = match.renderState();
        engine.contactVictim = 19;
        engine.contactVictimElapsed = 0.18f;
        engine.contactVictimDirection = -1f;
        MatchWorldFrame frame = new MatchWorldFrame().capture(match, 1f);
        assertEquals(19, frame.contactVictim);
        assertEquals(0.18f, frame.contactVictimSeconds, 0f);
        assertEquals(-1f, frame.contactVictimDirection, 0f);
    }

    @Test public void playerHairStyleIsStableAndDerivedFromPlayerIdentity() {
        AIMatchSimulation match = create(12L, true);
        MatchWorldFrame frame = new MatchWorldFrame().capture(match, 1f);
        PlayMatch engine = match.renderState();
        java.util.Set<Integer> styles = new java.util.HashSet<>();
        for (int i = 0; i < MatchWorldFrame.PLAYER_COUNT; i++) {
            String identity = engine.keyOf(i);
            int expectedSeed = identity == null ? i * 0x45d9f3b : identity.hashCode();
            assertEquals(expectedSeed, frame.playerVisualSeed[i]);
            assertEquals(Math.floorMod(expectedSeed ^ (expectedSeed >>> 16), 3),
                    frame.playerHairStyle[i]);
            styles.add(frame.playerHairStyle[i]);
        }
        assertTrue("Different player identities should have distinct hair silhouettes", styles.size() > 1);
    }

    @Test public void accelerationSnapshotIsBoundedAndStableAcrossRenderFrames() {
        AIMatchSimulation match = create(13L, true);
        MatchWorldFrame frame = new MatchWorldFrame();
        frame.capture(match, 1f);
        match.step();
        frame.capture(match, 1f);
        int capturedTick = frame.matchTick;
        float[] forward = frame.playerAccelerationForward.clone();
        float[] lateral = frame.playerAccelerationLateral.clone();

        frame.capture(match, 0.35f);
        assertEquals(capturedTick, frame.matchTick);
        for (int i = 0; i < MatchWorldFrame.PLAYER_COUNT; i++) {
            assertTrue(Float.isFinite(frame.playerAccelerationForward[i]));
            assertTrue(Float.isFinite(frame.playerAccelerationLateral[i]));
            assertTrue(Math.abs(frame.playerAccelerationForward[i]) <= 18f);
            assertTrue(Math.abs(frame.playerAccelerationLateral[i]) <= 18f);
            assertEquals("Acceleration must not be integrated again for the same simulation tick",
                    forward[i], frame.playerAccelerationForward[i], 0f);
            assertEquals("Lateral acceleration must be stable between display frames",
                    lateral[i], frame.playerAccelerationLateral[i], 0f);
        }
    }

    @Test public void gaitPhaseOnlyAdvancesWithTravelAndResetsForIdentityChanges() {
        AIMatchSimulation match = create(14L, true);
        MatchWorldFrame frame = new MatchWorldFrame();
        frame.capture(match, 1f);
        float[] initial = frame.playerGaitPhase.clone();
        match.step();
        frame.capture(match, 1f);
        float[] afterTick = frame.playerGaitPhase.clone();
        frame.capture(match, 0.25f);
        assertArrayEquals("render interpolation must not advance the gait phase",
                afterTick, frame.playerGaitPhase, 0f);
        for (int i = 0; i < MatchWorldFrame.PLAYER_COUNT; i++) {
            assertTrue(Float.isFinite(frame.playerGaitPhase[i]));
            assertTrue(frame.playerGaitPhase[i] >= 0f);
            assertTrue(frame.playerGaitPhase[i] >= initial[i]);
        }
    }

    @Test public void groundedBallSnapshotUsesThePhysicalBallRadius() {
        AIMatchSimulation match = create(6L, true);
        MatchWorldFrame frame = new MatchWorldFrame().capture(match, 1f);
        assertEquals(MatchBallPhysics.BALL_RADIUS, frame.ballY, 0f);
        assertFalse(frame.ballAirborne);
    }

    @Test public void copiedAndInterpolatedReplayFramesPreservePlayerAndBallMotion() {
        MatchWorldFrame from = new MatchWorldFrame();
        from.playerX[0] = 10f;
        from.playerZ[0] = 5f;
        from.playerYawRadians[0] = (float) Math.toRadians(350);
        from.playerMovementStyle[0] = 1;
        from.playerSleeveStyle[0] = 1;
        from.playerSocksStyle[0] = 3;
        from.playerKitPrimaryColor[0] = 0xFFC9273B;
        from.playerKitSecondaryColor[0] = 0xFFF6F6F6;
        from.playerBootColor[0] = 0xFFB58A2D;
        from.ballX = 12f;
        from.ballZ = 8f;
        from.matchTick = 60;
        from.homeGoals = 1;

        MatchWorldFrame to = new MatchWorldFrame();
        to.playerX[0] = 20f;
        to.playerZ[0] = 15f;
        to.playerYawRadians[0] = (float) Math.toRadians(10);
        to.playerMovementStyle[0] = 2;
        // Appearance is discrete; keep the selected kit stable across both interpolation frames.
        to.playerSleeveStyle[0] = 1;
        to.playerSocksStyle[0] = 3;
        to.playerKitPrimaryColor[0] = 0xFFC9273B;
        to.playerKitSecondaryColor[0] = 0xFFF6F6F6;
        to.playerBootColor[0] = 0xFFB58A2D;
        to.ballX = 22f;
        to.ballZ = 18f;
        to.matchTick = 66;
        to.homeGoals = 2;

        MatchWorldFrame output = new MatchWorldFrame();
        MatchWorldFrame.interpolate(from, to, 0.5f, output);
        assertEquals(15f, output.playerX[0], 0.0001f);
        assertEquals(10f, output.playerZ[0], 0.0001f);
        assertEquals((float) Math.toRadians(360), output.playerYawRadians[0], 0.0001f);
        assertEquals(17f, output.ballX, 0.0001f);
        assertEquals(13f, output.ballZ, 0.0001f);
        assertEquals(63, output.matchTick);
        assertEquals(2, output.playerMovementStyle[0]);
        assertEquals(1, output.playerSleeveStyle[0]);
        assertEquals(3, output.playerSocksStyle[0]);
        assertEquals(0xFFC9273B, output.playerKitPrimaryColor[0]);
        assertEquals(0xFFF6F6F6, output.playerKitSecondaryColor[0]);
        assertEquals(0xFFB58A2D, output.playerBootColor[0]);
        assertEquals(2, output.homeGoals);

        MatchWorldFrame copied = new MatchWorldFrame().copyFrom(output);
        assertEquals(output.playerX[0], copied.playerX[0], 0f);
        assertEquals(output.playerMovementStyle[0], copied.playerMovementStyle[0]);
        assertEquals(output.playerSleeveStyle[0], copied.playerSleeveStyle[0]);
        assertEquals(output.playerSocksStyle[0], copied.playerSocksStyle[0]);
        assertEquals(output.playerKitPrimaryColor[0], copied.playerKitPrimaryColor[0]);
        assertEquals(output.playerKitSecondaryColor[0], copied.playerKitSecondaryColor[0]);
        assertEquals(output.playerBootColor[0], copied.playerBootColor[0]);
        assertEquals(output.ballZ, copied.ballZ, 0f);
    }

}
