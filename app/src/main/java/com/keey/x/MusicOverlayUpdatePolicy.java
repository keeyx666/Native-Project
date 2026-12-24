package com.keey.x;

/** Lifecycle gate for keeping attached and standalone music panels in sync. */
final class MusicOverlayUpdatePolicy {
    private MusicOverlayUpdatePolicy() { }

    static boolean shouldRun(boolean active, boolean discInstalled,
                             boolean panelOpen, boolean activityUnavailable) {
        return active && !activityUnavailable && (discInstalled || panelOpen);
    }
}
