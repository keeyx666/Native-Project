package com.keey.x;

/** Shared responsive breakpoint for landscape columns throughout the game UI and Music Player. */
public final class MusicPanelLayoutPolicy {
    public static final float MIN_LANDSCAPE_COLUMN_WIDTH_DP = 540f;

    private MusicPanelLayoutPolicy() { }

    public static boolean useLandscapeColumns(int widthPx, int heightPx, float density) {
        if (widthPx <= heightPx || widthPx <= 0 || heightPx <= 0
                || density <= 0f || Float.isNaN(density) || Float.isInfinite(density)) {
            return false;
        }
        return widthPx / density >= MIN_LANDSCAPE_COLUMN_WIDTH_DP;
    }
}
