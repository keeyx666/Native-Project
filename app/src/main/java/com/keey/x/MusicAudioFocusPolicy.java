package com.keey.x;

import android.media.AudioManager;

/** Audio interruptions from another foreground media app require an explicit Play to resume. */
public final class MusicAudioFocusPolicy {
    private MusicAudioFocusPolicy() { }

    public static boolean shouldPauseWithoutResume(int change) {
        return change == AudioManager.AUDIOFOCUS_LOSS
                || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK;
    }
}
