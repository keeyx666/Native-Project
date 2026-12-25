package com.keey.x;

import android.media.AudioManager;
import org.junit.Test;
import static org.junit.Assert.*;

public class MusicAudioFocusPolicyTest {
    @Test public void permanentFocusLossPausesButPreservesPlayIntent() {
        assertTrue(MusicAudioFocusPolicy.shouldPauseForInterruption(AudioManager.AUDIOFOCUS_LOSS));
        assertTrue(MusicAudioFocusPolicy.shouldPreservePlaybackIntent(AudioManager.AUDIOFOCUS_LOSS));
        assertFalse(MusicAudioFocusPolicy.shouldResumeAfterTransientLoss(AudioManager.AUDIOFOCUS_LOSS));
    }

    @Test public void transientLossPausesAndCanResumeOnFocusGain() {
        assertTrue(MusicAudioFocusPolicy.shouldPauseForInterruption(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT));
        assertTrue(MusicAudioFocusPolicy.shouldPreservePlaybackIntent(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT));
        assertTrue(MusicAudioFocusPolicy.shouldResumeAfterTransientLoss(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT));
    }

    @Test public void canDuckKeepsPlaybackInsteadOfPausing() {
        assertFalse(MusicAudioFocusPolicy.shouldPauseForInterruption(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK));
        assertFalse(MusicAudioFocusPolicy.shouldPreservePlaybackIntent(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK));
        assertTrue(MusicAudioFocusPolicy.shouldDuck(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK));
    }

    @Test public void gainIsNotAnInterruption() {
        assertFalse(MusicAudioFocusPolicy.shouldPauseForInterruption(AudioManager.AUDIOFOCUS_GAIN));
        assertFalse(MusicAudioFocusPolicy.shouldResumeAfterTransientLoss(AudioManager.AUDIOFOCUS_GAIN));
        assertFalse(MusicAudioFocusPolicy.shouldDuck(AudioManager.AUDIOFOCUS_GAIN));
    }
}
