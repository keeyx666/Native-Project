# KeeyX Admin Security Monitoring — Phase 52

## Added
- Persistent security event log for admin authentication denials, allowlist denials, disabled staff attempts, role denials, MFA denials, successful admin access, and rate limiting.
- Server-side per-source fixed-window request limit: 60 admin API authorization attempts per minute.
- Network source is represented by an HMAC-SHA256 hash; raw remote IP is not stored. The source uses the TCP peer address and deliberately does not trust forwarded headers.
- Auditor-gated `GET /v1/admin/security/events?limit=75` endpoint with recent severity summary.
- Dashboard Security tab with event list and severity counts.
- Migration `011_admin_security_monitoring.sql`; migration runner includes it.

## Verification
- `node --check src/server.js`: passed.
- `node --check src/migrate.js`: passed.
- `npm test`: 34/34 passed.
- ZIP integrity checked after packaging.

## Operational limits
- Migration 011 is prepared but has not been run against production.
- Rate limits use a shared PostgreSQL table, but the fixed window is per network source, not per account. Multiple administrators behind one NAT share a bucket.
- This phase records events and displays them; it does not send email/push alerts or automatically suspend accounts.
- The service uses `req.socket.remoteAddress`; configure the reverse proxy/network boundary carefully. Do not trust arbitrary `X-Forwarded-For` headers.
- No production deployment, live penetration test, or APK build was performed.
