package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class OverlayLayoutBoundsPolicyTest {
    @Test public void regularDialogUsesPreferredSizeWithoutExceedingViewport() {
        assertEquals(520, OverlayLayoutBoundsPolicy.fitDimensionPx(1080, 28, 520, 200));
        assertEquals(332, OverlayLayoutBoundsPolicy.fitDimensionPx(360, 28, 520, 200));
    }

    @Test public void compactAndSplitScreenDialogCanShrinkBelowPreferredMinimum() {
        assertEquals(188, OverlayLayoutBoundsPolicy.fitDimensionPx(216, 28, 520, 200));
        assertEquals(156, OverlayLayoutBoundsPolicy.fitDimensionPx(180, 24, 620, 160));
    }

    @Test public void panelNeverExceedsSafeHeightAfterInsetsAndDockMargins() {
        assertEquals(640, OverlayLayoutBoundsPolicy.fitDimensionPx(800, 146, 640, 180));
        assertEquals(180, OverlayLayoutBoundsPolicy.fitDimensionPx(250, 70, 180, 180));
        assertEquals(100, OverlayLayoutBoundsPolicy.fitDimensionPx(100, 0, 180, 180));
    }

    @Test public void keyboardAndCompactViewportAlwaysOverridePreferredPanelHeight() {
        assertEquals(208, OverlayLayoutBoundsPolicy.fitDimensionPx(640, 432, 640, 1));
        assertEquals(22, OverlayLayoutBoundsPolicy.fitDimensionPx(360, 338, 640, 1));
        assertEquals(1, OverlayLayoutBoundsPolicy.fitDimensionPx(300, 400, 640, 1));
    }

    @Test public void rotatedViewportClampsAnPreviouslyLargerPanel() {
        assertEquals(264, OverlayLayoutBoundsPolicy.fitDimensionPx(420, 156, 640, 1));
    }

    @Test public void invalidAndOversizedInsetsFailSafely() {
        assertEquals(1, OverlayLayoutBoundsPolicy.fitDimensionPx(0, 0, 520, 200));
        assertEquals(1, OverlayLayoutBoundsPolicy.fitDimensionPx(100, 120, 520, 200));
    }
}
