package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class SpectatorPlayerContactsTest {
    @Test public void separatesOverlappingPlayersByPitchMetricDistance() {
        float[] x = {0.50f, 0.502f};
        float[] y = {0.50f, 0.50f};
        SpectatorPlayerContacts.resolve(x, y);
        float dx = (x[1] - x[0]) * PlayMatch.LEN;
        float dz = (y[1] - y[0]) * PlayMatch.WID;
        assertTrue((float) Math.sqrt(dx * dx + dz * dz)
                >= SpectatorPlayerContacts.MIN_CENTER_DISTANCE_METERS - 0.001f);
    }

    @Test public void coincidentPlayersRemainFiniteAndDeterministic() {
        float[] x1 = {0.5f, 0.5f, 0.5f}, y1 = {0.5f, 0.5f, 0.5f};
        float[] x2 = x1.clone(), y2 = y1.clone();
        SpectatorPlayerContacts.resolve(x1, y1);
        SpectatorPlayerContacts.resolve(x2, y2);
        assertArrayEquals(x1, x2, 0f);
        assertArrayEquals(y1, y2, 0f);
        for (int i = 0; i < x1.length; i++) {
            assertTrue(Float.isFinite(x1[i]));
            assertTrue(Float.isFinite(y1[i]));
            assertTrue(x1[i] > 0f && x1[i] < 1f);
            assertTrue(y1[i] > 0f && y1[i] < 1f);
        }
    }

    @Test public void alreadySeparatedPlayersDoNotMove() {
        float[] x = {0.10f, 0.20f}, y = {0.10f, 0.10f};
        float[] beforeX = x.clone(), beforeY = y.clone();
        SpectatorPlayerContacts.resolve(x, y);
        assertArrayEquals(beforeX, x, 0f);
        assertArrayEquals(beforeY, y, 0f);
    }
}