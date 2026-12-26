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
        assertEquals(1, UiLayoutPolicy.dashboardGridColumns(400, 1f, true));
        assertEquals(2, UiLayoutPolicy.dashboardGridColumns(700, 1f, true));
        assertEquals(3, UiLayoutPolicy.dashboardGridColumns(900, 1f, true));
        assertEquals(4, UiLayoutPolicy.dashboardGridColumns(1200, 1f, true));
    }

    @Test public void attributeEditorGridKeepsTouchTargetsReadable() {
        assertEquals(2, UiLayoutPolicy.attributeGridColumns(400, 1f));
        assertEquals(2, UiLayoutPolicy.attributeGridColumns(1198, 3f));
        assertEquals(3, UiLayoutPolicy.attributeGridColumns(1440, 3f));
        assertEquals(4, UiLayoutPolicy.attributeGridColumns(2700, 3f));
        assertEquals(2, UiLayoutPolicy.attributeGridColumns(0, 1f));
        assertEquals(2, UiLayoutPolicy.attributeGridColumns(800, 0f));
    }

    @Test public void sharedPanelGridWrapsInsteadOfCompressing() {
        assertEquals(1, UiLayoutPolicy.gridColumns(430, 1f, true));
        assertEquals(2, UiLayoutPolicy.gridColumns(700, 1f, true));
        assertEquals(3, UiLayoutPolicy.gridColumns(900, 1f, true));
        assertEquals(4, UiLayoutPolicy.gridColumns(1200, 1f, true));
        assertEquals(1, UiLayoutPolicy.gridColumns(1200, 1f, false));
    }
}
