package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class MusicOverlayUpdatePolicyTest {
    @Test public void standalonePanelUpdatesWithoutFloatingDisc() {
        assertTrue(MusicOverlayUpdatePolicy.shouldRun(true, false, true, false));
    }

    @Test public void installedDiscUpdatesWhilePanelIsClosed() {
        assertTrue(MusicOverlayUpdatePolicy.shouldRun(true, true, false, false));
    }

    @Test public void detachedClosedOverlayDoesNotPoll() {
        assertFalse(MusicOverlayUpdatePolicy.shouldRun(true, false, false, false));
    }

    @Test public void backgroundedPanelStopsUiPolling() {
        assertFalse(MusicOverlayUpdatePolicy.shouldRun(false, false, true, false));
    }

    @Test public void finishingActivityStopsUiPolling() {
        assertFalse(MusicOverlayUpdatePolicy.shouldRun(true, false, true, true));
    }
}
