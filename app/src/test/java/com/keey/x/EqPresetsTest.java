package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class EqPresetsTest {
    @Test public void flatIsFirstAndMatches() {
        assertEquals(0, EqPresets.match(new int[5]));
    }

    @Test public void everyPresetMatchesItself() {
        for (int i = 0; i < EqPresets.CUSTOM; i++) assertEquals(i, EqPresets.match(EqPresets.preset(i)));
    }

    @Test public void unknownCurveIsCustom() {
        assertEquals(EqPresets.CUSTOM, EqPresets.match(new int[]{1, 2, 3, 4, 5}));
        assertEquals(EqPresets.CUSTOM, EqPresets.match(null));
    }

    @Test public void clampsAndRoundTrips() {
        assertEquals(12, EqPresets.clampDb(99));
        assertEquals(-12, EqPresets.clampDb(-99));
        int[] g = {3, -4, 0, 12, -12};
        assertArrayEquals(g, EqPresets.decode(EqPresets.encode(g)));
        assertArrayEquals(new int[]{12, -12, 0, 0, 0}, EqPresets.decode("50,-50"));
        assertArrayEquals(new int[5], EqPresets.decode("x,,y"));
    }

    @Test public void mapsToFiveStandardDeviceBands() {
        int[] dev = {60, 230, 910, 3600, 14000};
        assertArrayEquals(new int[]{6, 4, 0, -1, -2}, EqPresets.toDevice(dev, EqPresets.preset(1)));
    }

    @Test public void mapsToFewerDeviceBands() {
        int[] dev = {100, 1000, 8000};
        assertEquals(0, EqPresets.nearestBand(dev, 0));
        assertEquals(2, EqPresets.nearestBand(dev, 4));
        int[] out = EqPresets.toDevice(dev, new int[]{6, 4, 0, 4, 6});
        assertEquals(3, out.length);
        assertEquals(5, out[0]);
        assertEquals(0, out[1]);
        assertEquals(5, out[2]);
    }
}
