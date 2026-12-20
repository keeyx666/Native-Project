# PHASE52 — Account Identity Remediation Audit

Date: 2026-12-20
Branch: feature/manual-wallet-topup
Status: source audit complete; remediation design gate; no runtime/database changes

## Objective
Trace account identity from authentication through sessions, Online League registration, fixtures, transfers, push tokens, cloud saves, and career identity records. Define a safe remediation boundary before adding Online GM accounts or ledger rows.

## 1. Verified authentication identity source

backend/migrations/001_initial.sql defines accounts.id as UUID and sessions.account_id as UUID with a foreign key to accounts.
backend/src/server.js creates accounts through email OTP and Google sign-in using INSERT INTO accounts ... RETURNING id. issueSession stores that returned ID in sessions.account_id. authenticatedAccount joins sessions to accounts and returns SELECT a.id. Therefore authenticated account.id is the UUID primary key from accounts.id in the source-defined auth model.
The same UUID identity is used consistently by wallet, payment, VIP, admin/security, online match rank, and cloud-career-save migrations.

## 2. Confirmed schema mismatch affecting Online League

The following checked-in migrations define BIGINT account references that directly reference accounts(id), although the account primary key is UUID:
- 020_online_leagues.sql: created_by, member account_id, fixture home_account/away_account, standings account_id.
- 022_online_league_movements.sql: movement account_id.
- 024_online_league_rewards_stats.sql: season-award and account-total account_id.
- 026_online_player_transfers.sql: from_account and to_account.
- 027_online_transfer_offers.sql: transfer-offer account references.
- 028_online_transfer_finances.sql: club-budget account_id.
- 029_online_player_contracts.sql: wage-budget and player-contract account_id.
- 030_push_device_tokens.sql: push-token account_id.
- 031_online_european_qualifications.sql: qualification account_id.

Migrations 016 and 017 also contain BIGINT account_id fields without foreign keys. Their career_id context suggests a separate career identity domain, but no mapping to the UUID account key was established. Do not convert those fields without tracing their actual writers and readers.
Migration 018 uses UUID consistently for online match account IDs. Migration 034 uses UUID for cloud career saves.

## 3. Runtime path evidence

backend/src/server.js confirms:
- Email OTP and Google sign-in return the UUID accounts.id.
- Session issuance stores that UUID.
- Authenticated requests retrieve the same UUID through sessions.account_id.
- registerSystemLeague passes account.id directly into online_league_members.account_id and online_league_standings.account_id queries/inserts.
- The same registration path reads member account IDs and writes them to fixture home/away account columns.
- Season finalization propagates the member account ID to movements, awards, totals, and competition qualifications.
- Push registration uses authenticated account.id for the push-token account column.
- No verified UUID-to-BIGINT mapping or conversion layer was found in the inspected runtime source. Passing a UUID string into a BIGINT column is not a valid identity strategy.

## 4. Migration-runner risk

backend/src/migrate.js applies migrations 001–034 sequentially but does not maintain a migration history/version table or provide a conditional compatibility layer. The checked-in clean-install chain reaches the BIGINT-to-UUID foreign-key mismatch at migration 020. PostgreSQL requires compatible referenced and referencing key types, so this is a clean-install blocker unless an external/untracked schema change exists.
The repository does not prove the live database's actual schema, whether migrations were applied, or whether production has manual patches. No production assumptions are made.

## 5. Recommended identity contract

For application account ownership, the source-of-truth contract should remain accounts.id UUID because it is the primary key in migration 001; email OTP and Google auth create and return it; sessions, wallet, payment, VIP, admin/security, online match rank, and cloud saves already use it; and runtime authentication returns that UUID directly.
The Online League account-reference columns should be made compatible with this UUID contract through a carefully planned forward-only remediation. Do not introduce a parallel BIGINT account identity merely to satisfy the current erroneous foreign keys.
The BIGINT career identity fields in migrations 016/017 remain a separate unresolved domain until their call sites are traced.

## 6. Required remediation plan — not yet implemented

1. Establish a real migration ledger and baseline the target database's applied schema before any change.
2. Inspect actual deployed column types, constraints, indexes, row counts, and values for every affected table.
3. Identify whether deployed BIGINT values exist and whether a trustworthy mapping to UUID accounts exists. Never infer a mapping from row order, email hash, or numeric casts.
4. For clean installs, correct migration source so Online League account references use UUID consistently, while preserving separate career identity fields if they are truly non-account IDs.
5. For existing installations, design a forward-only migration based on the verified live schema. If BIGINT data exists, require an explicit, validated mapping table and integrity checks before replacing references.
6. Reconcile SQL parameters, result handling, sorting, fixture generation, movement, transfers, push registration, and UI/API serialization to the canonical UUID type.
7. Add PostgreSQL integration tests that apply the complete migration chain from empty state and upgrade a representative pre-existing database with fixture/account data.
8. Only after identity remediation passes, add Online GM accounts and ledger using UUID account references.

## 7. Safety rules

- Do not edit already-applied migrations in a live database as a substitute for a forward migration.
- Do not drop/recreate Online League tables or truncate account-linked data.
- Do not cast UUID strings to BIGINT or mint numeric IDs from UUID fragments.
- Do not create Firebase Firestore as a second source of truth for account identity or GM balance.
- Do not modify KXP, VIP, offline save finance, transfer budgets, or rank points as part of identity remediation.
- Do not run a production migration without a verified backup and rollback/recovery plan.

## 8. Acceptance criteria

- One canonical UUID account identity from auth through all account-owned Online League records.
- No foreign key references a UUID key from a BIGINT column.
- Every existing account-linked record is preserved or explicitly reconciled with auditable mapping evidence.
- Clean migration-chain test succeeds on PostgreSQL.
- Upgrade test succeeds against a representative existing database.
- Duplicate/retry/concurrent league registration tests remain green.
- KXP, VIP, cloud saves, career saves, roster snapshots, transfer budgets, and match history remain intact.
- Only after these criteria pass may PHASE53 begin GM account/ledger DDL.

## 9. Explicit status

This PHASE52 is an audit and remediation plan only. No SQL migration, backend code change, Firebase setup, production database operation, or Android UI change has been made. The approved All Rank entry fee remains 25,000,000 GM per club per season under PHASE49.