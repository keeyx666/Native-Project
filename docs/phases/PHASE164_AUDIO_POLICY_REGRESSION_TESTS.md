# Phase 164 — Audio Policy Regression Tests

## Scope
This phase adds JVM regression coverage for the existing pure Java policies; it does not alter MediaPlayer behavior or claim device-level fixes.

- `AudioVolumePolicyTest`: zero level, symmetric channels, ducking scale, and clamping.
- `ShuffleQueuePolicyTest`: bag uniqueness, selected-item removal, stale/duplicate cleanup, refill behavior, null/invalid input, and small queues.

## Validation boundary
The tests use the JUnit 4.13.2 dependency already declared by the Android module. The archive has no Gradle wrapper, and no Gradle/JUnit execution or Android device test is claimed here. These test sources are added for execution in the project's configured Android build environment.
