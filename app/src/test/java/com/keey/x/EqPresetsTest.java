package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class EqPresetsTest {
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

    @Test public void deviceBandMappingUsesNearestFrequency() {
        int[] mapped = EqPresets.toDevice(new int[]{60, 1000, 10000}, new int[]{6, 3, -3, 0, 0});
        assertEquals(3, mapped.length);
        assertEquals(6, mapped[0]);
        assertEquals(3, mapped[1]);
        assertEquals(-2, mapped[2]);
    }

    @Test public void dbClampRespectsDeviceIndependentLimits() {
        assertEquals(-12, EqPresets.clampDb(-40));
        assertEquals(12, EqPresets.clampDb(40));
        assertEquals(0, EqPresets.clampDb(0));
    }
}
