package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class MusicPanelLayoutPolicyTest {
    @Test public void portraitDoesNotUseLandscapeGridsOrMusicColumns() {
        assertFalse(MusicPanelLayoutPolicy.useLandscapeColumns(900, 1600, 2f));
        assertFalse(MusicPanelLayoutPolicy.useMusicSideColumns(900, 1600, 2f));
    }

    @Test public void narrowLandscapeWindowKeepsStackedGameLayout() {
        assertFalse(MusicPanelLayoutPolicy.useLandscapeColumns(800, 700, 2.5f));
    }

    @Test public void phoneLandscapeUsesResponsiveGameColumns() {
        // A usable 380dp landscape content viewport after subtracting the navigation rail.
        assertTrue(MusicPanelLayoutPolicy.useLandscapeColumns(950, 700, 2.5f));
    }

    @Test public void phoneLandscapeKeepsMusicPlaylistBelowThePlayer() {
        // The same 466dp phone viewport is wide enough for game grids, not two music panes.
        assertFalse(MusicPanelLayoutPolicy.useMusicSideColumns(1058, 476, 2.268f));
    }

    @Test public void wideLandscapeUsesIndependentMusicColumns() {
        assertTrue(MusicPanelLayoutPolicy.useLandscapeColumns(1920, 1080, 2f));
        assertTrue(MusicPanelLayoutPolicy.useMusicSideColumns(1920, 1080, 2f));
    }

    @Test public void invalidDimensionsOrDensityFailClosed() {
        assertFalse(MusicPanelLayoutPolicy.useLandscapeColumns(0, 100, 2f));
        assertFalse(MusicPanelLayoutPolicy.useMusicSideColumns(100, 50, 0f));
    }
}
