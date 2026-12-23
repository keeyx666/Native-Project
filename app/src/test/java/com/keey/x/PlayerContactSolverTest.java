package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class PlayerContactSolverTest {
    @Test public void separatesOverlappingPlayersAndStopsInwardVelocity() {
        float[] x = {10f, 10.2f};
        float[] y = {12f, 12f};
        float[] vx = {2f, -2f};
        float[] vy = {0f, 0f};

        PlayerContactSolver.resolve(x, y, vx, vy, 105f, 68f);

        assertTrue(PlayMatch.dist(x[0], y[0], x[1], y[1])
                >= PlayerContactSolver.MIN_SEPARATION_METERS - 0.001f);
        assertEquals(0f, vx[0], 0.0001f);
        assertEquals(0f, vx[1], 0.0001f);
        assertEquals(0f, vy[0], 0.0001f);
        assertEquals(0f, vy[1], 0.0001f);
    }

    @Test public void coincidentPlayersResolveDeterministicallyWithoutNaN() {
        float[] x1 = {20f, 20f, 21f};
        float[] y1 = {20f, 20f, 20f};
        float[] vx1 = {0f, 0f, 0f};
        float[] vy1 = {0f, 0f, 0f};
        float[] x2 = x1.clone(), y2 = y1.clone(), vx2 = vx1.clone(), vy2 = vy1.clone();

        PlayerContactSolver.resolve(x1, y1, vx1, vy1, 105f, 68f);
        PlayerContactSolver.resolve(x2, y2, vx2, vy2, 105f, 68f);

        assertArrayEquals(x1, x2, 0f);
        assertArrayEquals(y1, y2, 0f);
        for (int i = 0; i < x1.length; i++) {
            assertTrue(Float.isFinite(x1[i]));
            assertTrue(Float.isFinite(y1[i]));
            assertTrue(x1[i] >= 0f && x1[i] <= 105f);
            assertTrue(y1[i] >= 0f && y1[i] <= 68f);
        }
    }

    @Test public void leavesAlreadySeparatedPlayersUntouched() {
        float[] x = {5f, 8f};
        float[] y = {7f, 7f};
        float[] vx = {1.25f, -0.5f};
        float[] vy = {0.2f, 0.3f};

        PlayerContactSolver.resolve(x, y, vx, vy, 105f, 68f);

        assertArrayEquals(new float[]{5f, 8f}, x, 0f);
        assertArrayEquals(new float[]{7f, 7f}, y, 0f);
        assertArrayEquals(new float[]{1.25f, -0.5f}, vx, 0f);
        assertArrayEquals(new float[]{0.2f, 0.3f}, vy, 0f);
    }

    @Test public void rejectsMismatchedArrays() {
        try {
            PlayerContactSolver.resolve(new float[2], new float[1], new float[2], new float[2], 105f, 68f);
            fail("Expected invalid array lengths to be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("equal lengths"));
        }
    }
}
