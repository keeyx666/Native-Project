package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class MusicOverlayProgressPolicyTest {
    @Test public void mapsTimelineToSlider() {
        assertEquals(0, MusicOverlayProgressPolicy.toPermille(0, 1000));
        assertEquals(250, MusicOverlayProgressPolicy.toPermille(250, 1000));
        assertEquals(1000, MusicOverlayProgressPolicy.toPermille(1000, 1000));
    }

    @Test public void clampsInvalidPositionsAndUnknownDurations() {
        assertEquals(0, MusicOverlayProgressPolicy.toPermille(-20, 1000));
        assertEquals(1000, MusicOverlayProgressPolicy.toPermille(1200, 1000));
        assertEquals(0, MusicOverlayProgressPolicy.toPermille(250, 0));
        assertEquals(0, MusicOverlayProgressPolicy.toPermille(250, -1));
    }

    @Test public void pendingSeekRemainsVisibleUntilPlayerConfirmsIt() {
        assertEquals(42000, MusicOverlayProgressPolicy.displayedPositionMs(8000, 42000));
        assertEquals(8000, MusicOverlayProgressPolicy.displayedPositionMs(8000, -1));
        assertEquals(0, MusicOverlayProgressPolicy.displayedPositionMs(-8, -1));
    }

    @Test public void seekTargetIsBoundedToTrackDuration() {
        assertEquals(0, MusicOverlayProgressPolicy.clampSeekPositionMs(-10, 1000));
        assertEquals(500, MusicOverlayProgressPolicy.clampSeekPositionMs(500, 1000));
        assertEquals(1000, MusicOverlayProgressPolicy.clampSeekPositionMs(1500, 1000));
        assertEquals(500, MusicOverlayProgressPolicy.clampSeekPositionMs(500, -1));
    }

    @Test public void staleSeekCompletionDoesNotClearNewerSeekTarget() {
        assertFalse(MusicOverlayProgressPolicy.seekCompleted(12000, 98000));
        assertTrue(MusicOverlayProgressPolicy.seekCompleted(98000, 98000));
        assertTrue(MusicOverlayProgressPolicy.seekCompleted(99000, 98000));
        assertFalse(MusicOverlayProgressPolicy.seekCompleted(-1, 98000));
        assertFalse(MusicOverlayProgressPolicy.seekCompleted(98000, -1));
    }

    @Test public void seekIsDisabledUntilDurationIsKnown() {
        assertFalse(MusicOverlayProgressPolicy.canSeek(0));
        assertFalse(MusicOverlayProgressPolicy.canSeek(-1));
        assertTrue(MusicOverlayProgressPolicy.canSeek(1));
    }
}
