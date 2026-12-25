package com.keey.x;

import android.media.AudioManager;
import org.junit.Test;
import static org.junit.Assert.*;

public class MusicAudioFocusPolicyTest {
    @Test public void everyExternalFocusLossPausesWithoutAutomaticResume() {
        assertTrue(MusicAudioFocusPolicy.shouldPauseWithoutResume(AudioManager.AUDIOFOCUS_LOSS));
        assertTrue(MusicAudioFocusPolicy.shouldPauseWithoutResume(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT));
        assertTrue(MusicAudioFocusPolicy.shouldPauseWithoutResume(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK));
    }

    @Test public void focusGainIsNotTreatedAsALoss() {
        assertFalse(MusicAudioFocusPolicy.shouldPauseWithoutResume(AudioManager.AUDIOFOCUS_GAIN));
    }
}
