# KeeyX Account Token Lifecycle — Phase 28

## Added
- `NativeAccountTokenLifecycle`: refreshes access tokens inside a configurable expiry safety window (0–3600 seconds), validates account continuity, accepts rotated refresh tokens, and clears local session + cached VIP on refresh failure.
- `NativeAccountTokenApiClient`: HTTPS-only POST clients for `/v1/auth/refresh` and `/v1/auth/logout`; redirects disabled, 10-second timeouts, no-store headers, and 16 KiB response limit.
- `NativeAccountSessionStore` now stores an optional refresh token in the existing AES-GCM encrypted payload and implements the token lifecycle store contract.
- Server logout is attempted first; local credentials and VIP cache are always cleared even if the network call fails.
- JVM tests cover refresh rotation, cross-account rejection, and local logout cleanup.

## Backend contract
`POST /v1/auth/refresh` request: `{"refresh_token":"..."}`. Response: `{"account_id":"...","access_token":"...","refresh_token":"<rotated-token>","expires_at":1893456000}`.

`POST /v1/auth/logout` request includes the current access and refresh tokens. A successful HTTP 200 JSON response confirms revocation. The backend must rotate refresh tokens atomically, reject replayed/previous refresh tokens, revoke the token family on reuse, and revoke all relevant sessions on logout according to the account/session policy.

## Limitations
- No backend endpoints or server-side revocation store are included.
- Phase 27 login grant currently accepts an optional refresh token only if backend response handling is extended; without a refresh token, this lifecycle fails closed and clears the session when refresh is required.
- The lifecycle is an integration component and is not yet wired into MainActivity/app startup or every authenticated API call. Call it from a bounded background executor, never the UI thread.
- No production host, identity provider SDK, full Android build, or device test is available in this environment.
