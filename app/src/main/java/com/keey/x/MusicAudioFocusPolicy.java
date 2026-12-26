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

    /** Preserve play intent through a focus hand-off; never reacquire focus while external media is active. */
    public static boolean shouldPreservePlaybackIntent(int change) {
        return shouldPauseForInterruption(change);
    }

    /** External-session recovery is permitted only after this app observed that session and it is now idle. */
    public static boolean shouldResumeAfterExternalSessionStops(boolean sessionWasObserved, boolean sessionStillActive) {
        return sessionWasObserved && !sessionStillActive;
    }
}
