# Phase 16 — Java .Xsave Codec Tests

## Changes
- Synchronized the root-level `SaveFileCodec.java` compatibility copy with the app source.
- Added JVM unit tests for legacy `.imlsave` upgrade, existing `.Xsave` metadata preservation, and invalid envelope rejection.
- Added JUnit 4 and `org.json` test dependencies for local JVM tests.

## Run
From the repository root, run:

```bash
gradle :app:testDebugUnitTest
```

If using Android Studio, run the `SaveFileCodecTest` class or the `testDebugUnitTest` Gradle task.

## Important
The test source is added but has not been executed in this environment because a Gradle executable/wrapper and Android SDK are not available here. A successful Python fixture simulation is not a substitute for these Java tests or an on-device import/export test.
