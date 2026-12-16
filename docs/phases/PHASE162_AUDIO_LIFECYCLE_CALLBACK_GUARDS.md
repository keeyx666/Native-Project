# Phase 162 — Service lifecycle callback guards

This phase hardens the native music service against callbacks arriving during or after teardown.

Changes:
- The periodic playback checkpoint exits immediately after teardown begins and does not reschedule itself.
- Output-device route callbacks become no-ops once teardown starts.
- Start commands, track preparation, completion, error, and failed-track paths check the destroyed state.
- Existing queue, playback-mode, Audio Focus, notification, and MediaSession behavior is otherwise retained.

Validation performed: ZIP archive integrity and source-pattern assertions. Not performed: Gradle build, JUnit execution, emulator/device playback tests. This is not an APK release.
