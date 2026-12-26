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

    @Test public void phoneLandscapeUsesMusicSideColumnsWhenBothPanesFit() {
        // The 466dp landscape viewport from the target phone can fit the player and playlist.
        assertTrue(MusicPanelLayoutPolicy.useMusicSideColumns(1058, 476, 2.268f));
    }

    @Test public void narrowerLandscapeKeepsMusicPlaylistBelowThePlayer() {
        assertFalse(MusicPanelLayoutPolicy.useMusicSideColumns(900, 600, 2.4f));
    }

    @Test public void wideLandscapeUsesIndependentMusicColumns() {
        assertTrue(MusicPanelLayoutPolicy.useLandscapeColumns(1920, 1080, 2f));
        assertTrue(MusicPanelLayoutPolicy.useMusicSideColumns(1920, 1080, 2f));
    }

    @Test public void wideStandingsPanelNeedsSpaceForBothTableAndSidePanel() {
        assertFalse(MusicPanelLayoutPolicy.useStandingsSidePanel(1058, 476, 2.268f));
        assertFalse(MusicPanelLayoutPolicy.useStandingsSidePanel(1920, 1080, 2.4f));
        assertTrue(MusicPanelLayoutPolicy.useStandingsSidePanel(2304, 1080, 2.4f));
        assertFalse(MusicPanelLayoutPolicy.useStandingsSidePanel(1400, 2304, 2.4f));
        assertFalse(MusicPanelLayoutPolicy.useStandingsSidePanel(0, 800, 2f));
    }

    @Test public void masterLeagueDashboardNeedsWideViewportForSplitColumns() {
        assertFalse(MusicPanelLayoutPolicy.useWideDashboardColumns(1058, 476, 2.268f));
        assertFalse(MusicPanelLayoutPolicy.useWideDashboardColumns(1680, 1080, 2.4f));
        assertTrue(MusicPanelLayoutPolicy.useWideDashboardColumns(1920, 1080, 2.4f));
        assertFalse(MusicPanelLayoutPolicy.useWideDashboardColumns(1400, 2304, 2f));
        assertFalse(MusicPanelLayoutPolicy.useWideDashboardColumns(0, 800, 2f));
    }

    @Test public void legacyCalendarResultsAndSquadSplitsNeedRoomForBothPanels() {
        assertFalse(MusicPanelLayoutPolicy.useScheduleSidePanel(1058, 476, 2.268f));
        assertFalse(MusicPanelLayoutPolicy.useResultsSidePanel(1058, 476, 2.268f));
        assertFalse(MusicPanelLayoutPolicy.useSquadSidePanel(1058, 476, 2.268f));
        assertTrue(MusicPanelLayoutPolicy.useScheduleSidePanel(1600, 1000, 2.4f));
        assertTrue(MusicPanelLayoutPolicy.useResultsSidePanel(1500, 900, 2.4f));
        assertTrue(MusicPanelLayoutPolicy.useSquadSidePanel(1632, 1000, 2.4f));
        assertFalse(MusicPanelLayoutPolicy.useSquadSidePanel(1400, 2304, 2f));
    }

    @Test public void invalidDimensionsOrDensityFailClosed() {
        assertFalse(MusicPanelLayoutPolicy.useLandscapeColumns(0, 100, 2f));
        assertFalse(MusicPanelLayoutPolicy.useMusicSideColumns(100, 50, 0f));
    }
}
