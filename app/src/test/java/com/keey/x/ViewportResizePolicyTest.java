package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ViewportResizePolicyTest {
    @Test public void significantWidthChangesAlwaysReflowEvenWhileImeIsVisible() {
        assertTrue(ViewportResizePolicy.requiresLayoutReflow(1200, 700, 900, 700, 48, true));
    }

    @Test public void imeOnlyHeightChangesDoNotRebuildThePage() {
        assertFalse(ViewportResizePolicy.requiresLayoutReflow(1200, 700, 1200, 360, 48, true));
    }

    @Test public void stableHeightResizeReflowsAfterImeCloses() {
        assertTrue(ViewportResizePolicy.requiresLayoutReflow(1200, 700, 1200, 360, 48, false));
    }

    @Test public void changesBelowThresholdDoNotReflow() {
        assertFalse(ViewportResizePolicy.requiresLayoutReflow(1200, 700, 1230, 720, 48, false));
    }

    @Test public void invalidMeasurementsFailClosed() {
        assertFalse(ViewportResizePolicy.requiresLayoutReflow(0, 700, 900, 700, 48, false));
        assertFalse(ViewportResizePolicy.requiresLayoutReflow(1200, 700, 0, 700, 48, false));
    }
}
