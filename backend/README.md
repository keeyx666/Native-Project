# KeeyX Account & VIP API (Phase 36 foundation)

Node.js 20 API implementation aligned with the KeeyX Android client contracts.

**Branch and deployment boundary:** `keeyx-gptx` is the integration/source branch for the final development directive. The Railway API instance used for verification is the isolated `KeeyX Backend Staging` environment; updating this source branch does not deploy to the production OTP service or authorize a production release. `KeeyX-Resend-OTP` remains a separately owned production branch. Use an operator-managed PostgreSQL database, OAuth client, SMTP sender, OTP HMAC secret, and server-side signing keys.

## Implemented endpoints

- `POST /v1/auth/session`: Google ID-token verification (issuer/audience/signature/expiry via Google Auth Library), then KeeyX session issue.
- `POST /v1/auth/email/otp/request`: six-digit OTP, hashed with server HMAC, five-minute default expiry, per-email hourly request cap, SMTP delivery.
- `POST /v1/auth/email/otp/verify`: attempt cap, expiry check, one-time consumption, account/session issue.
- `POST /v1/auth/refresh`: refresh-token rotation; previous token revoked transactionally.
- `POST /v1/auth/logout`: revoke by supplied bearer/access and/or refresh token.
- `GET /v1/me/entitlement`: authenticated account lookup and RSA-SHA256 signature in the exact canonical format expected by Android.
- `GET /v1/payments/catalog`: server-owned IDR VIP plan catalog.
- `POST /v1/payments/orders`: authenticated **Midtrans Snap IDR** checkout; returns `checkout_url` and `snap_token` when Sandbox/Production credentials are configured.
- `POST /v1/payments/midtrans/webhook`: validates the Midtrans notification signature with `MIDTRANS_SIGNATURE_SECRET_KEY`, then re-fetches transaction status from Midtrans Core API before settling an order or granting VIP.
- `POST /v1/payments/paypal/capture` and `POST /v1/payments/paypal/webhook`: optional legacy/international PayPal flow; not the default Indonesia checkout.
- `GET /v1/payments/orders`: account-scoped payment history.
- `POST /v1/payments/webhook`: retained generic timestamped HMAC-SHA256 contract for non-PayPal integrations; it cannot settle PayPal orders.
- `GET /healthz`: database-aware readiness probe. It executes `SELECT 1` and returns HTTP 200 with `database: ok`, or HTTP 503 when PostgreSQL is unavailable.

Tokens are random opaque values; only SHA-256 hashes are stored. Access token default lifetime is 15 minutes; refresh lifetime default is 30 days. The server never sends OTP values back to the client and does not log bearer tokens, OTPs, or email addresses.

## Capacity and connection-pool configuration

The API uses one PostgreSQL pool per Node.js process. Configure `PG_POOL_MAX`, `PG_IDLE_TIMEOUT_MS`, and `PG_CONNECTION_TIMEOUT_MS` per deployment. The source/default pool remains 10 connections per process. The isolated capacity workflow compares pool sizes 10 and 20 on a disposable PostgreSQL 16 database; a pool size of 20 is not a global production default and must only be selected after checking PostgreSQL `max_connections`, replica count, migration/backup headroom, and the completed comparison report.

`GET /healthz` checks PostgreSQL with `SELECT 1`; it is database-aware and not merely a Node.js process liveness probe. Keep process-liveness and dependency-readiness checks distinct in external monitoring.

## Setup

