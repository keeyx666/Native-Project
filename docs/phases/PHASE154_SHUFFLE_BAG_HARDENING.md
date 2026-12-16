# Phase 154 — Shuffle bag hardening

- Extracted shuffle selection into a pure Java policy helper.
- A shuffle cycle contains every other queue item exactly once and excludes the current item.
- Invalid, duplicate, out-of-range, and stale persisted bag entries are discarded before selection.
- Empty bags are rebuilt for the next cycle; single-track and empty queues are handled safely.
- Added JVM unit tests for bag completeness, uniqueness, stale-state repair, and boundary queues.

Validation performed: ZIP integrity and source-level integration checks only. Gradle/JUnit execution and Android device playback tests were not available in this environment. This phase is not a full-native migration or final APK certification.
