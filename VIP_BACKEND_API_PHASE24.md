# KeeyX VIP API Boundary — Phase 24

## Added
- `NativeVipApiClient`: HTTPS-only GET client for `/v1/me/entitlement`, bearer-token authentication, no redirects, bounded response body (16 KiB), timeouts, no HTTP cache, and fail-closed parsing.
- `NativeVipRsaSignatureVerifier`: RSA/SHA-256 verification against an X.509 SubjectPublicKeyInfo public key supplied by build configuration.
- Android `INTERNET` permission for the future authenticated API connection.
- JVM tests covering authentic signatures and tampering of account, active flag, and expiry.

## Exact server contract
Request:
- `GET https://<production-host>/v1/me/entitlement`
- `Authorization: Bearer <short-lived account access token>`
- `Accept: application/json`

Response JSON:
```json
{
  "account_id": "account-id",
  "active": true,
  "expires_at": 1893456000,
  "signature": "base64-rsa-sha256-signature"
}
```

The server signs this exact UTF-8 payload, with LF separators and no trailing newline:
`keeyx-vip-v1\n<account_id>\n<true|false>\n<expires_at>`

The signing private key must remain only on the server. The app embeds only the matching public key. The server must derive account and expiry from its own verified subscription/payment records; clients cannot submit VIP status or expiry.

## Deliberate release blockers
- No production API hostname is configured.
- No production RSA public key is configured.
- No real account authentication/token provider exists in this source tree.
- The API client is not wired into login/session lifecycle or VIP feature entry points yet.
- Payment provider webhook verification and server-side entitlement database are not part of this Android client phase.

Do not ship with a placeholder public key or a fake verifier. Until configuration and integration are completed, VIP must remain unavailable/fail-closed. This phase is an integration boundary, not a live backend.

## Security notes
- HTTPS is mandatory; cleartext endpoints are rejected by constructor.
- Redirects are disabled to avoid forwarding bearer credentials.
- Network errors, non-200 responses, malformed JSON, oversized response bodies, and invalid credentials return no entitlement response.
- `.Xsave` is not an input to this API or verifier.
