# KeeyX Phase 31 — account/VIP runtime composition

## Implemented
- Added `NativeAccountVipRuntime` as one composition root for the encrypted/session token store contract, token refresh/revoke lifecycle, authenticated request guard, guarded VIP API fetcher, RSA signature verifier, and VIP session coordinator.
- The runtime refuses construction without an HTTPS VIP endpoint, a configured RSA public key, token/session dependencies, an API client, and a background executor. No fake production endpoint or key is bundled.
- VIP refresh and logout network work are dispatched through the supplied executor, not the Android UI thread.
- A failed VIP fetch leaves entitlement locked. Logout clears local tokens and VIP even when server revocation fails.
- Account-switch and VIP-invalidation entry points are exposed for the eventual identity-provider integration.

## Integration boundary
- This is an application composition component, not a live login implementation. The current `MainActivity` has no authenticated account/session UI or production backend configuration, so it is deliberately not instantiated there with placeholder values.
- The caller must pass the app's `NativeAccountSessionStore`, a real HTTPS token refresh/revoke backend, a real HTTPS VIP endpoint/client, the backend's RSA public key, clocks, and a background executor.
- Account provider success must be verified server-side before writing a session; account switch must call `onAccountChanged()` before installing the new session.
- VIP-gated feature entry points must call `hasActiveVip()`; this phase does not claim that all features are gated.

## Not implemented / release blockers
- No production backend hostname, account provider SDK, OTP service, token issuer, refresh/revoke endpoints, database, payment verification, or server deployment.
- No production public key is configured. Never embed the server private key in the APK.
- No login/account UI or production instantiation in `MainActivity`.
- Android Gradle build, lint, instrumentation tests, release signing, and device tests remain outstanding because the build toolchain is unavailable in this environment.
