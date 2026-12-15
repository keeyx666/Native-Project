# Phase 171 — Floating Music Popup / Native Playback Sync

## Implemented
- Added an in-app floating music disc button anchored to the Activity decor. It requires no SYSTEM_ALERT_WINDOW permission and does not draw over other apps.
- Popup exposes Previous, Play/Pause, Next, play mode, Stop and volume controls, all routed to MusicPlaybackService.
- MusicPlaybackService publishes current title, playback state, queue size and mode into the existing `keeyx_native_music` preferences whenever playback state is persisted/notified.
- Activity polls this shared state while resumed so the popup reflects notification/MediaSession actions and service-side track changes.
- Popup is dismissed and polling stopped during Activity teardown/pause.

## Deliberate limitations
- This is an in-app floating control, not a cross-app overlay. No overlay permission is requested.
- The disc currently uses a native glyph and KeeyX maroon gradient; club crest artwork animation from the legacy hybrid UI is not yet ported.
- Visual comparison against every frame of the reference video and on-device touch/layout testing remain required.
- Gradle/APK build and physical-device playback tests have not been run in this environment.
