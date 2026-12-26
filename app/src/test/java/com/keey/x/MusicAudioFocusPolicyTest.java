package com.keey.x;

import android.media.AudioManager;
import org.junit.Test;
import static org.junit.Assert.*;

public class MusicAudioFocusPolicyTest {
    @Test public void permanentFocusLossPausesWithoutResume() {
        assertTrue(MusicAudioFocusPolicy.shouldPauseForInterruption(AudioManager.AUDIOFOCUS_LOSS));
        assertFalse(MusicAudioFocusPolicy.shouldResumeAfterTransientLoss(AudioManager.AUDIOFOCUS_LOSS));
    }

    @Test public void transientVideoInterruptionPausesAndResumesWhenFocusReturns() {
        assertTrue(MusicAudioFocusPolicy.shouldPauseForInterruption(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT));
        assertTrue(MusicAudioFocusPolicy.shouldResumeAfterTransientLoss(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT));
        assertTrue(MusicAudioFocusPolicy.shouldPauseForInterruption(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK));
        assertTrue(MusicAudioFocusPolicy.shouldResumeAfterTransientLoss(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK));
    }

    @Test public void allFocusLossKindsKeepPlayIntentForAutomaticReturn() {
        assertTrue(MusicAudioFocusPolicy.shouldPreservePlaybackIntent(AudioManager.AUDIOFOCUS_LOSS));
        assertTrue(MusicAudioFocusPolicy.shouldPreservePlaybackIntent(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT));
        assertTrue(MusicAudioFocusPolicy.shouldPreservePlaybackIntent(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK));
        assertFalse(MusicAudioFocusPolicy.shouldPreservePlaybackIntent(AudioManager.AUDIOFOCUS_GAIN));
    }

    @Test public void focusGainIsNotTreatedAsALoss() {
        assertFalse(MusicAudioFocusPolicy.shouldPauseForInterruption(AudioManager.AUDIOFOCUS_GAIN));
        assertFalse(MusicAudioFocusPolicy.shouldResumeAfterTransientLoss(AudioManager.AUDIOFOCUS_GAIN));
    }

    @Test public void externalResumeRequiresPreviouslyObservedSessionToBeIdle() {
        assertFalse(MusicAudioFocusPolicy.shouldResumeAfterExternalSessionStops(false, false));
        assertFalse(MusicAudioFocusPolicy.shouldResumeAfterExternalSessionStops(false, true));
        assertFalse(MusicAudioFocusPolicy.shouldResumeAfterExternalSessionStops(true, true));
        assertTrue(MusicAudioFocusPolicy.shouldResumeAfterExternalSessionStops(true, false));
    }
}
