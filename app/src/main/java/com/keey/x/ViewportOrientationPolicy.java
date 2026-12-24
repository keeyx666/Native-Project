package com.keey.x;

/** Resolves layout orientation from the current viewport before trusting a possibly stale configuration. */
public final class ViewportOrientationPolicy {
    private ViewportOrientationPolicy() { }

    public static boolean isLandscape(int widthPx, int heightPx, boolean configurationLandscape) {
        if (widthPx > 0 && heightPx > 0 && widthPx != heightPx) {
            return widthPx > heightPx;
        }
        return configurationLandscape;
    }
}
