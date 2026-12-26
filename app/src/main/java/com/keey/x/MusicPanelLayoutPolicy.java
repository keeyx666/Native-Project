package com.keey.x;

/** Responsive breakpoints shared by every native screen and the Music Player. */
public final class MusicPanelLayoutPolicy {
    /** A phone in landscape should already use the multi-column game navigation layout. */
    public static final float MIN_LANDSCAPE_COLUMN_WIDTH_DP = 360f;
    /** The Music Player needs more width before its playlist can sit beside the turntable. */
    public static final float MIN_MUSIC_SIDE_COLUMN_WIDTH_DP = 440f;
    /** Minimum usable content width for standings table plus fixed 250dp side panel. */
    public static final float MIN_STANDINGS_SIDE_PANEL_WIDTH_DP = 900f;
    /** Master League dashboard needs two balanced columns, not a phone-width split. */
    public static final float MIN_WIDE_DASHBOARD_WIDTH_DP = 760f;
    /** Calendar grid plus selected-match summary panel. */
    public static final float MIN_SCHEDULE_SIDE_PANEL_WIDTH_DP = 640f;
    /** Match-result list plus full round scoreboard. */
    public static final float MIN_RESULTS_SIDE_PANEL_WIDTH_DP = 600f;
    /** Starting pitch plus substitutes table. */
    public static final float MIN_SQUAD_SIDE_PANEL_WIDTH_DP = 680f;

    private MusicPanelLayoutPolicy() { }

    private static boolean isLandscape(int widthPx, int heightPx, float density, float minimumWidthDp) {
        if (widthPx <= heightPx || widthPx <= 0 || heightPx <= 0
                || density <= 0f || Float.isNaN(density) || Float.isInfinite(density)) {
            return false;
        }
        return widthPx / density >= minimumWidthDp;
    }

    /** Responsive page grids and navigation layouts (Home, Legacy, League, Players, and all tabs). */
    public static boolean useLandscapeColumns(int widthPx, int heightPx, float density) {
        return isLandscape(widthPx, heightPx, density, MIN_LANDSCAPE_COLUMN_WIDTH_DP);
    }

    /** Music Player's two-pane turntable + playlist layout; narrower landscapes stack the playlist below. */
    public static boolean useMusicSideColumns(int widthPx, int heightPx, float density) {
        return isLandscape(widthPx, heightPx, density, MIN_MUSIC_SIDE_COLUMN_WIDTH_DP);
    }

    /** Standings needs room for its wide table and fixed matchday side panel simultaneously. */
    public static boolean useStandingsSidePanel(int widthPx, int heightPx, float density) {
        return isLandscape(widthPx, heightPx, density, MIN_STANDINGS_SIDE_PANEL_WIDTH_DP);
    }

    /** Master League dashboard keeps its match/recent panels stacked until both columns fit. */
    public static boolean useWideDashboardColumns(int widthPx, int heightPx, float density) {
        return isLandscape(widthPx, heightPx, density, MIN_WIDE_DASHBOARD_WIDTH_DP);
    }

    /** Calendar and selected-match summary sit side by side only when both remain readable. */
    public static boolean useScheduleSidePanel(int widthPx, int heightPx, float density) {
        return isLandscape(widthPx, heightPx, density, MIN_SCHEDULE_SIDE_PANEL_WIDTH_DP);
    }

    /** Match results keep team names readable beside the round list only on wider screens. */
    public static boolean useResultsSidePanel(int widthPx, int heightPx, float density) {
        return isLandscape(widthPx, heightPx, density, MIN_RESULTS_SIDE_PANEL_WIDTH_DP);
    }

    /** Squad pitch and fixed-width substitutes table require a wider usable viewport. */
    public static boolean useSquadSidePanel(int widthPx, int heightPx, float density) {
        return isLandscape(widthPx, heightPx, density, MIN_SQUAD_SIDE_PANEL_WIDTH_DP);
    }
}
