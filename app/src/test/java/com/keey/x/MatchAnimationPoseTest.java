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

    @Test public void scorerCelebrationRaisesBothArmsAboveNormalRunningPose() {
        MatchAnimationPose.Pose normal = MatchAnimationPose.sample(1.2f, 4f, 0.4f, false);
        MatchAnimationPose.Pose scorer = MatchAnimationPose.sample(1.2f, 4f, 0.4f, false, 0.2f, 1);

        assertTrue("scorer should raise the left arm", scorer.leftArm < normal.leftArm - 0.5f);
        assertTrue("scorer should raise the right arm", scorer.rightArm > normal.rightArm + 0.5f);
        assertTrue(scorer.torso > normal.torso);
    }

    @Test public void nearbyTeammateCelebrationOpensArmsAndFadesOut() {
        MatchAnimationPose.Pose normal = MatchAnimationPose.sample(1.1f, 2.5f, 0.8f, false);
        MatchAnimationPose.Pose active = MatchAnimationPose.sample(1.1f, 2.5f, 0.8f, false, 0.25f, 2);
        MatchAnimationPose.Pose faded = MatchAnimationPose.sample(1.1f, 2.5f, 0.8f, false, 3f, 2);

        assertTrue(active.leftArm < normal.leftArm);
        assertTrue(active.rightArm > normal.rightArm);
        assertEquals(normal.leftArm, faded.leftArm, 0.0001f);
        assertEquals(normal.rightArm, faded.rightArm, 0.0001f);
    }

    @Test public void passPoseAddsAControlledFollowThroughKick() {
        MatchAnimationPose.Pose normal = MatchAnimationPose.sample(0.25f, 0f, 0f, false);
        MatchAnimationPose.Pose pass = MatchAnimationPose.sample(
                0.25f, 0f, 0f, false, 0f, 0, PlayMatch.ACTION_PASS, 0.27f);

        assertTrue(pass.rightThigh < normal.rightThigh - 0.5f);
        assertTrue(pass.rightShin > normal.rightShin + 0.3f);
        assertTrue(pass.leftArm < normal.leftArm);
    }

    @Test public void shotPoseHasMorePowerfulLegAndTorsoMotionThanPass() {
        MatchAnimationPose.Pose pass = MatchAnimationPose.sample(
                0.25f, 0f, 0f, false, 0f, 0, PlayMatch.ACTION_PASS, 0.27f);
        MatchAnimationPose.Pose shot = MatchAnimationPose.sample(
                0.25f, 0f, 0f, false, 0f, 0, PlayMatch.ACTION_SHOT, 0.36f);

        assertTrue(shot.rightThigh < pass.rightThigh);
        assertTrue(shot.rightShin > pass.rightShin);
        assertTrue(shot.torso < pass.torso);
    }

    @Test public void tacklePoseLowersTheBodyAndSpreadsBothArms() {
        MatchAnimationPose.Pose normal = MatchAnimationPose.sample(0.3f, 0f, 0f, false);
        MatchAnimationPose.Pose tackle = MatchAnimationPose.sample(
                0.3f, 0f, 0f, false, 0f, 0, PlayMatch.ACTION_TACKLE, 0.31f);

        assertTrue(tackle.leftThigh < normal.leftThigh - 0.4f);
        assertTrue(tackle.rightThigh > normal.rightThigh + 0.4f);
        assertTrue(tackle.leftArm < normal.leftArm - 0.4f);
        assertTrue(tackle.rightArm > normal.rightArm + 0.4f);
    }

    @Test public void keeperSavePoseExtendsBothArms() {
        MatchAnimationPose.Pose ready = MatchAnimationPose.sample(0.25f, 0f, 0f, true);
        MatchAnimationPose.Pose save = MatchAnimationPose.sample(
                0.25f, 0f, 0f, true, 0f, 0, PlayMatch.ACTION_SAVE, 0.34f);

        assertTrue(save.leftArm < ready.leftArm - 0.4f);
        assertTrue(save.rightArm > ready.rightArm + 0.4f);
    }

    @Test public void actionPoseFadesBackToLocomotionAndCelebrationTakesPriority() {
        MatchAnimationPose.Pose normal = MatchAnimationPose.sample(0.4f, 3f, 0.2f, false);
        MatchAnimationPose.Pose expired = MatchAnimationPose.sample(
                0.4f, 3f, 0.2f, false, 0f, 0, PlayMatch.ACTION_SHOT, 0.72f);
        MatchAnimationPose.Pose celebration = MatchAnimationPose.sample(
                0.4f, 3f, 0.2f, false, 0.1f, 1, PlayMatch.ACTION_SHOT, 0.2f);

        assertEquals(normal.rightThigh, expired.rightThigh, 0.0001f);
        assertTrue(celebration.rightArm > 0.8f);
        assertTrue(celebration.leftArm < -0.8f);
    }

    @Test public void headerPoseRaisesArmsAndBracesTheBody() {
        MatchAnimationPose.Pose normal = MatchAnimationPose.sample(0.25f, 0f, 0f, false);
        MatchAnimationPose.Pose header = MatchAnimationPose.sample(
                0.25f, 0f, 0f, false, 0f, 0, PlayMatch.ACTION_HEADER, 0.30f);
        assertTrue(header.leftArm < normal.leftArm - 0.3f);
        assertTrue(header.rightArm > normal.rightArm + 0.3f);
        assertTrue(header.torso > normal.torso);
    }

    @Test public void keeperDiveUsesRequestedLateralDirectionAndExtendsArms() {
        MatchAnimationPose.Pose left = MatchAnimationPose.sample(
                0.3f, 0f, 0f, true, 0f, 0, PlayMatch.ACTION_DIVE, 0.36f, -1f);
        MatchAnimationPose.Pose right = MatchAnimationPose.sample(
                0.3f, 0f, 0f, true, 0f, 0, PlayMatch.ACTION_DIVE, 0.36f, 1f);
        assertTrue(left.lateralShift < 0f);
        assertTrue(right.lateralShift > 0f);
        assertEquals(-left.lateralShift, right.lateralShift, 0.0001f);
        assertTrue(left.leftArm < -0.8f);
        assertTrue(right.rightArm > 0.8f);
    }

    @Test public void shoulderContactPoseBracesArmsAndShiftsTowardContact() {
        MatchAnimationPose.Pose contact = MatchAnimationPose.sample(
                0.2f, 0f, 0f, false, 0f, 0,
                PlayMatch.ACTION_CONTACT, 0.22f, 1f);
        assertTrue(contact.leftArm < -0.5f);
        assertTrue(contact.rightArm > 0.5f);
        assertTrue(contact.lateralShift > 0f);
    }

    @Test public void stablePlayerPhaseProducesDifferentUnsynchronizedPoses() {
        MatchAnimationPose.Pose first = MatchAnimationPose.sample(0.5f, 4f, 0.0f, false);
        MatchAnimationPose.Pose second = MatchAnimationPose.sample(0.5f, 4f, 1.4f, false);
        assertNotEquals(first.leftThigh, second.leftThigh, 0.0001f);
    }

    @Test public void hairJerseyAndShortsMotionIncreaseWithRunningSpeed() {
        float hairWalk = 0f, hairSprint = 0f, clothWalk = 0f, clothSprint = 0f;
        float sockWalk = 0f, sockSprint = 0f;
        for (int i = 0; i < 120; i++) {
            float time = i / 60f;
            MatchAnimationPose.Pose walk = MatchAnimationPose.sample(time, 2f, 0.3f, false);
            MatchAnimationPose.Pose sprint = MatchAnimationPose.sample(time, 6.4f, 0.3f, false);
            hairWalk = Math.max(hairWalk, Math.abs(walk.hairSwing));
            hairSprint = Math.max(hairSprint, Math.abs(sprint.hairSwing));
            clothWalk = Math.max(clothWalk, Math.abs(walk.jerseyFlutter));
            clothSprint = Math.max(clothSprint, Math.abs(sprint.jerseyFlutter));
            sockWalk = Math.max(sockWalk, Math.abs(walk.sockFlutter));
            sockSprint = Math.max(sockSprint, Math.abs(sprint.sockFlutter));
            assertTrue(Float.isFinite(sprint.shortsFlutter));
            assertTrue(Float.isFinite(sprint.sockFlutter));
        }
        assertTrue(hairSprint > hairWalk);
        assertTrue(clothSprint > clothWalk);
        assertTrue(hairSprint > 0.02f);
        assertTrue(clothSprint > 0.02f);
        assertTrue(sockSprint > sockWalk);
        assertTrue(sockSprint > 0.003f);
    }

    @Test public void hairAndClothRespondToWindAndLateralAcceleration() {
        MatchAnimationPose.Pose calm = MatchAnimationPose.sample(
                1.1f, 4.2f, 0.8f, false, 0f, 0, PlayMatch.ACTION_NONE, 0f, 0f,
                0f, 0f, 0f);
        MatchAnimationPose.Pose gust = MatchAnimationPose.sample(
                1.1f, 4.2f, 0.8f, false, 0f, 0, PlayMatch.ACTION_NONE, 0f, 0f,
                0f, 8f, 1f);
        assertTrue(Math.abs(gust.hairSwing) > Math.abs(calm.hairSwing));
        assertTrue(Math.abs(gust.jerseyFlutter) > Math.abs(calm.jerseyFlutter));
    }

    @Test public void contactProducesBodyDropSquashAndHeadCounterMotion() {
        MatchAnimationPose.Pose impact = MatchAnimationPose.sample(
                0.22f, 3.2f, 0.4f, false, 0f, 0,
                PlayMatch.ACTION_CONTACT, 0.22f, 1f, -4f, 7f, 0.2f);
        assertTrue(impact.bodyDrop < -0.025f);
        assertTrue(impact.impactSquash > 0.06f);
        assertTrue(impact.head < 0f);
        assertTrue(impact.leftArm < -0.5f);
        assertTrue(impact.rightArm > 0.5f);
    }

    @Test public void accelerationChangesTorsoLeanInTheDirectionOfMotion() {
        MatchAnimationPose.Pose accelerating = MatchAnimationPose.sample(
                0.6f, 4.5f, 0.3f, false, 0f, 0,
                PlayMatch.ACTION_NONE, 0f, 0f, 12f, 0f, 0f);
        MatchAnimationPose.Pose braking = MatchAnimationPose.sample(
                0.6f, 4.5f, 0.3f, false, 0f, 0,
                PlayMatch.ACTION_NONE, 0f, 0f, -12f, 0f, 0f);
        assertTrue(accelerating.torso < braking.torso);
    }

    @Test public void gaitPoseFollowsDistancePhaseInsteadOfRenderClock() {
        MatchAnimationPose.Pose firstFrame = MatchAnimationPose.sample(
                0.2f, 5.1f, 0.4f, false, 0f, 0,
                PlayMatch.ACTION_NONE, 0f, 0f, 0f, 0f, 0f, 2.75f);
        MatchAnimationPose.Pose laterRenderFrame = MatchAnimationPose.sample(
                8.7f, 5.1f, 0.4f, false, 0f, 0,
                PlayMatch.ACTION_NONE, 0f, 0f, 0f, 0f, 0f, 2.75f);
        assertEquals(firstFrame.leftThigh, laterRenderFrame.leftThigh, 0f);
        assertEquals(firstFrame.rightThigh, laterRenderFrame.rightThigh, 0f);
        assertEquals(firstFrame.leftArm, laterRenderFrame.leftArm, 0f);
        assertEquals(firstFrame.rightArm, laterRenderFrame.rightArm, 0f);
    }
    @Test public void cosmeticMovementPresetsChangeStrideAndArmStyle() {
        MatchAnimationPose.Pose natural = MatchAnimationPose.sample(
                0.25f, 5.4f, 0.4f, false, 0f, 0,
                PlayMatch.ACTION_NONE, 0f, 0f, 0f, 0f, 0f, 2.75f, 0);
        MatchAnimationPose.Pose power = MatchAnimationPose.sample(
                0.25f, 5.4f, 0.4f, false, 0f, 0,
                PlayMatch.ACTION_NONE, 0f, 0f, 0f, 0f, 0f, 2.75f, 1);
        MatchAnimationPose.Pose agile = MatchAnimationPose.sample(
                0.25f, 5.4f, 0.4f, false, 0f, 0,
                PlayMatch.ACTION_NONE, 0f, 0f, 0f, 0f, 0f, 2.75f, 2);
        MatchAnimationPose.Pose classic = MatchAnimationPose.sample(
                0.25f, 5.4f, 0.4f, false, 0f, 0,
                PlayMatch.ACTION_NONE, 0f, 0f, 0f, 0f, 0f, 2.75f, 3);

        assertTrue(Math.abs(power.leftThigh) > Math.abs(natural.leftThigh));
        assertTrue(Math.abs(agile.leftThigh) < Math.abs(natural.leftThigh));
        assertTrue(Math.abs(agile.leftArm) > Math.abs(natural.leftArm));
        assertTrue(Math.abs(classic.leftArm) > Math.abs(natural.leftArm));
    }

}
