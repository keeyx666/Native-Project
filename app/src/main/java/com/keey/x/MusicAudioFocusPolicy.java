package com.keey.x;

import android.media.AudioManager;

/** Audio-focus transitions: ducking remains playback; permanent/transient losses pause and preserve intent. */
public final class MusicAudioFocusPolicy {
    private MusicAudioFocusPolicy() { }

    public static boolean shouldPauseForInterruption(int change) {
        return change == AudioManager.AUDIOFOCUS_LOSS
                || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT;
    }

    public static boolean shouldResumeAfterTransientLoss(int change) {
        return change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT;
    }

    public static boolean shouldPreservePlaybackIntent(int change) {
        return shouldPauseForInterruption(change);
    }

    public static boolean shouldDuck(int change) {
        return change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK;
    }
}
