# Phase 128 — Push notification device registration foundation

## Changes
- Added migration `backend/migrations/030_push_device_tokens.sql` to store authenticated Android push tokens with account ownership, token hash uniqueness, active state, and last-seen timestamp.
- Added `POST /v1/notifications/push/register` and `DELETE /v1/notifications/push/register`.
- Registration requires a valid KeeyX session, validates token length/platform, and upserts by SHA-256 token hash. Unregistration only disables a token owned by the authenticated account.
- Added `NativeOnlineApiClient.registerPushToken(...)` and `unregisterPushToken(...)` for the Android app to register/unregister an FCM token.
- Existing Android notification permission remains declared.

## Important deployment requirements / limitations
This phase establishes secure device-token lifecycle only. It does **not** yet deliver push messages while the app is closed. Actual FCM delivery still requires:
1. Firebase project for Android package `com.keey.x` and its `google-services.json` / Firebase SDK setup.
2. Firebase Admin credentials configured only on the backend.
3. Event producers/outbox dispatcher wired to match, result, transfer, and contract events.
4. Runtime test with a real device token and deployed database migration.

No Firebase secrets or service-account credentials are included in the repository.

## Validation
- `node --check backend/src/server.js`: passed.
- `npm test`: 128 passed, 1 existing failure in `android-release-preflight.test.js` because the workflow test expects a literal `KeeyX-1.0.0.apk` while the current workflow intentionally names artifacts using the supplied version input (`KeeyX-${VERSION_FILE}.apk`).
- Gradle build/device test not run (Android SDK/Gradle unavailable in this environment).