1. Provision PostgreSQL 16 and a domain with HTTPS termination (Caddy, nginx, or a managed load balancer). Do not expose port 8080 directly to the public internet. The container image runs the migration runner before starting the API; local/manual deployments should still run `npm run migrate` explicitly before `npm start`.
2. Create a Google OAuth **Web application** client. Set `GOOGLE_WEB_CLIENT_ID` to its client ID; do not put a client secret in the APK.
3. Generate a 2048-bit-or-stronger RSA key pair. Keep the private key in a secret manager / mounted secret file. Configure the matching public key (X.509 SubjectPublicKeyInfo DER, Base64) in Android build property `KEEYX_VIP_PUBLIC_KEY_BASE64`.
4. Copy `.env.example` to `.env` and set every required value. Generate `OTP_HMAC_SECRET` from a cryptographically secure random source (at least 32 bytes). Configure a real SMTP sender.
5. Apply the complete ordered migration chain using `npm run migrate` with a migration-capable database role. The current runner registers migrations 001–056 and tracks applied files in `keeyx_schema_migrations`; do not apply only the first two files or replay migrations manually. The runtime DB role should have only the permissions required by the schema.
6. Install dependencies with `npm ci` after creating and committing a lockfile in your deployment repository; run `npm test`, then `npm start` behind HTTPS.
7. Configure Android build with the public API origin only: `-PkeeyxApiBaseUrl=https://api.your-domain.example` and `-PkeeyxVipPublicKeyBase64="$KEEYX_VIP_PUBLIC_KEY_BASE64"`.

For local container development, copy `.env.example` to `.env`, configure secrets, set `POSTGRES_PASSWORD`, then use `docker compose up --build`. Apply the migration with a one-off Node environment configured with `DATABASE_URL`; the sample compose intentionally does not auto-run schema changes at API startup.

## Important integration boundaries

- The current Android `/v1/auth/session` client sends `{provider, identity_token}`. This server intentionally accepts `provider=google`; email OTP uses the separate request/verify endpoints.
- The current Android OTP client sends `{email}` and receives `{challenge_id, expires_at}`, then sends `{challenge_id, code}` and receives the standard session grant.
- The current Android refresh client sends `{refresh_token}`; response is `{account_id, access_token, refresh_token, expires_at}`.
- The current Android logout client sends `{access_token?, refresh_token?}` and expects a JSON success body.
- VIP canonical payload is exactly `keeyx-vip-v1\n<account_id>\n<true|false>\n<expires_at>` without a trailing newline, signed using RSA-SHA256.

## Optional PayPal Sandbox setup (legacy/international only)

1. Use a PayPal Business/merchant account managed by an eligible adult account owner. Keep all credentials in the backend secret manager; never place them in Android or source control.
2. Create a PayPal REST app in Sandbox and set `PAYPAL_ENV=sandbox`, `PAYPAL_CLIENT_ID`, `PAYPAL_CLIENT_SECRET`, and the webhook ID created for the HTTPS listener `POST /v1/payments/paypal/webhook`.
3. Subscribe the webhook to `PAYMENT.CAPTURE.COMPLETED`. The backend verifies each notification using PayPal's `/v1/notifications/verify-webhook-signature` API before processing it.
4. Set HTTPS return/cancel URLs and configure all seven `PAYPAL_PRICE_VIP_*_USD` values as server-owned two-decimal USD prices. These are deliberately not calculated from IDR at runtime: an operator must approve the displayed USD prices and FX/fee policy first.
5. Apply `003_paypal.sql`, run tests, and use Sandbox buyer/merchant accounts for end-to-end tests. Switch to Live only after merchant eligibility, pricing, refunds, legal terms, and production webhook configuration have been reviewed by the responsible adult/business operator.

PayPal's Orders API is called only by this backend. The buyer approval URL is opened outside the app; after return, the authenticated app calls the backend capture endpoint. A verified `PAYMENT.CAPTURE.COMPLETED` webhook is an additional settlement path. Both paths share an idempotent database transaction so VIP is not extended twice.

## Not included / release blockers

The source repository does not contain live payment credentials, a PayPal merchant account, webhook registration, USD price approval, account-deletion workflow, distributed abuse throttling, device-risk policy, production TLS/proxy configuration, offsite backup/restore drills, or monitoring guarantees. Midtrans and Admin/MFA code are present, but this does not mean a transaction or administrator enrollment has been exercised end-to-end against a live user account. Hosted deployment status must be checked in the relevant Railway environment; a GitHub source update on `keeyx-gptx` is not itself a deployment. VIP must only be activated by a verified payment/admin workflow. Do not edit production VIP rows manually.


