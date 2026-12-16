# Phase 142 — Persistent Playback State

## Implemented in `app/src/main/java/com/keey/x/MusicPlaybackService.java`
- Persist playlist URI order as JSON in the existing private SharedPreferences store.
- Persist active track index and playback position.
- Checkpoint position every five seconds while playback is active; checkpoint on pause, stop, track change, and service destruction.
- Restore playlist, track, and position after service/process recreation.
- Restore in paused state. The app never unexpectedly starts music after Android recreates the service; the user presses Play to resume.
- Seek to the saved position after MediaPlayer preparation.

## Limitations / validation
- SAF URI permissions must already have been persisted by the picker. If Android revokes a document grant, that track can fail and the existing queue recovery behavior handles it.
- Position checkpoints are periodic (5 seconds), so a sudden process kill can lose at most approximately one checkpoint interval.
- This is a source patch. Gradle build and physical-device tests are still required; no APK build or playback test is claimed.
