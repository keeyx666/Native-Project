package com.keey.x;

/**
 * Stable destination for the Floating Dock's Music action.
 *
 * Keep this independent of the launcher route: opening music must not start MainActivity
 * or switch the user's current game/home screen before showing the standalone player.
 */
final class MusicDockLaunchPolicy {
    private static final String MUSIC_PANEL_ACTIVITY = "com.keey.x.KxMusicPanelActivity";

    private MusicDockLaunchPolicy() { }

    static String targetActivityClassName() {
        return MUSIC_PANEL_ACTIVITY;
    }
}