## Indonesia-first payments (Midtrans Sandbox)

The primary `/v1/payments/orders` checkout now creates an IDR Midtrans Snap transaction. The API returns `checkout_url` and `snap_token`; the client opens the hosted checkout page. The actual payment methods shown are controlled by the merchant's Midtrans account/dashboard activation. Available methods can include QRIS, GoPay, ShopeePay, bank Virtual Accounts/transfers, retail outlets, and cards; do not promise every channel until it is enabled and approved for the merchant.

Configure `MIDTRANS_ENV=sandbox`, `MIDTRANS_SERVER_KEY`, `MIDTRANS_CLIENT_KEY`, and `MIDTRANS_SIGNATURE_SECRET_KEY` on the backend only. The signature secret is used for SHA-512 notification validation and is distinct from the Server Key used for authenticated Snap/Core API requests. Snap checkout uses `https://app.sandbox.midtrans.com` in Sandbox and `https://app.midtrans.com` in Production. Core API status verification uses `https://api.sandbox.midtrans.com` and `https://api.midtrans.com`, respectively. Production requires approved merchant onboarding and production credentials. The notification endpoint is `POST /v1/payments/midtrans/webhook`. It validates Midtrans's SHA-512 signature, then fetches the transaction status directly from Midtrans before changing the local order or granting VIP. Only `settlement`, or `capture` with `fraud_status=accept`, grants VIP. Pending notifications do not grant access.

Migration `004_midtrans.sql` adds the Midtrans order reference. Apply migrations in order using `node src/migrate.js`. Do not expose Server Key or Client Key in the Android APK. For production, configure the notification URL in the Midtrans dashboard to the HTTPS endpoint above, enable only merchant-approved methods, and test success/pending/expire/cancel/duplicate callbacks in Sandbox. Refunds, chargebacks, and settlement reconciliation remain production launch requirements.

The previous PayPal implementation remains optional legacy/international code; the default checkout path is now Midtrans IDR. Do not activate PayPal for Indonesia unless a separate international pricing and merchant review is completed.

## Server-authoritative online match results (PHASE401 partial)

Both online match modes now ignore client-authored goals/cards/saves and derive the final result from the locked server-owned match snapshot:

- **Live (`live=true`):** `src/online-live-engine.mjs` replays the versioned `keeyx-live-poisson-v1` simulation from canonical 11+13 teams, server nonces and ordered `online_live_events`; actions are validated against the stored roster.
- **Non-Live (`live=false`):** `src/online-match-engine.mjs` replays the versioned `keeyx-poisson-v1` model corresponding to Android `LocalMatch` / `MatchEngine` / `Tactics` / `Stamina`, including the canonical 13-player bench. The server-owned nonce, lineup, neutral server-side profile, tactics and substitution plan are the inputs.

`POST /v1/online/matches/{id}/result` settles the server-generated result in the existing statistics, GM reward, league table and All Rank transaction. The first authenticated participant to request finalization causes the deterministic settlement once; later calls verify and return the persisted result. Android Live Match uses `reportLive()` and All Rank/Online League use `reportServerResult()`; none sends a goals array. The clients validate the receipt and use server goals/scores to render the final result.

The result is persisted in `online_match_results` (migration `056_online_match_server_results.sql`) as a versioned HMAC-SHA256 attestation binding the match ID, engine version, seed, canonical team-snapshot hash, event-log hash, signature key ID, final score and goal events. Signing keys are independent from OTP and are loaded from the server-only `ONLINE_RESULT_HMAC_KEYRING` JSON object; `ONLINE_RESULT_HMAC_ACTIVE_KEY_ID` selects the key for new results. Each key value must be exactly 64 hex characters (32 random bytes). Retain old key IDs while historical receipts need verification. Retry verification checks the key ID in both the DB row and the signed canonical payload. There is no random process fallback; finalization fails closed if no active signing key is configured.

