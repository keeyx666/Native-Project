package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class LogoFxTest {
    @Test public void strikeThenCalm() {
        float[] hit = LogoFx.fx(0.12f);
        assertEquals(1f, hit[0], 1e-6);
        assertTrue(hit[1] > 0.8f);
        assertTrue(hit[2] >= 0f);
        float[] calm = LogoFx.fx(2.0f);
        assertEquals(0f, calm[0], 1e-6);
        assertEquals(0f, calm[1], 1e-6);
        assertEquals(-1f, calm[2], 1e-6);
    }

    @Test public void flickersAndRepeats() {
        assertEquals(0f, LogoFx.fx(0.07f)[0], 1e-6);
        assertEquals(LogoFx.fx(0.12f)[0], LogoFx.fx(0.12f + LogoFx.PERIOD)[0], 1e-4);
    }
}
