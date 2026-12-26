package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class UiLayoutPolicyTest {
    @Test public void twoColumnsNeedEnoughWidth() {
        assertTrue(UiLayoutPolicy.useColumns(800, 1f, 2));
        assertFalse(UiLayoutPolicy.useColumns(420, 1f, 2));
    }

    @Test public void fiveColumnsDoNotCollapseIntoNarrowCards() {
        assertFalse(UiLayoutPolicy.useColumns(900, 1f, 5));
        assertTrue(UiLayoutPolicy.useColumns(1400, 1f, 5));
    }

    @Test public void actionGridUsesTwoColumnsOnCompactPhones() {
        assertEquals(2, UiLayoutPolicy.actionColumns(400, 1f));
        assertEquals(4, UiLayoutPolicy.actionColumns(600, 1f));
    }

    @Test public void dashboardGridAdaptsToOrientationAndWidth() {
        assertEquals(2, UiLayoutPolicy.dashboardGridColumns(1200, 1f, false));
        assertEquals(1, UiLayoutPolicy.dashboardGridColumns(320, 1f, false));
        assertEquals(1, UiLayoutPolicy.dashboardGridColumns(360, 1f, false));
        assertEquals(2, UiLayoutPolicy.dashboardGridColumns(390, 1f, false));
        assertEquals(2, UiLayoutPolicy.dashboardGridColumns(780, 2f, false));
        assertEquals(1, UiLayoutPolicy.dashboardGridColumns(400, 1f, true));
        assertEquals(2, UiLayoutPolicy.dashboardGridColumns(700, 1f, true));
        assertEquals(3, UiLayoutPolicy.dashboardGridColumns(900, 1f, true));
        assertEquals(4, UiLayoutPolicy.dashboardGridColumns(1200, 1f, true));
        assertEquals(1, UiLayoutPolicy.dashboardGridColumns(0, 1f, false));
        assertEquals(1, UiLayoutPolicy.dashboardGridColumns(400, 0f, false));
    }

    @Test public void sharedPanelGridWrapsInsteadOfCompressing() {
        assertEquals(1, UiLayoutPolicy.gridColumns(430, 1f, true));
        assertEquals(2, UiLayoutPolicy.gridColumns(700, 1f, true));
        assertEquals(3, UiLayoutPolicy.gridColumns(900, 1f, true));
        assertEquals(4, UiLayoutPolicy.gridColumns(1200, 1f, true));
        assertEquals(1, UiLayoutPolicy.gridColumns(1200, 1f, false));
    }
}