Automated coverage includes both Java/JavaScript golden vectors, deterministic replay, roster/event/substitution tampering, keyring parsing/rotation, HMAC attestation verification, and backend↔Android settlement contracts. PostgreSQL 16 clean-install CI applies migration 056.

**Scope and release limits:** source-level authority is implemented for both modes, but two-authenticated-device Live and non-Live E2E sessions plus physical-device validation have not been completed. This does not complete all anti-cheat. Competitive-save remains fail-closed pending trusted Xsave parsing/roster lineage validation, and account ban/session-revocation/history/appeal workflows remain separate release blockers.
## Admin API foundation (Phase 47)
Set `ADMIN_EMAILS` as a comma-separated server-side allowlist of verified operator account emails. Admin requests use a normal authenticated KeeyX bearer session and are rejected unless the account email matches the allowlist. Apply migrations with `node src/migrate.js`; the runner includes `006_wallet_vip_purchase.sql` and `007_admin_console.sql`.

Admin endpoints include `GET /v1/admin/overview`, `GET /v1/admin/orders?status=...`, `GET /v1/admin/accounts?email=...`, `GET/PUT /v1/admin/catalog`, `GET/POST /v1/admin/promotions`, and `POST /v1/admin/accounts/{uuid}/vip`. Catalog changes are used by checkout and Wallet VIP purchase. Promotion prices are time-bounded and capped at 80%. The 365-day `vip-365d` plan is capped at IDR 1,200,000 at three layers: server-side Admin catalog updates, public catalog responses, the shared checkout/Wallet plan lookup, and a PostgreSQL CHECK constraint; migration 054 corrects existing catalog rows before migration 055 installs the database constraint. The browser input limit is only a usability aid. Admin VIP grant/revoke actions require a reason and are written to the audit log. The `/admin` graphical console is served from same-origin static assets. Access is protected by verified-account allowlisting, role checks, rate limiting, audit events, and MFA/TOTP.

## Admin dashboard (Phase 48)
After deploying the backend and configuring `ADMIN_EMAILS` plus `ADMIN_ROLE_MAP` server-side, open `https://<your-api-host>/admin`. The console supports email OTP request/verification for the allowlisted KeeyX account and an alternate short-lived Bearer-token entry path. After email verification, an owner can enroll an authenticator through **Siapkan MFA**, then confirm the six-digit TOTP through **Aktifkan MFA**. Access tokens are held only in page memory and are not persisted to local/session storage; closing or reloading the page clears the session. All dashboard data and mutations continue through the authenticated `/v1/admin/*` API. Never publish OTPs, TOTP secrets, bearer tokens, or allowlist values.

### Admin security additions (Phase 49)
Apply migration `008_admin_approvals.sql` through `npm run migrate`. Manual VIP grant/revoke requests require approval by a different allowlisted admin. Configure at least two independently controlled admin accounts if dual-person approval is required; a single admin cannot approve its own request. Audit history is available at `GET /v1/admin/audit`. MFA/TOTP is implemented for the admin console and protected admin API routes. Catalog/promotion dual-approval is a separate control and must not be assumed merely because MFA is enabled.

### Admin MFA and owner access

The admin MFA setup endpoints are `POST /v1/admin/mfa/setup` and `POST /v1/admin/mfa/confirm`. They require an authenticated allowlisted account with the `owner` role. Set `ADMIN_MFA_ENCRYPTION_KEY` to 32 cryptographically random bytes encoded as 64 hex characters; it is used to encrypt stored TOTP secrets with AES-256-GCM. `ADMIN_EMAILS` and `ADMIN_ROLE_MAP` remain server-side variables. An allowlisted email without an adequate role is not an owner. Do not claim MFA enrollment is complete until the owner has scanned the authenticator secret and the server confirms activation.

