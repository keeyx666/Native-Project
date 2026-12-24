package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class MusicOverlayPositionPolicyTest {
    @Test public void matchesIndexVisiblePartAndDockEdges() {
        int hidden = MusicOverlayPositionPolicy.hiddenPixels(44, 88);
        assertEquals(5, hidden);
        assertEquals(0, MusicOverlayPositionPolicy.hiddenPixels(44, 100));
        assertEquals(-5, MusicOverlayPositionPolicy.dockX(360, 44, hidden, false));
        assertEquals(321, MusicOverlayPositionPolicy.dockX(360, 44, hidden, true));
        assertEquals(0, MusicOverlayPositionPolicy.dockX(360, 44, 0, false));
        assertEquals(316, MusicOverlayPositionPolicy.dockX(360, 44, 0, true));
    }

    @Test public void matchesIndexDefaultVerticalPlacementAndViewportClamp() {
        assertEquals(610, MusicOverlayPositionPolicy.defaultTop(800, 22));
        assertEquals(4, MusicOverlayPositionPolicy.clampTop(-50, 800, 44));
        assertEquals(752, MusicOverlayPositionPolicy.clampTop(900, 800, 44));
    }
}
