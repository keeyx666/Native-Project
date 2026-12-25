package com.keey.x;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class KxDesignSystemTest {
    @Test public void responsiveGridNeverCreatesZeroOrExcessColumns() {
        assertEquals(1, KxDesignSystem.gridColumns(0, 220, 4));
        assertEquals(1, KxDesignSystem.gridColumns(180, 220, 4));
        assertEquals(2, KxDesignSystem.gridColumns(480, 220, 4));
        assertEquals(3, KxDesignSystem.gridColumns(760, 220, 4));
        assertEquals(4, KxDesignSystem.gridColumns(1400, 220, 4));
        assertEquals(1, KxDesignSystem.gridColumns(1200, 0, 4));
        assertEquals(1, KxDesignSystem.gridColumns(1200, 220, 0));
    }

    @Test public void pagePaddingFollowsAvailableContentWidthAndOrientation() {
        assertEquals(KxDesignSystem.PAGE_GUTTER,
                KxDesignSystem.pageHorizontalPaddingDp(false, 390));
        assertEquals(KxDesignSystem.PAGE_GUTTER_WIDE,
                KxDesignSystem.pageHorizontalPaddingDp(false, 600));
        assertEquals(KxDesignSystem.PAGE_GUTTER,
                KxDesignSystem.pageHorizontalPaddingDp(true, 760));
        assertEquals(KxDesignSystem.PAGE_GUTTER_WIDE,
                KxDesignSystem.pageHorizontalPaddingDp(true, 900));
        assertEquals(KxDesignSystem.PAGE_GUTTER,
                KxDesignSystem.pageHorizontalPaddingDp(true, -1));
    }

    @Test public void usableWidthSubtractsOnlyNonNegativeRailsAndInsets() {
        assertEquals(690, KxDesignSystem.usableContentWidthDp(800, 86, 24));
        assertEquals(800, KxDesignSystem.usableContentWidthDp(800, -10, -20));
        assertEquals(1, KxDesignSystem.usableContentWidthDp(100, 200, 40));
        assertEquals(1, KxDesignSystem.usableContentWidthDp(-20, 0, 0));
    }
}
