package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class SpectatorPlayerContactsTest {
    @Test public void separatesOverlappingNormalizedPlayersByPitchMetricDistance() {
        float[] x = {0.50f, 0.502f};
        float[] y = {0.50f, 0.50f};
        SpectatorPlayerContacts.resolveNormalized(x, y);
        assertMinDistance(x, y, PlayMatch.LEN, PlayMatch.WID);
    }

    @Test public void coincidentNormalizedPlayersRemainFiniteAndDeterministic() {
        float[] x1 = {0.5f, 0.5f, 0.5f}, y1 = {0.5f, 0.5f, 0.5f};
        float[] x2 = x1.clone(), y2 = y1.clone();
        SpectatorPlayerContacts.resolveNormalized(x1, y1);
        SpectatorPlayerContacts.resolveNormalized(x2, y2);
        assertArrayEquals(x1, x2, 0f);
        assertArrayEquals(y1, y2, 0f);
        for (int i = 0; i < x1.length; i++) {
            assertTrue(Float.isFinite(x1[i]));
            assertTrue(Float.isFinite(y1[i]));
            assertTrue(x1[i] > 0f && x1[i] < 1f);
            assertTrue(y1[i] > 0f && y1[i] < 1f);
        }
    }

    @Test public void alreadySeparatedNormalizedPlayersDoNotMove() {
        float[] x = {0.10f, 0.20f}, y = {0.10f, 0.10f};
        float[] beforeX = x.clone(), beforeY = y.clone();
        SpectatorPlayerContacts.resolveNormalized(x, y);
        assertArrayEquals(beforeX, x, 0f);
        assertArrayEquals(beforeY, y, 0f);
    }

    @Test public void metreCoordinatesResolveContactAndRemoveOnlyInwardVelocity() {
        float[] x = {20f, 20.2f}, z = {20f, 20f};
        float[] vx = {2f, -2f}, vz = {0.4f, 0.4f};
        SpectatorPlayerContacts.resolveMeters(x, z, vx, vz);
        assertEquals(0f, vx[0], 0.0001f);
        assertEquals(0f, vx[1], 0.0001f);
        assertEquals(0.4f, vz[0], 0.0001f);
        assertEquals(0.4f, vz[1], 0.0001f);
        assertMinDistance(x, z, 1f, 1f);
    }

    @Test public void rejectsMismatchedVelocityArrays() {
        try {
            SpectatorPlayerContacts.resolveMeters(new float[2], new float[2], new float[1], new float[2]);
            fail("Expected invalid velocity array lengths to be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("velocity arrays"));
        }
    }


    @Test public void bodyContactDissipatesOnlyLimitedTangentialVelocity() {
        float[] x = {20f, 20.2f}, z = {20f, 20f};
        float[] vx = {2f, -2f}, vz = {3f, -3f};
        SpectatorPlayerContacts.resolveMeters(x, z, vx, vz);

        assertEquals(0f, vx[0], 0.0001f);
        assertEquals(0f, vx[1], 0.0001f);
        assertTrue("contact friction should reduce tangential slip", vz[0] < 3f && vz[1] > -3f);
        assertEquals(vz[0], -vz[1], 0.0001f);
        assertMinDistance(x, z, 1f, 1f);
    }

    @Test public void boundaryAwareSolverPushesTheUnpinnedPlayerOutOfOverlap() {
        float[] x = {0.31f, 0.50f}, z = {34f, 34f};
        float[] vx = {0f, 0f}, vz = {0f, 0f};
        SpectatorPlayerContacts.resolveMeters(x, z, vx, vz);

        assertEquals(0.31f, x[0], 0.0001f);
        assertTrue("the free player should absorb the remaining correction", x[1] > 0.92f);
        assertMinDistance(x, z, 1f, 1f);
    }

    private static void assertMinDistance(float[] x, float[] y, float sx, float sy) {
        float dx = (x[1] - x[0]) * sx;
        float dz = (y[1] - y[0]) * sy;
        assertTrue((float) Math.sqrt(dx * dx + dz * dz)
                >= SpectatorPlayerContacts.MIN_CENTER_DISTANCE_METERS - 0.001f);
    }
}