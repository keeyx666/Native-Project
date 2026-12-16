# KeeyX Native — Consolidated Validation Checkpoint

Date: 2026-12-14

## This checkpoint
- Restored the missing GitHub Actions build workflow and signed-update workflow.
- Added external-keystore release signing configuration and APK signature verification.
- Preserved the native Android package ID `com.keey.x`, minSdk 26, targetSdk 35, and Java 17.
- Preserved existing player, squad, club/league, transfer, contract, finance, save, audio, account, wallet, VIP, admin, backup, and `.Xsave` modules present in the source tree.
- Kept competitive-save validation fail-closed until a trusted server-side save verification implementation and official catalog data are actually deployed.

## Checks run
- Backend Node test suite: **100 passed, 0 failed**.
- Static release audit (`tools/scripts/final_audit.py`): **10/10 passed**.
- Android XML parsing: passed as part of static audit.
- Native source boundary check: passed; no WebView/Capacitor bridge markers in Android source set.
- ZIP integrity: checked after packaging.

## Not verified / not complete
- No Android Gradle build or Android JVM test execution in this environment: no Gradle executable/wrapper or Android SDK is configured here.
- No APK is included or claimed as built.
- The signed update workflow requires GitHub secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD`.
- No release keystore is included. Keep one persistent keystore for all future updates.
- Backend has not been deployed; PostgreSQL migrations have not been applied to a live database.
- No official player roster dataset has been imported; no external football-data provider is configured.
- Competitive validation remains locked until a trusted server-side simulation/save verification path is implemented and populated with authoritative data.
- Device tests remain required for music playback, audio focus, Bluetooth/headset routing, background playback, notifications, save import/export, and full native feature parity.
- This package is a source/release-candidate checkpoint, not a production-certified APK.

## GitHub Actions
- `.github/workflows/build-native.yml`: runs backend tests, Android JVM tests, and creates a debug APK artifact named `KeeyX.apk`.
- `.github/workflows/build-native-update.yml`: manual versioned build; requires external signing secrets; runs tests, builds release APK, verifies APK signature, and uploads `KeeyX.apk` with SHA-256.
