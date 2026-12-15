package com.keey.x;

/** Pure playback navigation rules shared by the service and regression tests. */
public final class PlaybackModePolicy {
    private PlaybackModePolicy() {}

    public static boolean shouldAdvanceAfterCompletion(int mode, int index, int size) {
        if (size <= 0 || index < 0 || index >= size) return false;
        if (mode == MusicPlaybackService.MODE_REPEAT || mode == MusicPlaybackService.MODE_SHUFFLE) return true;
        return index + 1 < size;
    }

    public static boolean shouldAdvanceAfterFailure(int mode, int index, int size) {
        return shouldAdvanceAfterCompletion(mode, index, size);
    }

    /** Manual Next follows the same end boundary as automatic playback. */
    public static boolean shouldAdvanceManually(int mode, int index, int size) {
        return shouldAdvanceAfterCompletion(mode, index, size);
    }

    /** Previous at the first track stays there in Normal; looping modes wrap. */
    public static int previousIndex(int mode, int index, int size) {
        if (size <= 0 || index < 0 || index >= size) return -1;
        if (index == 0 && mode == MusicPlaybackService.MODE_NORMAL) return 0;
        return (index - 1 + size) % size;
    }
}
