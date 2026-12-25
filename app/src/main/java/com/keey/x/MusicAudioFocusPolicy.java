package com.keey.x;

import android.media.AudioManager;

/** Distinguishes temporary interruptions (video/other media) from a permanent focus takeover. */
public final class MusicAudioFocusPolicy {
    private MusicAudioFocusPolicy() { }

    public static boolean shouldPauseForInterruption(int change) {
        return change == AudioManager.AUDIOFOCUS_LOSS
                || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK;
    }

    public static boolean shouldResumeAfterTransientLoss(int change) {
        return change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK;
    }

    /** Preserve the user's play intent for any focus hand-off; resume only after Android grants focus back. */
    public static boolean shouldPreservePlaybackIntent(int change) {
        return shouldPauseForInterruption(change);
    }
}
