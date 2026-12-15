# KeeyX Backend Configuration — Phase 35

## Purpose
Provide a single build-time configuration boundary for the account and VIP clients. No production host or signing key is invented. Empty configuration deliberately leaves live authentication/VIP disabled.

## Build configuration
Supply public client configuration through Gradle project properties or CI environment variables:

- `keeyxApiBaseUrl` / `KEEYX_API_BASE_URL`: HTTPS origin only, e.g. `https://api.your-domain.example`.
- `keeyxVipPublicKeyBase64` / `KEEYX_VIP_PUBLIC_KEY_BASE64`: Base64 X.509 SubjectPublicKeyInfo DER for the RSA public key (minimum 2048-bit).

Example CI invocation:

```bash
./gradlew :app:assembleRelease \\
  -PkeeyxApiBaseUrl=https://api.your-domain.example \\
  -PkeeyxVipPublicKeyBase64="$KEEYX_VIP_PUBLIC_KEY_BASE64"
```

The public key may be shipped in the client. The RSA private signing key, Google client secrets, email provider credentials, database credentials, payment secrets, and webhook signing secrets must remain on the backend and must never be placed in the APK or Git repository.

## Endpoint contract

| Method | Path | Purpose |
|---|---|---|
| POST | `/v1/auth/session` | Exchange verified Google ID token or email OTP proof for KeeyX session |
| POST | `/v1/auth/email/otp/request` | Request email OTP challenge |
| POST | `/v1/auth/email/otp/verify` | Verify challenge and issue KeeyX session |
| POST | `/v1/auth/refresh` | Rotate access and refresh tokens |
| POST | `/v1/auth/logout` | Revoke session |
| GET | `/v1/me/entitlement` | Return signed VIP entitlement |

The backend must validate Google tokens server-side (issuer, audience, signature, expiry, nonce where used), enforce OTP single-use/expiry/rate limits, rotate refresh tokens, revoke sessions, and sign VIP responses with the matching private key. Client-side configuration alone does not implement these server behaviors.

## Status

- Implemented: validated HTTPS-origin configuration class, endpoint path builder, BuildConfig fields, empty-config fail-closed behavior, unit tests.
- Not implemented: production API domain, Google OAuth client configuration, email delivery service, backend database, payment verification, production RSA public key, server deployment, end-to-end login.
- No private key or provider secret is included.
