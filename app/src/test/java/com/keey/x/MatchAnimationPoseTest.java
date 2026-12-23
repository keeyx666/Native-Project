package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class MatchAnimationPoseTest {
    @Test public void stationaryOutfieldPlayerHasNoArmOrLegSwing() {
        MatchAnimationPose.Pose pose = MatchAnimationPose.sample(17.25f, 0f, 1.1f, false);
        assertEquals(0f, pose.bob, 0f);
        assertEquals(0f, pose.leftArm, 0f);
        assertEquals(0f, pose.rightArm, 0f);
        assertEquals(0f, pose.leftThigh, 0f);
        assertEquals(0f, pose.rightThigh, 0f);
        assertEquals(0f, pose.leftShin, 0f);
        assertEquals(0f, pose.rightShin, 0f);
    }

    @Test public void walkingAndSprintingIncreaseStrideAndArmAmplitude() {
        MatchAnimationPose.Pose walk = MatchAnimationPose.sample(0.37f, 2.0f, 0f, false);
        MatchAnimationPose.Pose sprint = MatchAnimationPose.sample(0.37f, 6.4f, 0f, false);
        assertTrue(Math.abs(sprint.leftThigh) > Math.abs(walk.leftThigh));
        assertTrue(Math.abs(sprint.leftArm) > Math.abs(walk.leftArm));
        assertTrue(Math.abs(sprint.rightArm) > Math.abs(walk.rightArm));
    }

    @Test public void leftAndRightLegsMoveInOppositeDirections() {
        MatchAnimationPose.Pose pose = MatchAnimationPose.sample(0.31f, 5.5f, 0.2f, false);
        assertEquals(-pose.leftThigh, pose.rightThigh, 0.0001f);
    }

    @Test public void goalkeeperKeepsAReadyCrouchAndHandsPositioned() {
        MatchAnimationPose.Pose keeper = MatchAnimationPose.sample(3f, 0f, 0.5f, true);
        MatchAnimationPose.Pose outfield = MatchAnimationPose.sample(3f, 0f, 0.5f, false);
        assertTrue(keeper.leftShin > outfield.leftShin);
        assertTrue(keeper.rightShin > outfield.rightShin);
        assertEquals(-0.24f, keeper.leftArm, 0f);
        assertEquals(0.24f, keeper.rightArm, 0f);
    }

    @Test public void extremeAndNonFiniteInputsStayFiniteAndBounded() {
        MatchAnimationPose.Pose pose = MatchAnimationPose.sample(
                Float.NaN, Float.POSITIVE_INFINITY, Float.NaN, false);
        assertTrue(Float.isFinite(pose.bob));
        assertTrue(Float.isFinite(pose.leftThigh));
        assertTrue(Float.isFinite(pose.leftArm));
        assertEquals(0f, pose.bob, 0f);
        assertEquals(0f, pose.leftThigh, 0f);
    }

    @Test public void stablePlayerPhaseProducesDifferentUnsynchronizedPoses() {
        MatchAnimationPose.Pose first = MatchAnimationPose.sample(0.5f, 4f, 0.0f, false);
        MatchAnimationPose.Pose second = MatchAnimationPose.sample(0.5f, 4f, 1.4f, false);
        assertNotEquals(first.leftThigh, second.leftThigh, 0.0001f);
    }
}
