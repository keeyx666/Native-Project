package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class FrameRatePolicyTest {
    @Test public void pocoX3NfcUsesConservativeMediumTierProfile() {
        assertTrue(KxPerf.isMidTierDevice("surya"));
        assertTrue(KxPerf.isMidTierDevice("SURYA"));
        assertFalse(KxPerf.isMidTierDevice("vayu"));
        assertFalse(KxPerf.isMidTierDevice("karna"));
        assertFalse(KxPerf.isMidTierDevice(null));
    }
    @Test public void highTierFollowsAvailablePanelRefresh() {
        assertEquals(60f, FrameRatePolicy.targetFps(60f, KxPerf.HIGH, true), 0f);
        assertEquals(90f, FrameRatePolicy.targetFps(90f, KxPerf.HIGH, true), 0f);
        assertEquals(120f, FrameRatePolicy.targetFps(120f, KxPerf.HIGH, true), 0f);
    }
    @Test public void mediumTierTargetsSixtyForMatchAndUi() {
        for (boolean match : new boolean[]{true, false}) {
            assertEquals(60f, FrameRatePolicy.targetFps(60f, KxPerf.MID, match), 0f);
            assertEquals(60f, FrameRatePolicy.targetFps(90f, KxPerf.MID, match), 0f);
            assertEquals(60f, FrameRatePolicy.targetFps(120f, KxPerf.MID, match), 0f);
            assertEquals(60f, FrameRatePolicy.targetFps(144f, KxPerf.MID, match), 0f);
        }
    }
    @Test public void lowTierTargetsThirtyAndRespectsLowerRefreshPanels() {
        assertEquals(30f, FrameRatePolicy.targetFps(60f, KxPerf.LOW, true), 0f);
        assertEquals(30f, FrameRatePolicy.targetFps(90f, KxPerf.LOW, true), 0f);
        assertEquals(30f, FrameRatePolicy.targetFps(120f, KxPerf.LOW, true), 0f);
        assertEquals(24f, FrameRatePolicy.targetFps(24f, KxPerf.LOW, true), 0f);
        assertEquals(24f, FrameRatePolicy.targetFps(60f, KxPerf.LOW, false), 0f);
    }
    @Test public void delayIsNativeVsyncOrTargetInterval() {
        assertEquals(0, FrameRatePolicy.frameGapMs(120f, KxPerf.HIGH, true));
        assertEquals(17, FrameRatePolicy.frameGapMs(120f, KxPerf.MID, true));
        assertEquals(17, FrameRatePolicy.frameGapMs(120f, KxPerf.MID, false));
        assertEquals(33, FrameRatePolicy.frameGapMs(120f, KxPerf.LOW, true));
    }
    @Test public void invalidRefreshFallsBackToSixty() {
        assertEquals(60f, FrameRatePolicy.targetFps(Float.NaN, KxPerf.HIGH, true), 0f);
        assertEquals(0, FrameRatePolicy.frameGapMs(0f, KxPerf.HIGH, true));
    }
}
