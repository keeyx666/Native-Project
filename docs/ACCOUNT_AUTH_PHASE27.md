# KeeyX Account Authentication — Phase 27

## Added
- `NativeAccountAuthCoordinator`: provider-neutral sign-in orchestration on a caller-supplied background `Executor`.
- `NativeAccountAuthApiClient`: HTTPS-only `POST /v1/auth/session` exchange client.
- `NativeAccountSessionStore` now implements the coordinator's session-writer contract, retaining Android Keystore AES-GCM storage.
- Logout invalidates pending sign-in work, clears the encrypted local session, and clears the cached VIP entitlement.
- Unit tests cover successful exchange, backend rejection, and logout cancellation.

## Backend contract
Request JSON:
```json
{"provider":"google","identity_token":"<fresh-provider-id-token>"}
```
`provider` is `google` or `email_otp`. The backend must independently validate the provider token or OTP proof, resolve/link the KeeyX account, and return:
```json
{"account_id":"<stable-keeyx-account-id>","access_token":"<short-lived-keeyx-token>","expires_at":1893456000}
```
The access token must be short-lived and scoped to the authenticated KeeyX account. The backend must not trust a client-supplied account ID. The identity token is sent only for the exchange and is not stored by this client.

## Explicit limitations
- No Google Identity SDK or email OTP delivery/verification SDK is included.
- No production API hostname is configured.
- No backend exists in this repository to validate identity tokens, link accounts, issue KeeyX access tokens, refresh tokens, or revoke sessions.
- This phase supplies integration interfaces and the HTTP exchange client; it does not add a visible login screen or claim that sign-in works end-to-end.
- Callers must provide a real identity provider implementation and invoke sign-in from UI while passing a background executor (for Android, a bounded executor); never use a direct executor on the UI thread.
- The server must implement rate limits, replay protection, token rotation/revocation, account recovery, audit logging, and abuse controls.

## Phase 28 compatibility update
The session exchange response may now include `refresh_token`. When present, it is stored in the same Android Keystore AES-GCM encrypted session payload. A backend that omits it can still establish an access-token session, but cannot use automatic refresh and will fail closed when refresh is required.
