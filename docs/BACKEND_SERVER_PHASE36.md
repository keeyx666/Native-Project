# KeeyX Backend Server — Phase 36

## Delivered
A Node.js 20 + PostgreSQL backend foundation under `backend/` implementing the six account/VIP endpoints consumed by the native client. It verifies Google ID tokens server-side, issues opaque hashed sessions, supports one-time email OTP via SMTP, rotates refresh tokens, revokes sessions, and signs VIP entitlements using RSA-SHA256 in the Android client's canonical format. Includes PostgreSQL schema, Docker assets, environment template, setup/security notes, and contract tests.

## Verification boundary
Static contract tests and Java client contract inspection are included. The backend was not started against a real PostgreSQL instance, Google project, SMTP provider, domain, or production key because none were supplied. No live login, email delivery, VIP entitlement, or deployment is claimed. `npm install` / integration tests require network access and operator-provided services.

## Not implemented
Payment reconciliation and VIP grants, admin controls, production rate limiting across multiple instances, privacy/consent and deletion workflows, backups, monitoring, deployment automation, penetration testing, and Android UI wiring. Production release remains blocked until these are implemented and reviewed.
