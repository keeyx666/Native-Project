# PHASE55 — Migration Runner Hardening

Date: 2026-12-20
Branch: feature/manual-wallet-topup
Status: runner implementation committed; PostgreSQL integration test not executed

## Changes

`backend/src/migrate.js` now:
- Uses one dedicated PostgreSQL connection for the full run.
- Acquires a session-level advisory lock before inspecting or applying migrations.
- Creates `schema_migrations` with filename, SHA-256 checksum, and applied timestamp.
- Applies each migration and its ledger insert in one transaction.
- Rolls back the current migration and stops immediately on failure.
- Refuses to replay a migration if its current source checksum differs from the recorded checksum.
- Refuses to apply migrations to a database that already has application tables but no migration history; this is a fail-closed guard for legacy/untracked databases.
- Supports `node src/migrate.js --status` to report applied/pending migrations after the ledger check.
- Keeps the ordered migration list explicit and visible in source.

## Important operational limitation

The migration runner is safer, but it does not fix the existing migration 020 UUID/BIGINT conflict. A fresh database will still stop at the first incompatible migration; the runner will roll back that file and preserve successful earlier migration records. Do not run against a production database until the migration source chain is corrected and reviewed.

Existing databases created by the old runner have no `schema_migrations` history. They are intentionally rejected by the new runner. Do not set a blind baseline or delete tables to bypass this guard. A separately reviewed baseline procedure must compare the live schema and applied migration state before inserting historical ledger records.

`--status` also performs the ledger existence check and therefore may create an empty `schema_migrations` table on a fresh database. It does not execute pending migration SQL.

## Commands

- Apply: `cd backend && npm run migrate`
- Status: `cd backend && npm run migrate -- --status`

Both commands require the operator-configured `DATABASE_URL`. Never paste credentials into chat or source control.

## Verification status

GitHub source read-back confirms the runner implementation is present. No PostgreSQL service or target database was available in this session, so no migration execution, clean-install test, upgrade test, or full backend test suite is claimed.

## Next blocker

PHASE56 must resolve the UUID account-reference definitions across the clean-install migration chain and add a deliberate legacy-database baseline/upgrade strategy. Only after PostgreSQL integration tests pass may GM account/ledger DDL begin. The approved All Rank entry fee remains 25,000,000 GM per club per season.

## Scope boundary

No production database was accessed. No Firebase Firestore database was created. No account, KXP, VIP, `.Xsave`, transfer-budget, Online League, or GM records were modified.