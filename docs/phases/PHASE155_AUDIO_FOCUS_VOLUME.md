# Phase 155 — Audio Focus Ducking and Volume Consistency

- Centralizes effective player volume calculation in `AudioVolumePolicy`.
- Audio focus ducking applies a 20% multiplier to the user's saved volume.
- Volume slider changes while ducked update the saved/base volume without accidentally cancelling ducking.
- Audio focus gain restores the latest user-selected volume.
- Route refresh and track preparation use the same effective-volume policy.
- Adds four JVM unit tests for normal, ducked, bounded, and changed-volume behavior.

Validation: ZIP integrity and pure Java helper compilation are checked. Android Gradle/JUnit execution and physical device tests are not claimed.
