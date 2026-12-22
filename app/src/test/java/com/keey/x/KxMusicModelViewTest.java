package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class KxMusicModelViewTest {
    @Test public void cassetteReelsDoNotAnimateForFreeUsers() {
        assertFalse(KxMusicModelView.shouldAnimateCassetteReels(true, false));
    }

    @Test public void cassetteReelsAnimateForVipDuringPlayback() {
        assertTrue(KxMusicModelView.shouldAnimateCassetteReels(true, true));
    }

    @Test public void cassetteReelsStopWhenPlaybackIsPaused() {
        assertFalse(KxMusicModelView.shouldAnimateCassetteReels(false, true));
    }
}
