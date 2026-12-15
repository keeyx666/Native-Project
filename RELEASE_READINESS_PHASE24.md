# KeeyX Release Readiness — Phase 24

Date: 2026-12-14

## Work completed
- Added an HTTPS-only entitlement API client for `GET /v1/me/entitlement`.
- Added bounded response parsing, connect/read timeouts, no-cache headers, disabled redirects, and fail-closed handling.
- Added RSA/SHA-256 signature verification using an X.509 public key; RSA keys below 2048 bits are rejected.
- Added the Android INTERNET permission needed by the future account API.
- Added JVM test source for valid signature and altered account/active/expiry values.
- Documented the exact request, response, canonical signed payload, and server-side trust boundary.

## Verification performed
- Java 21 compilation of the entitlement policy, entitlement model, RSA verifier, and API client succeeded using a temporary minimal `org.json` compile stub because Android SDK/JARs are unavailable here.
- Executed a standalone cryptographic smoke test using a generated 2048-bit RSA key pair: valid signature accepted; account, active flag, and expiry tampering rejected; HTTP endpoint rejected. All checks passed.
- Source and manifest were inspected after changes.

## Not verified / release blockers
- Full Gradle build, Android lint, instrumentation tests, and APK build were not run; Gradle and Android SDK are unavailable.
- No production backend hostname, public key, account login/token provider, server database, or payment webhook integration exists in this repository. The new API client is not wired to login/session lifecycle or premium feature entry points.
- Existing premium feature call sites still require integration and tests. The API contract must be implemented by the backend exactly as documented.
- Signing certificate continuity, final merged manifest, dependency vulnerability scan, runtime tests, and device update/rollback tests remain outstanding.

## Release decision
**RELEASE BLOCKED.** This phase provides a safer client integration boundary, not a live VIP system or production security certification. Do not publish a release claiming online VIP verification until the backend and app call sites are integrated and verified. Never embed a server private key or payment secret in the app.
