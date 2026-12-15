# Phase 160 — Audio Focus Teardown

- Service destruction now uses the same `abandonFocus()` cleanup path used by terminal playback states.
- Clears held focus, delayed-focus-pending, ducking, and transient-resume flags consistently.
- Unregisters the output-device callback defensively and clears its reference.
- Clears the cached `AudioFocusRequest` after teardown.

Validation in this phase: source-level checks and ZIP integrity only. A Gradle build, JUnit run, and physical Android/Bluetooth device test remain required.
