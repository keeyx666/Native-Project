# KeeyX Phase 34 — Account UI Integration

## Implemented
- Added an **Akun KeeyX & VIP** entry point to the native home screen.
- Added a native account screen that reads the encrypted local session store and shows whether a valid local session exists.
- Added a local logout action that clears the encrypted session store.
- Added explicit Google and Email/OTP entry points that explain authentication is not configured; they do not fabricate a login or create a session.
- VIP is displayed as locked until a real server entitlement response is verified. Local save metadata cannot grant VIP.
- UI uses the existing KeeyX theme palette and native Android widgets.

## Not implemented / release blockers
- No production API hostname or RSA public key is configured.
- Google Identity SDK, OAuth client ID, and a real SDK token source are not configured.
- Email OTP backend and email delivery are not deployed.
- The buttons intentionally do not perform network authentication until these dependencies exist.
- Full Gradle build, lint, instrumentation tests, APK build/signing, and device testing remain unverified because Gradle/Android SDK are unavailable in this environment.

## Safety behavior
- The UI never claims login succeeded without a verified backend grant.
- VIP remains fail-closed; a local session alone does not grant VIP.
- Logout clears local encrypted session data. Server-side revoke still requires the production backend integration.
