# Phase 161 — Audio callback teardown guard

## Changes
- Added a teardown flag to the native music service.
- Audio-focus callbacks arriving after teardown begins are ignored.
- Focus requests and player start attempts are rejected after teardown begins.
- Pending handler callbacks are removed before player/session release.

## Scope and validation
This is a lifecycle race guard in `MusicPlaybackService.java`. It does not establish full app build success or physical-device behavior. Android Gradle/JUnit and device tests remain required.
