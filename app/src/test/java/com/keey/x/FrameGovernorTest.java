package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class FrameGovernorTest {
    private static void feed(FrameGovernor g, int n, long ns) { for (int i = 0; i < n; i++) g.add(ns); }

    @Test public void smoothSixtyNeverDegrades() {
        FrameGovernor g = new FrameGovernor();
        feed(g, 500, 16_700_000L);
        assertFalse(g.shouldDegrade());
        assertTrue(g.windowDone());
    }

    @Test public void stableThirtyFiveFpsIsNotJank() {
        FrameGovernor g = new FrameGovernor();
        feed(g, 120, 27_000_000L);
        assertFalse(g.shouldDegrade());
    }

    @Test public void sustainedSlowFramesDegrade() {
        FrameGovernor g = new FrameGovernor();
        feed(g, 120, 50_000_000L);
        assertTrue(g.shouldDegrade());
        g.reset();
        assertFalse(g.shouldDegrade());
    }

    @Test public void needsFullWindowAndIgnoresPauses() {
        FrameGovernor g = new FrameGovernor();
        feed(g, 60, 50_000_000L);
        assertFalse(g.shouldDegrade());
        feed(g, 100, 900_000_000L);   // jeda panjang tidak dihitung
        assertFalse(g.shouldDegrade());
        feed(g, 60, 50_000_000L);
        assertTrue(g.shouldDegrade());
    }

    @Test public void occasionalHitchesTolerated() {
        FrameGovernor g = new FrameGovernor();
        for (int i = 0; i < 120; i++) g.add(i % 10 == 0 ? 60_000_000L : 16_700_000L);
        assertFalse(g.shouldDegrade());
    }
    @Test public void highRefreshTargetUsesTighterFrameBudget() {
        FrameGovernor g = new FrameGovernor();
        g.setTargetFps(120f);
        feed(g, 120, 16_700_000L);
        assertTrue(g.shouldDegrade());
    }

    @Test public void thirtyFpsTargetAllowsItsLongerFrameBudget() {
        FrameGovernor g = new FrameGovernor();
        g.setTargetFps(30f);
        feed(g, 120, 27_000_000L);
        assertFalse(g.shouldDegrade());
    }
}
