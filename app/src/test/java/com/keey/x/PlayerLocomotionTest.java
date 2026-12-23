package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class PlayerLocomotionTest {
    private static final float DT = 1f / 60f;

    @Test public void accelerationIsBoundedByConfiguredPerSecondLimit() {
        float[] vx = {0f}, vy = {0f};
        PlayerLocomotion.approachVelocity(vx, vy, 0, 6f, 0f, DT, 6f, 9f);
        assertEquals(6f * DT, vx[0], 0.000001f);
        assertEquals(0f, vy[0], 0.000001f);
    }

    @Test public void brakingUsesConfiguredDecelerationLimit() {
        float[] vx = {6f}, vy = {0f};
        PlayerLocomotion.approachVelocity(vx, vy, 0, 0f, 0f, 0.1f, 6f, 9f);
        assertEquals(5.1f, vx[0], 0.0001f);
        assertEquals(0f, vy[0], 0.0001f);
    }

    @Test public void reversalCannotInstantlyFlipPlayerVelocity() {
        float[] vx = {4f}, vy = {0f};
        PlayerLocomotion.approachVelocity(vx, vy, 0, -4f, 0f, 0.1f, 6f, 8f);
        assertEquals(3.2f, vx[0], 0.0001f);
        assertTrue("player must still carry forward momentum during braking", vx[0] > 0f);
    }

    @Test public void turningHasBoundedLateralAccelerationAndIsDeterministic() {
        float[] ax = {5f}, ay = {0f};
        float[] bx = {5f}, by = {0f};
        for (int i = 0; i < 60; i++) {
            float beforeX = ax[0], beforeY = ay[0];
            PlayerLocomotion.approachVelocity(ax, ay, 0, 0f, 5f, DT, 5f, 8f);
            PlayerLocomotion.approachVelocity(bx, by, 0, 0f, 5f, DT, 5f, 8f);
            float change = (float) Math.hypot(ax[0] - beforeX, ay[0] - beforeY);
            assertTrue(change <= 8f * DT + 0.00001f);
            assertEquals(ax[0], bx[0], 0f);
            assertEquals(ay[0], by[0], 0f);
        }
        assertTrue("direction should gradually turn toward the target", ay[0] > 0f);
        assertTrue("inertia should prevent an instantaneous right-angle turn", ax[0] > 0f);
    }

    @Test public void nonFiniteTargetsAreSafelyNeutralized() {
        float[] vx = {Float.NaN}, vy = {2f};
        PlayerLocomotion.approachVelocity(vx, vy, 0,
                Float.POSITIVE_INFINITY, Float.NaN, DT, 5f, 8f);
        assertEquals(0f, vx[0], 0f);
        assertEquals(2f - 8f * DT, vy[0], 0.0001f);
    }

    @Test public void rejectsInvalidArrayShapeAndTimestep() {
        try {
            PlayerLocomotion.approachVelocity(new float[1], new float[2], 0,
                    1f, 0f, DT, 5f, 8f);
            fail("Expected mismatched velocity arrays to be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("Velocity arrays"));
        }

        try {
            PlayerLocomotion.approachVelocity(new float[1], new float[1], 0,
                    1f, 0f, 0f, 5f, 8f);
            fail("Expected invalid timestep to be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("timestep"));
        }
    }
}
