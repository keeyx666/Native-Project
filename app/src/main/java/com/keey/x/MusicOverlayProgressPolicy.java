package com.keey.x;

/** Safe conversion between the native player's millisecond timeline and the 0..1000 UI slider. */
final class MusicOverlayProgressPolicy {
    private MusicOverlayProgressPolicy() { }

    static final int SEEK_TOLERANCE_MS = 2000;
    static final long PENDING_SEEK_TIMEOUT_MS = 1800L;

    /** Ignore stale completion callbacks until the newest requested seek has landed. */
    static boolean seekCompleted(int actualMs, int pendingMs) {
        return pendingMs >= 0 && actualMs >= 0
                && Math.abs((long) actualMs - pendingMs) <= SEEK_TOLERANCE_MS;
    }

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