### Admin Security Alert Center (Phase 53)
Set `ADMIN_ALERT_EMAILS` in the backend environment to approved comma-separated recipients to enable security alert email. The default rules are 5 warning events per 10 minutes and 2 critical events per 5 minutes. Owner + MFA can change thresholds; Auditor can view incidents; Operator can acknowledge and resolve them. Apply migration 012 before enabling this feature in a deployed environment.

## Database migrations and VIP annual price guard

The migration runner `node src/migrate.js` tracks applied migrations and currently registers the complete ordered chain through `055_vip_annual_price_constraint.sql`. Migrations 049–050 add All Rank covering/lexicographic indexes. Migrations 051–053 maintain cloud-save revision heads, backfill existing saves, synchronize legacy writers, and avoid no-op trigger updates. Migration 054 corrects the persisted `vip-365d` catalog amount to **IDR 1,200,000**; migration 055 enforces that ceiling with a PostgreSQL CHECK constraint. The clean-install seed in `007_admin_console.sql` uses the same annual amount. Apply the runner only against the intended database and review migration output; do not manually alter production catalog rows.

## Database backup and disaster recovery (Phase 54)

Backups are created outside the API container by an operator on a trusted host with PostgreSQL client tools (`pg_dump`, `pg_restore`) installed. The archive is encrypted with AES-256-GCM; its 32-byte key is derived from `BACKUP_PASSPHRASE` using scrypt (N=32768, r=8, p=1). A SHA-256 sidecar detects file corruption before restore. Keep the passphrase in a secret manager, separate from the backup storage. Never commit backups, passphrases, or sidecars to Git.

```sh
export DATABASE_URL='postgresql://...'
export BACKUP_PASSPHRASE='use-a-long-random-secret-from-a-secret-manager'
export BACKUP_DIR='/secure/offsite-mounted/keeyx-backups'
export BACKUP_RETENTION_COUNT=14
npm run backup
```

Restore is destructive to objects in the target database. First create and verify a separate recovery target, then explicitly confirm its connection string:

```sh
export DATABASE_URL='postgresql://.../keeyx_recovery'
export RESTORE_CONFIRM=RESTORE_KEEYX_DATABASE
npm run restore -- /secure/offsite-mounted/keeyx-backups/keeyx-<timestamp>.kxbak
```

The `.kxbak`, `.tag`, and `.sha256` files must be kept together. A successful restore verifies SHA-256 and GCM authentication before invoking `pg_restore`. Use a separate recovery database first; do not test restores over production. The scripts do not upload offsite, schedule jobs, or guarantee point-in-time recovery. Configure encrypted offsite replication, access controls, monitoring, and periodic restore drills with the hosting provider. PostgreSQL WAL archiving/PITR is a separate production setup.

### Backup operations status store (Phase 63)

The admin Backup & Storage panel reads operational status from a shared local JSON store. Configure `BACKUP_STATUS_FILE` to a durable path mounted read/write by the API and the trusted backup operator/worker. The API reads it only; it never creates or changes operational status. The store retains the latest status for `scheduler`, `verification`, and `recovery`, plus up to 200 recent events. File permissions should restrict access to the API and backup operator service accounts.

A trusted job reports its result after completing the corresponding operation:

```sh
node ops/record-backup-status.mjs scheduler success "Scheduled backup completed"
node ops/record-backup-status.mjs verification success "Archive and checksum verified"
node ops/record-backup-status.mjs recovery success "Isolated recovery drill passed"
```

Use `running`, `success`, `failed`, or `skipped` as status. The CLI is a reporting interface, not proof that a backup or restore actually succeeded; invoke it from the real job only after checking that job's exit status and verification result. All API reads require authenticated admin access, Auditor role or higher, and MFA. The store is local-file based: in multi-host/container deployments, mount the same durable shared volume or replace it with a transactional database store before relying on cross-instance reporting. No scheduler, cloud provider, or recovery drill is automatically started by this phase.

