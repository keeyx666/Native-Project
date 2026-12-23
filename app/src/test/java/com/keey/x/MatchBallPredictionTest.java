package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class MatchBallPredictionTest {
    @Test public void keeperPredictsLateralCrossingForEitherGoalDirection() {
        MatchBallPrediction.KeeperTarget left = MatchBallPrediction.keeperTarget(
                0, 30f, 30f, -20f, 2f, 0.35f, 0f, 34f, 180f);
        MatchBallPrediction.KeeperTarget right = MatchBallPrediction.keeperTarget(
                1, 75f, 38f, 20f, -2f, 0.35f, 0f, 34f, 180f);

        assertTrue(left.valid);
        assertEquals(1.5f, left.timeToGoal, 0.0001f);
        assertEquals(33.342f, left.y, 0.02f);
        assertTrue(right.valid);
        assertEquals(1.5f, right.timeToGoal, 0.0001f);
        assertEquals(34.658f, right.y, 0.02f);
    }

    @Test public void higherAbilityKeeperCommitsFurtherTowardPrediction() {
        MatchBallPrediction.KeeperTarget lower = MatchBallPrediction.keeperTarget(
                0, 25f, 31.5f, -20f, 2f, 0.2f, 0f, 30f, 70f);
        MatchBallPrediction.KeeperTarget higher = MatchBallPrediction.keeperTarget(
                0, 25f, 31.5f, -20f, 2f, 0.2f, 0f, 30f, 240f);

        assertTrue(lower.valid);
        assertTrue(higher.valid);
        assertTrue("higher-rated keeper should commit closer to the predicted crossing",
                Math.abs(higher.y - 34f) < Math.abs(lower.y - 34f));
    }

    @Test public void keeperRejectsAwayMovingAndUnreachableShots() {
        assertFalse(MatchBallPrediction.keeperTarget(
                0, 20f, 34f, 8f, 0f, 0.4f, 0f, 34f, 160f).valid);
        assertFalse(MatchBallPrediction.keeperTarget(
                0, 20f, 34f, -20f, 8f, 0.4f, 0f, 34f, 160f).valid);
        assertFalse(MatchBallPrediction.keeperTarget(
                0, 20f, 34f, -20f, 0f, 3.5f, 8f, 34f, 160f).valid);
    }

    @Test public void lowShotThatWouldRollBeforeTheGoalStillHasAReachableTarget() {
        MatchBallPrediction.KeeperTarget target = MatchBallPrediction.keeperTarget(
                0, 18f, 32f, -20f, 0.4f, 0.2f, 0f, 34f, 180f);
        assertTrue(target.valid);
        assertEquals(MatchBallPhysics.BALL_RADIUS, target.crossingHeight, 0f);
        assertTrue(target.y >= 34f - PlayMatch.GOAL_HALF);
        assertTrue(target.y <= 34f + PlayMatch.GOAL_HALF);
    }

    @Test public void aerialTargetUsesDescendingHeaderWindow() {
        MatchBallPrediction.AerialTarget target = MatchBallPrediction.aerialTarget(
                45f, 30f, 12f, 2f, 3f, 0f);
        float expectedTime = (float) Math.sqrt(
                2f * (3f - 1.48f) / MatchBallPhysics.GRAVITY);

        assertTrue(target.valid);
        assertEquals(expectedTime, target.time, 0.0001f);
        assertEquals(45f + 12f * expectedTime, target.x, 0.0001f);
        assertEquals(30f + 2f * expectedTime, target.y, 0.0001f);
        assertEquals(1.48f, target.height, 0.0001f);
    }

    @Test public void risingAerialBallGetsAStableFutureContestPoint() {
        MatchBallPrediction.AerialTarget target = MatchBallPrediction.aerialTarget(
                50f, 34f, 7f, -3f, 0.9f, 2.0f);
        assertTrue(target.valid);
        assertTrue(target.time >= 0.12f);
        assertTrue(target.time <= 1.20f);
        assertTrue(Float.isFinite(target.x));
        assertTrue(Float.isFinite(target.y));
        assertTrue(Float.isFinite(target.height));
    }

    @Test public void aerialTargetIsBoundedAndFlatGroundBallIsIgnored() {
        assertFalse(MatchBallPrediction.aerialTarget(
                30f, 34f, 0f, 0f, MatchBallPhysics.BALL_RADIUS, 0f).valid);
        MatchBallPrediction.AerialTarget target = MatchBallPrediction.aerialTarget(
                Float.MAX_VALUE, Float.NaN, Float.POSITIVE_INFINITY,
                0f, 2.5f, -2f);
        assertFalse(target.valid);
        MatchBallPrediction.AerialTarget bounded = MatchBallPrediction.aerialTarget(
                104f, 67f, 100f, 100f, 2.8f, 0f);
        assertTrue(bounded.valid);
        assertTrue(bounded.x <= PlayMatch.LEN - 0.5f);
        assertTrue(bounded.y <= PlayMatch.WID - 0.5f);
    }
}
