package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class PlaybackModePolicyTest {
    @Test public void normalStopsAfterLastTrack() {
        assertFalse(PlaybackModePolicy.shouldAdvanceAfterCompletion(MusicPlaybackService.MODE_NORMAL, 2, 3));
        assertTrue(PlaybackModePolicy.shouldAdvanceAfterCompletion(MusicPlaybackService.MODE_NORMAL, 1, 3));
    }
    @Test public void repeatAndShuffleContinueAfterLastTrack() {
        assertTrue(PlaybackModePolicy.shouldAdvanceAfterCompletion(MusicPlaybackService.MODE_REPEAT, 2, 3));
        assertTrue(PlaybackModePolicy.shouldAdvanceAfterCompletion(MusicPlaybackService.MODE_SHUFFLE, 2, 3));
    }
    @Test public void normalDoesNotLoopForeverOnUnreadableLastTrack() {
        assertFalse(PlaybackModePolicy.shouldAdvanceAfterFailure(MusicPlaybackService.MODE_NORMAL, 2, 3));
        assertTrue(PlaybackModePolicy.shouldAdvanceAfterFailure(MusicPlaybackService.MODE_NORMAL, 0, 3));
    }
    @Test public void manualNextRespectsModeBoundary() {
        assertFalse(PlaybackModePolicy.shouldAdvanceManually(MusicPlaybackService.MODE_NORMAL, 2, 3));
        assertTrue(PlaybackModePolicy.shouldAdvanceManually(MusicPlaybackService.MODE_REPEAT, 2, 3));
        assertTrue(PlaybackModePolicy.shouldAdvanceManually(MusicPlaybackService.MODE_SHUFFLE, 2, 3));
    }
    @Test public void previousAtFirstTrackOnlyWrapsInLoopModes() {
        assertEquals(0, PlaybackModePolicy.previousIndex(MusicPlaybackService.MODE_NORMAL, 0, 3));
        assertEquals(2, PlaybackModePolicy.previousIndex(MusicPlaybackService.MODE_REPEAT, 0, 3));
        assertEquals(2, PlaybackModePolicy.previousIndex(MusicPlaybackService.MODE_SHUFFLE, 0, 3));
    }
    @Test public void invalidQueueOrIndexStopsSafely() {
        assertFalse(PlaybackModePolicy.shouldAdvanceManually(MusicPlaybackService.MODE_REPEAT, 0, 0));
        assertEquals(-1, PlaybackModePolicy.previousIndex(MusicPlaybackService.MODE_NORMAL, 4, 3));
    }
}
