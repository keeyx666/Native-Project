# Phase 185 — Package ID and Release Preflight

## Scope
- Canonical Android application ID and namespace: `com.keey.x`.
- Java source package declarations in the Android source set must match `com.keey.x`.
- Remove the unused duplicate `app/app-build.gradle`; `app/build.gradle` is the sole Android module build configuration.
- Keep the debug and signed-update workflows as the release entry points.

## Validation performed
- Backend Node test suite: 100/100 passed before this phase's two additional release-contract tests.
- The two additional package/configuration contract tests are run in the final preflight.
- ZIP integrity is checked after packaging.

## Not verified in this environment
- Android Gradle compilation and JVM unit tests: no Gradle executable or Gradle wrapper is present in this runtime.
- APK installation, media playback, Bluetooth/headset routing, notification/lock-screen behavior, and end-to-end UI: require Android device/emulator testing.
- Signed release build: requires the owner's persistent signing keystore and GitHub Actions secrets.
- Backend production deployment, database migration execution, live payment providers, and official football roster/catalog population are not performed here.

## Compatibility warning
Changing the Android application ID to `com.keey.x` makes Android treat it as a different app from earlier IDs. Existing installed app data is not automatically migrated by Android.
