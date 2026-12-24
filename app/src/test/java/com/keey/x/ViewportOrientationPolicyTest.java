package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ViewportOrientationPolicyTest {
    @Test public void landscapeViewportOverridesStalePortraitConfiguration() {
        assertTrue(ViewportOrientationPolicy.isLandscape(2400, 1080, false));
    }

    @Test public void portraitViewportOverridesStaleLandscapeConfiguration() {
        assertFalse(ViewportOrientationPolicy.isLandscape(1080, 2400, true));
    }

    @Test public void invalidViewportFallsBackToConfiguration() {
        assertTrue(ViewportOrientationPolicy.isLandscape(0, 0, true));
        assertFalse(ViewportOrientationPolicy.isLandscape(-1, 0, false));
    }

    @Test public void squareViewportFallsBackToConfiguration() {
        assertTrue(ViewportOrientationPolicy.isLandscape(1000, 1000, true));
        assertFalse(ViewportOrientationPolicy.isLandscape(1000, 1000, false));
    }
}
