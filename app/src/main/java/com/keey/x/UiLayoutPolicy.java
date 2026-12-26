package com.keey.x;

/** Shared responsive breakpoints for native KeeyX screens and reusable layouts. */
public final class UiLayoutPolicy {
    public static final int MIN_COLUMN_WIDTH_DP = 240;
    public static final int ACTION_FOUR_COLUMN_WIDTH_DP = 520;

    private UiLayoutPolicy() { }

    public static boolean useColumns(int widthPx, float density, int columnCount) {
        if (widthPx <= 0 || density <= 0f || Float.isNaN(density)
                || Float.isInfinite(density) || columnCount < 2) return false;
        float widthDp = widthPx / density;
        float usableDp = widthDp - 28f - 12f * (columnCount - 1);
        return usableDp >= MIN_COLUMN_WIDTH_DP * columnCount;
    }

    public static int actionColumns(int widthPx, float density) {
        if (widthPx <= 0 || density <= 0f) return 2;
        return widthPx / density >= ACTION_FOUR_COLUMN_WIDTH_DP ? 4 : 2;
    }

    public static int gridColumns(int widthPx, float density, boolean landscape) {
        if (!landscape || widthPx <= 0 || density <= 0f) return 1;
        float widthDp = widthPx / density;
        if (widthDp >= 1120f) return 4;
        if (widthDp >= 820f) return 3;
        if (widthDp >= 520f) return 2;
        return 1;
    }

    public static int dashboardGridColumns(int widthPx, float density, boolean landscape) {
        if (widthPx <= 0 || density <= 0f || Float.isNaN(density)
                || Float.isInfinite(density)) return 1;
        float usableWidthDp = widthPx / density - 28f;
        // Horizontal dashboard tiles need room for an icon, copy and trailing affordance.
        // Keep portrait phones single-column until two 170dp cards plus their gap fit.
        int minimumCardWidthDp = landscape ? 220 : 170;
        int maximumColumns = landscape ? 4 : 2;
        int columns = (int) ((usableWidthDp + 10f) / (minimumCardWidthDp + 10f));
        return Math.max(1, Math.min(maximumColumns, columns));
    }
}
