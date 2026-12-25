package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class MusicOverlayLayoutPolicyTest {
    @Test public void landscapePanelStaysCompactLikeTheVideo() {
        int width = MusicOverlayLayoutPolicy.panelWidthPx(1058, true, 2.268f);
        int height = MusicOverlayLayoutPolicy.panelHeightPx(476, true, 2.268f);
        assertTrue(width < 0.33f * 1058);
        assertTrue(height < 0.90f * 476);
        assertTrue(width > 0);
        assertTrue(height > 0);
    }

    @Test public void portraitPanelLeavesMostOfTheAppVisible() {
        int width = MusicOverlayLayoutPolicy.panelWidthPx(900, false, 2.25f);
        int height = MusicOverlayLayoutPolicy.panelHeightPx(1900, false, 2.25f);
        assertEquals(Math.round(900 * .50f), width);
        assertEquals(Math.round(1900 * .66f), height);
        assertTrue(width < 0.55f * 900);
        assertTrue(height < 0.70f * 1900);
    }

    @Test public void largeWindowsRespectReadableMaximumBounds() {
        assertEquals(Math.round(420 * 2.0f),
                MusicOverlayLayoutPolicy.panelWidthPx(3000, true, 2f));
        assertEquals(Math.round(680 * 2.0f),
                MusicOverlayLayoutPolicy.panelHeightPx(3000, true, 2f));
    }

    @Test public void panelNeverExceedsSafeViewport() {
        int width = MusicOverlayLayoutPolicy.panelWidthPx(120, true, 2f);
        int height = MusicOverlayLayoutPolicy.panelHeightPx(90, true, 2f);
        assertTrue(width > 0 && width <= 120);
        assertTrue(height > 0 && height <= 90);
        assertEquals(Math.round(120 * .31f), width);
        assertEquals(Math.round(90 * .88f), height);
    }

    @Test public void opacityHonorsVipGlassTransparency() {
        assertEquals(255, MusicOverlayLayoutPolicy.panelOpacityAlpha(false, 85));
        assertEquals(255, MusicOverlayLayoutPolicy.panelOpacityAlpha(true, 0));
        assertEquals(140, MusicOverlayLayoutPolicy.panelOpacityAlpha(true, 45));
        assertEquals(38, MusicOverlayLayoutPolicy.panelOpacityAlpha(true, 85));
        assertEquals(255, MusicOverlayLayoutPolicy.panelOpacityAlpha(true, -25));
    }

    @Test public void invalidSizesFailClosed() {
        assertEquals(1, MusicOverlayLayoutPolicy.panelWidthPx(0, true, 2f));
        assertEquals(1, MusicOverlayLayoutPolicy.panelHeightPx(500, false, 0f));
    }
}
