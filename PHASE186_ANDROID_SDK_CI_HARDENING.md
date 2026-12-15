# Phase 186 — Android SDK CI hardening

## Changes
- Both debug and signed-update GitHub Actions workflows now explicitly accept Android SDK licenses.
- Both workflows install the exact compile platform (`platforms;android-35`), build tools (`build-tools;35.0.0`), and platform tools before Gradle runs.
- Existing app identity remains `com.keey.x`; namespace, applicationId, Java package paths, and test contract are unchanged.
- Existing external-keystore-only release signing is preserved.

## Verification performed
- `cd backend && npm test`: 102 tests passed, 0 failed.
- Static workflow inspection: both workflows include SDK license acceptance and exact SDK packages.
- Package identity inspection: `app/build.gradle` has namespace and applicationId `com.keey.x`, minSdk 26, targetSdk 35, compileSdk 35.
- ZIP integrity checked after packaging.

## Not verified in this environment
- Gradle is not installed in the current execution environment and no Gradle wrapper is present, so Android JVM tests and APK compilation were not run here.
- GitHub Actions has not been executed from the user's repository.
- Signed release still requires the owner's persistent keystore and GitHub Actions secrets.
- Device-level behavior, backend deployment, database migrations, payment provider credentials, and production competitive catalog remain unverified/not deployed.
