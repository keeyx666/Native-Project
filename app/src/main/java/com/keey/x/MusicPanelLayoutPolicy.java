package com.keey.x;

/** Chooses a two-column layout only when a landscape screen has enough usable width. */
public final class MusicPanelLayoutPolicy {
    public static final float MIN_LANDSCAPE_COLUMN_WIDTH_DP = 640f;

    private MusicPanelLayoutPolicy() { }

    public static boolean useLandscapeColumns(int widthPx, int heightPx, float density) {
        if (widthPx <= heightPx || widthPx <= 0 || heightPx <= 0
                || density <= 0f || Float.isNaN(density) || Float.isInfinite(density)) {
            return false;
        }
        return widthPx / density >= MIN_LANDSCAPE_COLUMN_WIDTH_DP;
    }
}
