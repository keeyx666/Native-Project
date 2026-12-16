# KeeyX Phase 29 — Authenticated API Request Guard

## Added
- `NativeAuthenticatedRequestGuard` rejects non-HTTPS, malformed, overlong, or user-info-bearing URLs.
- It requires a current account session and runs the Phase 28 refresh lifecycle before issuing a credential.
- It checks account continuity, token shape, and expiry before returning an immutable `Bearer` header value.
- The guard is intended to be called on a background executor immediately before a protected API request.

## Boundaries
- This is a reusable request gate, not an HTTP client and not a backend implementation.
- Existing API clients are not automatically routed through this guard yet; each protected API integration must call it before sending a request.
- No production API hostname, provider SDK, backend, or production account credentials are included.
- Do not log `authorizationHeader` or persist it outside `NativeAccountSessionStore`.

## Verification
- Unit tests cover HTTPS enforcement, rejection of user-info URLs, missing sessions, and refresh-before-use.
- Full Android Gradle build/device testing remains dependent on a configured Android SDK and Gradle environment.
