package com.keey.x;

/** Detects meaningful Activity-window resizes while ignoring IME-only height changes. */
public final class ViewportResizePolicy {
    private ViewportResizePolicy() { }

    public static boolean requiresLayoutReflow(int oldWidthPx, int oldHeightPx,
                                               int newWidthPx, int newHeightPx,
                                               int thresholdPx, boolean imeVisible) {
        if (oldWidthPx <= 0 || oldHeightPx <= 0 || newWidthPx <= 0 || newHeightPx <= 0) return false;
        long threshold = Math.max(1, thresholdPx);
        if (Math.abs((long) newWidthPx - oldWidthPx) >= threshold) return true;
        return !imeVisible && Math.abs((long) newHeightPx - oldHeightPx) >= threshold;
    }
}
