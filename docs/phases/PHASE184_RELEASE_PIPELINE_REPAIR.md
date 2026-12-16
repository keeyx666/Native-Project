# Phase 184 — Native Release Pipeline Repair

## Scope
- Restored `.github/workflows/build-native.yml` for backend tests, Android JVM tests, and a debug APK artifact named `KeeyX.apk`.
- Added `.github/workflows/build-native-update.yml` for a manually triggered, signed Android release update.
- Release signing material is read only from GitHub Actions secrets; no keystore or private signing material is stored in the repository.
- The update workflow validates the supplied keystore with `keytool`, runs backend and Android JVM tests, assembles the release APK, verifies its signature with `apksigner`, and publishes the APK plus SHA-256 checksum.
- Added Gradle release signing configuration using environment variables.
- Added backend contract tests for the signed update workflow and external signing configuration.

## Validation
- Backend Node test suite: run separately; expected count recorded in final audit.
- `tools/scripts/final_audit.py`: 10/10 static checks passed.
- Android Gradle build and JVM tests were not run in this environment because a Gradle executable/wrapper and configured Android SDK are unavailable.

## Required GitHub repository secrets
- `KEYSTORE_BASE64`: base64 content of the persistent release keystore.
- `KEYSTORE_PASSWORD`: keystore password.
- `KEY_ALIAS`: signing key alias.
- `KEY_PASSWORD`: signing key password.

Do not regenerate the release keystore for updates. Losing or replacing it can prevent updates from being installed over the already-published app.

## Release limitations
- The normal build workflow creates a debug APK, not a Play Store release APK.
- The update workflow creates a signed release APK only after all four secrets are configured.
- No APK is claimed as built by this local phase. GitHub Actions must run successfully, and the APK should be installed and tested on supported Android devices before public release.
