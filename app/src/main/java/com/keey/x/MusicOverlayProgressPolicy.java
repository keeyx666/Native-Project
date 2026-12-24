package com.keey.x;

/** Safe conversion between the native player's millisecond timeline and the 0..1000 UI slider. */
final class MusicOverlayProgressPolicy {
    private MusicOverlayProgressPolicy() { }

    static int clampSeekPositionMs(int requestedMs, int durationMs) {
        int target = Math.max(0, requestedMs);
        return durationMs > 0 ? Math.min(target, durationMs) : target;
    }

    static int displayedPositionMs(int actualMs, int pendingMs) {
        return Math.max(0, pendingMs >= 0 ? pendingMs : actualMs);
    }

    static boolean canSeek(int durationMs) {
        return durationMs > 0;
    }

    static int toPermille(int positionMs, int durationMs) {
        if (durationMs <= 0) return 0;
        long bounded = Math.max(0L, Math.min((long) positionMs, (long) durationMs));
        return (int) (bounded * 1000L / durationMs);
    }
}
