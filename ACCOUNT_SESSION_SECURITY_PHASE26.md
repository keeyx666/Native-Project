# KeeyX Account Session Security — Phase 26

## Implemented
- Added `NativeAccountSessionStore`, an Android Keystore AES-256-GCM encrypted session store.
- Stores account ID, access token, and token expiry together inside authenticated ciphertext; IV is unique per encryption operation.
- Expired, malformed, undecryptable, or missing sessions fail closed and are cleared.
- Implements `NativeVipSessionCoordinator.SessionSource`, so the existing VIP coordinator can obtain the current account/token without storing plaintext credentials in that coordinator.
- The store refuses blank/oversized values, expired tokens, and CR/LF in identity/token values.

## Security boundary
- `storeVerifiedSession(...)` MUST only be called after a real identity provider has verified the user's authentication response and token. It is not an authentication method.
- No password is stored. No password login UI, Google sign-in SDK, email OTP, refresh-token flow, or production identity provider is included.
- Logout integration must call both `NativeAccountSessionStore.clear()` and `NativeVipSessionCoordinator.clear()`.
- App code must use a short-lived access token and refresh it through the trusted identity provider. Do not log tokens.
- If Android Keystore data is invalidated (for example after certain device security changes), the session is discarded and the user must authenticate again.

## Not connected / release blockers
- MainActivity currently has no account login/logout lifecycle; this phase deliberately does not invent a provider or add fake login buttons.
- No production auth endpoint, OAuth client configuration, backend account service, refresh-token endpoint, or server deployment is configured.
- VIP coordinator is still not connected to actual premium feature entry points.
- No Android Gradle build, lint, instrumentation test, APK signing, or device test was possible in this environment.

## Integration sequence for next phase
1. Select/configure a real identity provider and backend account API.
2. Verify provider tokens server-side and obtain KeeyX-issued short-lived access tokens.
3. Call `storeVerifiedSession` only after verification; connect this store to `NativeVipSessionCoordinator`.
4. Clear both stores on logout/account switch and refresh VIP off the main thread.
5. Gate premium feature entry points with `NativeVipAccessPolicy`.
