# KeeyX Phase 42C — Foreground Service Crash Fix

## Root cause found in Phase 42B source
`MusicPlaybackService.onCreate()` performed MediaSession setup, playlist/URI restoration and other initialization before the first `startForeground()` call. In addition, `goForeground()` called the metadata-rich notification builder and swallowed `RuntimeException`; if notification construction/start failed, Android could reach its foreground-service deadline without the service entering foreground.

## Changes
- Create the notification channel immediately in `onCreate()`.
- Call `startForeground()` immediately with a lightweight bootstrap notification before MediaSession and playlist restoration.
- Keep the full media notification as a later update after startup.
- Log foreground startup failures rather than silently swallowing them; stop the service cleanly if it cannot enter foreground.
- Keep manifest mediaPlayback service type and existing playback/playlist/save behavior unchanged.

## Validation
- Source patch anchors checked.
- ZIP integrity checked after packaging.
- Gradle/APK build and Xiaomi Android 12 device test were not run in this environment.
