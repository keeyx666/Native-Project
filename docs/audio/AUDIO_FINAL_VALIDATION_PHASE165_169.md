# KeeyX Audio — Integrated Validation Phases 165–169

## Scope
This package consolidates the requested next steps into one pass: policy integration checks (165), output-routing source audit (166), background/notification lifecycle audit (167), stability/static checks (168), and release-build preflight (169). The Phase 164 source tree is retained; no speculative changes were made to the Android playback implementation.

## Executed checks
- ZIP source archive integrity: passed before work began; final archive integrity checked after packaging.
- Standalone Java compilation of `PlaybackModePolicy`, `AudioVolumePolicy`, and `ShuffleQueuePolicy`: passed.
- Standalone smoke test: **17 assertions passed** covering Normal/Shuffle/Repeat boundaries, manual Next, Previous boundary, volume clamping/ducking/stereo balance, shuffle bag coverage, duplicate avoidance, malformed bag repair, and single-track behavior.
- Source audit: `MusicPlaybackService` uses `USAGE_MEDIA`, does not call `setSpeakerphoneOn`, registers/unregisters `AudioDeviceCallback`, uses a foreground `mediaPlayback` service, and includes MediaSession notification actions.
- Manifest audit: `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_MEDIA_PLAYBACK` permissions are present; service declares `foregroundServiceType="mediaPlayback"` and is not exported.
- Build workflow audit: `.github/workflows/build-native.yml` includes JDK 17, Gradle 8.9, Android JVM unit tests, and APK assembly steps.

## Not executed / release blockers
- Android Gradle build and JUnit suite were **not run** in this environment: no `gradle` executable, Gradle wrapper scripts/JAR, or Android SDK installation is present in the extracted project/runtime.
- Bluetooth/headset route changes, incoming-call interruption, background playback, lock-screen controls, process recreation, long-duration playback, and battery behavior require an Android device/emulator. They are source-audited only, not behaviorally verified.
- No APK was built, signed, installed, or device-tested. This archive is not a final APK release.

## Findings to carry into device QA
- Android owns media output routing; source does not force speakerphone mode. Verify actual route behavior on wired headset and Bluetooth devices, including call interruption and reconnection.
- Service restores queue paused after process recreation, which avoids unexpected audio start. Verify notification and MediaSession state on Android 8–15 devices.
- Run the repository workflow `Build KeeyX Native APK` and retain its test/build logs before calling this release-ready.

## Reproducible local smoke test
Run from the project root:

```bash
bash tools/audio-validation/run-smoke-test.sh
```

Expected output: `PASS: 17 audio policy assertions`.
