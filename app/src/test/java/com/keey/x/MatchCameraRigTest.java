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
        assertTrue(rig.focusX() >= 42f && rig.focusX() <= 63f);
        assertTrue(rig.focusZ() >= 26f && rig.focusZ() <= 42f);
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
        assertTrue(rig.focusX() >= 42f && rig.focusX() <= 63f);
        assertTrue(rig.focusZ() >= 26f && rig.focusZ() <= 42f);
    }
}
