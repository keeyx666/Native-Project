package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class MusicPanelLayoutPolicyTest {
    @Test public void portraitAlwaysUsesStackedLayout() {
        assertFalse(MusicPanelLayoutPolicy.useLandscapeColumns(900, 1600, 2f));
    }

    @Test public void compactLandscapePhoneUsesStackedLayout() {
        assertFalse(MusicPanelLayoutPolicy.useLandscapeColumns(1000, 500, 2.5f));
    }

    @Test public void wideLandscapeUsesIndependentColumns() {
        assertTrue(MusicPanelLayoutPolicy.useLandscapeColumns(1920, 1080, 2f));
    }

    @Test public void invalidDimensionsOrDensityFailClosed() {
        assertFalse(MusicPanelLayoutPolicy.useLandscapeColumns(0, 100, 2f));
        assertFalse(MusicPanelLayoutPolicy.useLandscapeColumns(100, 50, 0f));
    }
}
