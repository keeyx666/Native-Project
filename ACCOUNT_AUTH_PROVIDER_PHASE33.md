# KeeyX Phase 33 — Provider Authentication Boundaries

## Added
- `NativeEmailOtpApiClient`: HTTPS-only request-code and verify-code transport. Challenge IDs and server expiry are validated. OTP values are accepted only as 6–8 digits and are sent only to the HTTPS verification endpoint; they are never logged or persisted by this client.
- `NativeGoogleIdentityTokenProvider`: a strict bridge for a real Google Identity SDK token source. It does not fabricate tokens or implement a fake Google login.

## Backend contract required
- `POST /v1/auth/email/request`: `{ "email": "..." }` -> `{ "challenge_id": "...", "expires_at": 1234567890 }`
- `POST /v1/auth/email/verify`: `{ "challenge_id": "...", "code": "123456" }` -> `{ "account_id": "...", "access_token": "...", "refresh_token": "...", "expires_at": 1234567890 }`
- Existing Google flow: obtain a fresh ID token from Google Identity SDK, then exchange via `POST /v1/auth/session` with provider `google`.
- Server must verify Google ID-token signature, issuer, audience/client ID, expiry and nonce where applicable. Email OTP must be single-use, short-lived, rate-limited by account/IP/device signals, and protected against enumeration and brute force. Backend creates/links one KeeyX account and issues KeeyX tokens.

## Not implemented / release blockers
- No Google Identity SDK dependency or OAuth client ID configured.
- No email delivery/OTP backend or production endpoints.
- No real account login UI wiring in `MainActivity`.
- No backend deployment, server-side rate limiting, or production credentials.
- Do not place Google client secrets or signing private keys in the APK.
- Gradle/Android SDK are unavailable in this environment; full Android build and device tests are not claimed.
