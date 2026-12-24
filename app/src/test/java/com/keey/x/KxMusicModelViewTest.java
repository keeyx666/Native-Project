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

    @Test public void exposesExactlyTheFiveReferenceModels() {
        assertArrayEquals(new String[]{"vinyl", "deck", "reel", "cd", "spectrum"},
                KxMusicModelView.IDS);
        assertArrayEquals(new String[]{"Vinyl", "Deck", "Reel", "CD", "Spectrum"},
                KxMusicModelView.LABELS);
    }

    @Test public void migratesLegacyAndUnknownModelsToVinyl() {
        assertEquals("vinyl", KxMusicModelView.normalizeModelId("cassette"));
        assertEquals("vinyl", KxMusicModelView.normalizeModelId("minimal"));
        assertEquals("vinyl", KxMusicModelView.normalizeModelId("unknown"));
        assertEquals("vinyl", KxMusicModelView.normalizeModelId(null));
    }
}
