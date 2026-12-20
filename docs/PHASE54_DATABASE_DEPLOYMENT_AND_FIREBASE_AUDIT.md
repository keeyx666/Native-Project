# PHASE54 — Database Deployment & Firebase Audit

Date: 2026-12-20
Branch: feature/manual-wallet-topup
Status: repository/configuration audit complete; live database status unknown; no runtime/database changes

## 1. Executive result

The checked-in KeeyX backend is designed to run on an operator-managed PostgreSQL 16 database, commonly as a Docker service on a VPS. The Firebase console project shown by the owner is a separate project, but the available screenshot shows the Cloud Firestore onboarding screen with a `Create database` button; it does not show an initialized Firestore database. Repository inspection found no verified Firebase Authentication or Firestore client/database integration for account or Online League persistence.

Therefore PostgreSQL remains the documented source of truth for accounts, sessions, KXP wallet, VIP, Online League, and cloud saves. Do not create a second GM/account store in Firestore.

## 2. What repository configuration proves

- `backend/docker-compose.yml` provisions PostgreSQL 16 as the `db` service with a persistent Docker volume named `keeyx_db` and connects the Node API through `DATABASE_URL`.
- `backend/deploy/DEPLOY_VPS.md` documents one VPS deployment: Caddy HTTPS -> Node API -> PostgreSQL Docker service.
- `backend/.env.example` requires `DATABASE_URL`, Google OAuth Web Client ID, OTP HMAC secret, SMTP, and VIP private key. It has no Firebase Auth or Firestore configuration.
- `backend/src/server.js` imports `pg` and creates a PostgreSQL pool from `DATABASE_URL`. Email OTP and Google ID-token verification create KeeyX accounts in PostgreSQL and issue PostgreSQL-backed sessions.
- `backend/migrations/001_initial.sql` defines `accounts.id UUID`; sessions and wallet/payment account references use UUID.
- `backend/migrations/018_online_match_rank.sql` defines Online Queue and Online Match account references as UUID.
- The backend has an optional Firebase Cloud Messaging setup path using `FIREBASE_PROJECT_ID` and `GOOGLE_APPLICATION_CREDENTIALS`; this is push-notification integration only, not evidence of Firestore or Firebase Authentication being the account database.
- `backend/README.md` explicitly describes the backend as an operator-hosted PostgreSQL service, not a live hosted service.

## 3. What the Firebase screenshots establish

- Firebase project name: KeeyX.
- Project ID shown: `keeyx-27481`.
- Billing plan shown: Spark.
- Cloud Firestore page shows `Create database`, so Firestore is not yet initialized in the screenshot.
- The screenshots do not establish whether Firebase Authentication providers, Android app registration, Cloud Messaging, or other Firebase products are configured.
- A Firebase project existing in Console does not by itself mean the KeeyX Android APK or backend is connected to it.

Do not share service-account JSON, private keys, API credentials, or `.env` values in chat or commit them to Git.

## 4. Critical database migration finding

`backend/src/migrate.js` applies all migration files 001 through 034 sequentially and has no migration-history/version ledger, no per-file checksum, no advisory lock, and no dry-run/status mode.

`backend/deploy/setup-vps.sh` starts the PostgreSQL container and then automatically runs `node src/migrate.js` as part of initial setup.

The checked-in migration chain has a confirmed type conflict: migration 001 defines `accounts.id UUID`, while migration 020 declares several BIGINT foreign keys to `accounts(id)`. The source-defined clean-install path therefore appears blocked at migration 020 unless the actual deployment uses a different schema or an untracked patch. Because setup-vps.sh invokes the migration runner automatically, do not run this setup script against a valuable database until the migration chain is repaired and reviewed.

The README also instructs operators to run the migration runner, so this warning applies to both first-time setup and manual upgrades.

## 5. What is still unknown about the live environment

The repository and screenshots cannot establish:
- whether a VPS or PostgreSQL database has actually been provisioned;
- whether the API is deployed and which API origin the Android build uses;
- whether a production database exists, its host/version, and its real column types;
- which migrations were applied, partially applied, or manually altered;
- whether account, league, wallet, VIP, or match records already exist;
- whether the Firebase project is registered to an Android app or used by a deployed backend;
- whether FCM credentials are configured on the server.

No live database connection or Firebase project API access was available in this audit. No claim is made that production is healthy, migrated, or backed up.

## 6. Safe operator evidence needed before schema changes

Ask the person who owns the hosting/VPS setup to provide a sanitized read-only report. Do not paste passwords, full connection strings, private keys, service-account files, or tokens.

Required evidence:
1. Hosting status: whether a VPS exists and whether Docker Compose is running.
2. PostgreSQL version from `SELECT version();`.
3. For `accounts.id`, `sessions.account_id`, and every account-owned Online League column, the data type and foreign-key definitions from `information_schema` / `pg_constraint`.
4. A list of migration files known to have been applied, if any deployment ledger exists; the current repository runner itself does not create one.
5. Approximate row counts for affected Online League tables; do not export user emails or private payloads.
6. API deployment status and Android API base URL name/value only if it is a public non-secret URL; never share tokens or credentials.

If no VPS/database exists yet, treat the repository as source-only and fix the clean-install migration chain before first deployment. If a live database exists, capture and verify an encrypted backup and read-only schema baseline before designing a forward migration.

## 7. Firebase recommendation

Keep Firebase as optional supporting infrastructure only unless a separate architecture decision is made. Current safe boundary:
- PostgreSQL: canonical accounts, sessions, GM ledger, Online League, KXP, VIP, and cloud career-save metadata/payloads.
- Firebase Cloud Messaging: optional push delivery only, using server-held service credentials.
- Firebase Analytics: optional product analytics after privacy/consent review.
- Firestore: not initialized in the screenshot and not needed for the current Online GM design.
- Firebase Authentication: not the current backend auth source; current login verifies Google ID tokens or email OTP in the KeeyX API.

Do not split GM balance or ledger writes between PostgreSQL and Firestore. Cross-database transactions would introduce consistency and replay risks.

## 8. PHASE54 outcome and next gate

PHASE54 establishes the documented deployment architecture and identifies a migration-runner release blocker. The next safe work is a source-only clean-install migration remediation plan and test harness, followed by PostgreSQL local/CI integration tests. Do not run migrations against production or add GM DDL until the schema migration chain is deterministic and verified.

The approved All Rank fee remains 25,000,000 GM per club per season. No GM database tables, Firebase database, backend runtime code, Android UI, or production database was changed in this phase.