## Recovery drill scheduling policy (Phase 67)

The policy evaluator is deliberately opt-in and does not launch a destructive recovery by itself. Configure `RECOVERY_DRILL_SCHEDULE_ENABLED=true`, `RECOVERY_DRILL_INTERVAL_DAYS` (1–365, default 30), `RECOVERY_DRILL_UTC_HOUR` (0–23, default 03), `RECOVERY_DRILL_UTC_MINUTE` (0–59, default 00), `RECOVERY_DRILL_REQUIRE_VERIFICATION` (default true), and `RECOVERY_DRILL_MAX_VERIFICATION_AGE_HOURS` (1–2160, default 168). The evaluator only returns eligible during the exact configured UTC minute, after the interval elapsed, with no recovery already running and (by default) a recent successful backup verification.

Run `npm run backup:recovery-policy` from the backend directory to print a read-only decision. An external scheduler may invoke this evaluator at the configured UTC time and launch `npm run backup:recovery-drill -- <archive>` only when `decision.eligible` is true and an operator-managed archive reference has been selected. The actual drill still requires the dedicated empty recovery database, cloud credentials, passphrase, and explicit `RECOVERY_TARGET_CONFIRM=ISOLATED_EMPTY_RECOVERY_DATABASE`. This phase does not install a cron job, start a background daemon, select an archive automatically, or run a production recovery. Keep the policy evaluator and drill on a trusted operator host with a persistent shared `BACKUP_STATUS_FILE`.


### Backup & recovery failure alerts

Failed backup, verification, recovery-drill, and recovery-scheduler status events are appended to a local alert queue (`BACKUP_ALERT_FILE`, defaulting to `<BACKUP_STATUS_FILE>.alerts.json`). The queue is durable on the configured filesystem and retains up to 500 recent alerts. Configure `SMTP_HOST`, `SMTP_PORT`, `SMTP_SECURE`, optional `SMTP_USER`/`SMTP_PASS`, `SMTP_FROM`, and comma-separated `BACKUP_ALERT_EMAILS` to enable email delivery. Run `npm run backup:alerts:dispatch` from a trusted operator scheduler to send pending alerts; delivery retries are capped at five attempts per alert. Without SMTP configuration, alerts remain pending and the dispatcher reports `not_configured`. Protect the queue file with the same filesystem permissions and persistence policy as the backup status store. This is an operator-run dispatcher, not an automatically installed cron job.

Alert queue records are separate from the operational status history. The dispatcher sends only failed-operation notices; it never includes connection strings, passphrases, tokens, or backup contents in email. Review the queue file and delivery result as part of routine operations.


## Manual Wallet top-up

New Wallet top-ups use **manual bank transfer and admin verification**, not Midtrans Snap.
Configure \`TOPUP_BANK_NAME\`, \`TOPUP_BANK_ACCOUNT_NAME\`, and \`TOPUP_BANK_ACCOUNT_NUMBER\`
on the backend. The app collects amount, sender name, and bank transaction reference; the API
creates a pending request but never credits balance from user input or a reference alone.
An admin with \`approver\` role and verified MFA must compare the request with the actual bank
record, then approve or reject in \`/admin\`. Approval updates Wallet balance and ledger in one
database transaction. References are unique, pending requests are capped at three per account
per rolling 24 hours, and reviews are audited. Wallet balance is internal app credit, not cash
or a withdrawable bank balance.

Midtrans remains available for separate direct VIP checkout only.

 
## Account session security

Account settings offers two separate actions: local logout revokes the current session, while
**logout from all devices** calls the authenticated `POST /v1/auth/logout-all` endpoint to revoke
every active session belonging to the current account. The client refreshes a near-expiry access
token before requesting revocation. This device then clears its encrypted local session and cached
VIP state regardless of network outcome; the UI distinguishes confirmed server revocation from a
local-only logout.
