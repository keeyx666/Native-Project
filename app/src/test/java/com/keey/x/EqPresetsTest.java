package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class EqPresetsTest {
    @Test public void flatPresetIsSafeNeutralDefaultForNewProfiles() {
        int[] flat = EqPresets.preset(0);
        assertArrayEquals(new int[]{0, 0, 0, 0, 0}, flat);
        assertEquals(0, EqPresets.match(flat));
    }

    @Test public void everyNamedPresetRoundTripsThroughMatch() {
        for (int i = 0; i < EqPresets.CUSTOM; i++) {
            int[] values = EqPresets.preset(i);
            assertEquals(i, EqPresets.match(values));
            assertEquals(EqPresets.BANDS, values.length);
        }
    }

    @Test public void customGainIsRecognizedAndClamped() {
        int[] gains = {-99, -4, 0, 7, 99};
        String encoded = EqPresets.encode(gains);
        assertArrayEquals(new int[]{-12, -4, 0, 7, 12}, EqPresets.decode(encoded));
        assertEquals(EqPresets.CUSTOM, EqPresets.match(EqPresets.decode(encoded)));
    }

    @Test public void decodeHandlesMissingAndMalformedValuesSafely() {
        assertArrayEquals(new int[EqPresets.BANDS], EqPresets.decode(null));
        assertArrayEquals(new int[]{3, 0, -2, 0, 0}, EqPresets.decode("3,broken,-2"));
    }

    @Test public void fiveBandDeviceMappingPreservesAuthoredPoints() {
        int[] mapped = EqPresets.toDevice(
                new int[]{60, 230, 910, 3600, 14000}, new int[]{6, 3, -3, 0, 0});
        assertEquals(5, mapped.length);
        assertArrayEquals(new int[]{6, 3, -3, 0, 0}, mapped);
    }

    @Test public void multiBandDeviceGetsInterpolatedGainOnEveryBand() {
        int[] mapped = EqPresets.toDevice(
                new int[]{31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000},
                new int[]{0, 6, 0, -6, 0});
        assertArrayEquals(new int[]{0, 0, 3, 6, 3, 0, -3, -6, -2, 0}, mapped);
    }

    @Test public void nullOrEmptyDeviceBandsAreSafe() {
        assertArrayEquals(new int[0], EqPresets.toDevice(null, new int[]{0, 0, 0, 0, 0}));
        assertArrayEquals(new int[0], EqPresets.toDevice(new int[0], new int[]{0, 0, 0, 0, 0}));
    }

    @Test public void dbClampRespectsDeviceIndependentLimits() {
        assertEquals(-12, EqPresets.clampDb(-40));
        assertEquals(12, EqPresets.clampDb(40));
        assertEquals(0, EqPresets.clampDb(0));
    }
}
