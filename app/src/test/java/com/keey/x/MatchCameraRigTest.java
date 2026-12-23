package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class MatchCameraRigTest {
    @Test public void broadcastCameraFollowsBallAcrossBothPitchAxes() {
        MatchCameraRig rig = new MatchCameraRig();
        rig.update(52.5f, 34f, 0f);
        rig.update(20f, 10f, 0.2f);
        float firstX = rig.focusX();
        float firstZ = rig.focusZ();

        rig.update(20f, 10f, 1.0f);

        assertTrue(rig.focusX() < firstX);
        assertTrue(rig.focusZ() < firstZ);
        assertTrue(rig.focusX() >= 4f && rig.focusX() <= PlayMatch.LEN - 4f);
        assertTrue(rig.focusZ() >= 4f && rig.focusZ() <= PlayMatch.WID - 4f);
    }

    @Test public void simulationTimeFilterIsIndependentOfRenderRefreshRate() {
        MatchCameraRig at60Hz = new MatchCameraRig();
        MatchCameraRig at120Hz = new MatchCameraRig();
        at60Hz.update(90f, 58f, 0f);
        at120Hz.update(90f, 58f, 0f);

        for (int i = 1; i <= 60; i++) at60Hz.update(90f, 58f, i / 60f);
        for (int i = 1; i <= 120; i++) at120Hz.update(90f, 58f, i / 120f);

        assertEquals(at60Hz.focusX(), at120Hz.focusX(), 0.0001f);
        assertEquals(at60Hz.focusZ(), at120Hz.focusZ(), 0.0001f);
    }

    @Test public void repeatedRenderSamplesAtSameSimulationTimeDoNotChangeCameraPosition() {
        MatchCameraRig rig = new MatchCameraRig();
        rig.update(52.5f, 34f, 0f);
        rig.update(20f, 10f, 0.5f);
        float x = rig.focusX();
        float z = rig.focusZ();

        for (int i = 0; i < 200; i++) rig.update(100f, 60f, 0.5f);

        assertEquals(x, rig.focusX(), 0f);
        assertEquals(z, rig.focusZ(), 0f);
    }

    @Test public void backwardsSimulationClockResetsToPitchCentre() {
        MatchCameraRig rig = new MatchCameraRig();
        rig.update(20f, 10f, 0f);
        rig.update(20f, 10f, 1f);
        assertNotEquals(PlayMatch.LEN * 0.5f, rig.focusX(), 0.01f);

        rig.update(52.5f, 34f, 0.1f);

        assertEquals(PlayMatch.LEN * 0.5f, rig.focusX(), 0f);
        assertEquals(PlayMatch.WID * 0.5f, rig.focusZ(), 0f);
    }

    @Test public void nonFiniteInputsRemainBounded() {
        MatchCameraRig rig = new MatchCameraRig();
        rig.update(Float.NaN, Float.POSITIVE_INFINITY, Float.NaN);
        rig.update(Float.NaN, Float.NaN, 0.5f);

        assertTrue(Float.isFinite(rig.focusX()));
        assertTrue(Float.isFinite(rig.focusZ()));
        assertTrue(rig.focusX() >= 28f && rig.focusX() <= 77f);
        assertTrue(rig.focusZ() >= 18f && rig.focusZ() <= 50f);
    }

    @Test public void broadcastCameraTightensSmoothlyNearEitherPenaltyArea() {
        MatchCameraRig nearLeftGoal = new MatchCameraRig();
        MatchCameraRig midfield = new MatchCameraRig();
        nearLeftGoal.update(12f, 34f, 0f);
        midfield.update(52.5f, 34f, 0f);
        assertTrue(nearLeftGoal.goalZoom() > midfield.goalZoom());
        assertTrue(nearLeftGoal.cameraHeight() < midfield.cameraHeight());
        assertTrue(nearLeftGoal.cameraDepth() < midfield.cameraDepth());

        float initialZoom = midfield.goalZoom();
        midfield.update(16f, 34f, 0.02f);
        assertTrue("Zoom should ease toward the action instead of snapping",
                midfield.goalZoom() > initialZoom && midfield.goalZoom() < 1f);
    }

    @Test public void goalZoomIsSymmetricAndRefreshRateIndependent() {
        MatchCameraRig left = new MatchCameraRig();
        MatchCameraRig right = new MatchCameraRig();
        MatchCameraRig at60Hz = new MatchCameraRig();
        MatchCameraRig at120Hz = new MatchCameraRig();
        left.update(9f, 34f, 0f);
        right.update(PlayMatch.LEN - 9f, 34f, 0f);
        assertEquals(left.goalZoom(), right.goalZoom(), 0f);

        at60Hz.update(11f, 48f, 0f);
        at120Hz.update(11f, 48f, 0f);
        for (int i = 1; i <= 60; i++) at60Hz.update(11f, 48f, i / 60f);
        for (int i = 1; i <= 120; i++) at120Hz.update(11f, 48f, i / 120f);
        assertEquals(at60Hz.goalZoom(), at120Hz.goalZoom(), 0.0001f);
        assertEquals(at60Hz.cameraHeight(), at120Hz.cameraHeight(), 0.0001f);
        assertEquals(at60Hz.cameraDepth(), at120Hz.cameraDepth(), 0.0001f);
    }

    @Test public void cameraResetRestoresWideBroadcastView() {
        MatchCameraRig rig = new MatchCameraRig();
        rig.update(10f, 8f, 0f);
        rig.update(10f, 8f, 0.5f);
        assertTrue(rig.goalZoom() > 0f);
        rig.reset();
        assertEquals(0f, rig.goalZoom(), 0f);
        assertEquals(MatchCameraRig.DEFAULT_DISTANCE
                * (float) Math.sin(Math.toRadians(MatchCameraRig.DEFAULT_ANGLE_DEGREES)),
                rig.cameraHeight(), 0.0001f);
        assertEquals(MatchCameraRig.DEFAULT_DISTANCE
                * (float) Math.cos(Math.toRadians(MatchCameraRig.DEFAULT_ANGLE_DEGREES)),
                rig.cameraDepth(), 0.0001f);
    }


    @Test public void manualCameraSettingsControlAngleDistanceAndLens() {
        MatchCameraRig rig = new MatchCameraRig();
        rig.configure(60, 120, 32, true, false);
        rig.update(12f, 34f, 0f);
        rig.update(12f, 34f, 1f);
        assertEquals(60, rig.angleDegrees());
        assertEquals(120, rig.distance());
        assertEquals(32, rig.fovDegrees());
        assertEquals(0f, rig.goalZoom(), 0f);
        assertEquals(120f * (float) Math.sin(Math.toRadians(60)), rig.cameraHeight(), 0.0001f);
        assertEquals(120f * (float) Math.cos(Math.toRadians(60)), rig.cameraDepth(), 0.0001f);
    }

    @Test public void userCanDisableBallTrackingAndKeepCentreBroadcastFraming() {
        MatchCameraRig rig = new MatchCameraRig();
        rig.configure(53, 103, 38, false, false);
        rig.update(12f, 8f, 0f);
        rig.update(12f, 8f, 1f);
        assertEquals(PlayMatch.LEN * 0.5f, rig.focusX(), 0f);
        assertEquals(PlayMatch.WID * 0.5f, rig.focusZ(), 0f);
        assertEquals(0f, rig.goalZoom(), 0f);
    }

    @Test public void manualCameraValuesAreClampedToSafeRanges() {
        MatchCameraRig rig = new MatchCameraRig();
        rig.configure(100, 10, 5, true, true);
        assertEquals(MatchCameraRig.MAX_ANGLE_DEGREES, rig.angleDegrees());
        assertEquals(MatchCameraRig.MIN_DISTANCE, rig.distance());
        assertEquals(MatchCameraRig.MIN_FOV_DEGREES, rig.fovDegrees());
        rig.configure(-10, 999, 120, true, true);
        assertEquals(MatchCameraRig.MIN_ANGLE_DEGREES, rig.angleDegrees());
        assertEquals(MatchCameraRig.MAX_DISTANCE, rig.distance());
        assertEquals(MatchCameraRig.MAX_FOV_DEGREES, rig.fovDegrees());
    }

}
