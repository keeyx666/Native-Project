# Phase 158 — Release Audio Focus on User Pause / Stale Gain

## Changes
- Explicit user Pause now pauses the prepared player safely and abandons the current audio-focus request.
- A delayed `AUDIOFOCUS_GAIN` received after Pause/Stop is treated as stale: the service abandons focus again and does not restart playback.
- A valid gain while playback is still requested continues to support the preparing-player race: `onPrepared` can start after focus is granted.

## Validation
- Source assertions confirm Pause abandons focus and stale gain is guarded by `playbackRequested`.
- ZIP integrity is checked.
- Android Gradle/JUnit build and physical-device validation are not claimed.
