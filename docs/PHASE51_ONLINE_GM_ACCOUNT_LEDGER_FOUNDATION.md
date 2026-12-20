# PHASE51 — Online GM Account & Ledger Foundation

Date: 2026-12-20
Branch: feature/manual-wallet-topup
Status: schema audit and implementation gate; no runtime/database changes

## Objective

Establish the server-authoritative foundation for Online GM without touching IDR KXP, VIP, online transfer budgets, competitive points, or offline .Xsave finances.

Approved economy inputs:
- All Rank entry fee: 25,000,000 GM per club per season.
- Full 20-club entry pool: 500,000,000 GM.
- Prize allocation: 485,000,000 GM; disclosed reserve: 15,000,000 GM.
- Match reward proposal and 95,000,000 GM season issuance cap remain as specified in PHASE49.

## 1. Repository schema audit — blocking issue

The current migration chain has an account identity type inconsistency:

- `backend/migrations/001_initial.sql` creates `accounts.id` as UUID and `sessions.account_id` as UUID.
- `backend/migrations/002_payments.sql` and `005_wallet.sql` also use UUID account references.
- `backend/migrations/020_online_leagues.sql` declares `online_leagues.created_by`, `online_league_members.account_id`, and `online_league_standings.account_id` as BIGINT references to `accounts(id)`.
- `backend/migrations/028_online_transfer_finances.sql` declares `online_league_club_budgets.account_id` as BIGINT referencing `accounts(id)`.
- The inspected `backend/src/server.js` passes authenticated `account.id` directly into those online-league queries.

PostgreSQL cannot create a foreign key between UUID and BIGINT columns. The migration history therefore does not provide a coherent account-ID contract for the online-league subsystem. A GM migration must not guess which identity type is canonical or introduce a third account identity representation.

**Gate:** resolve and verify the account-ID contract across the complete migration chain and deployed database before adding production GM foreign keys or wiring any GM endpoint. Do not rewrite already-applied migrations in place. Prepare a forward-only compatibility migration based on the actual deployed schema and a backup/rollback plan.

## 1A. Follow-up repository verification (2026-12-20)

The source-level audit was repeated before implementation:

- `backend/migrations/001_initial.sql` defines `accounts.id UUID PRIMARY KEY` and `sessions.account_id UUID` referencing it.
- `backend/migrations/005_wallet.sql` uses UUID account foreign keys for the IDR wallet, confirming that the wallet identity path follows the UUID definition.
- `backend/migrations/020_online_leagues.sql` declares `created_by`, member account IDs, fixture home/away account IDs, and standings account IDs as BIGINT foreign keys to `accounts(id)`.
- `backend/migrations/028_online_transfer_finances.sql` also declares transfer-budget account IDs as BIGINT foreign keys to `accounts(id)`.
- `backend/src/server.js` passes authenticated `account.id` into online-league membership queries and registration paths; it does not establish a verified UUID-to-BIGINT mapping in the inspected code.
- `backend/src/migrate.js` runs the migration files in sequence and contains no migration-history/version guard. It does not provide evidence of which schema is currently deployed or which historical migrations have already been applied.

This confirms the repository-level mismatch but **does not establish the live database's actual column types or existing data**. A GitHub source inspection cannot substitute for a read-only schema inspection of the deployed PostgreSQL database. No canonical numeric account key or UUID/BIGINT mapping is assumed here.

**Implementation decision:** stop before production GM DDL. Do not add a GM foreign key against a guessed account type, do not alter migrations 001/020/028 in place, and do not add a speculative identity mapping. The next safe prerequisite is an authorized read-only schema/migration-state report from the target database, followed by a forward-only compatibility design and backup/restore validation. Until that is available, no runtime or database change is made.

## 1B. Full migration-chain account-reference inventory

A repository-wide scan of migrations 001–034 found the mismatch is not isolated to one table:

- UUID references consistent with `accounts.id UUID`: migrations 001–012 (account/session, payments/wallet, admin/security), 014, 018, and 034.
- BIGINT foreign-key references to `accounts(id)`: migration 020 (`created_by`, league members, fixtures, standings); migration 022 (league movements); migration 024 (league rewards/stats); migrations 026–030 (transfers, offers, transfer budgets, contracts, push device tokens); migration 031 (European qualifications).
- Migrations 016 and 017 also declare `account_id BIGINT` fields without a foreign key to `accounts(id)`; their identity semantics require separate source tracing and must not be assumed to be the primary account key.
- Migration 034 returns to UUID account foreign keys for cloud career saves.

The repository migration runner (`backend/src/migrate.js`) applies all 34 SQL files sequentially, without a migration ledger/version table or conditional compatibility logic. Since migration 020 attempts BIGINT foreign keys to the UUID primary key defined in migration 001, the checked-in clean-install migration chain is internally inconsistent at that point unless an external schema change or untracked setup step exists. The code repository alone cannot prove whether production was created from this exact chain, manually patched, or has a different schema.

**Conclusion:** this is a broader migration-chain integrity issue, not merely a GM-specific blocker. Before GM tables or production migration changes, the project needs a dedicated account-identity remediation audit covering every affected table and all application query parameters. Do not change the UUID primary key, cast account IDs, or rewrite historical migrations as a shortcut.

## 2. Required GM data model

After the identity gate is resolved, add dedicated tables (names are reserved design names; final DDL must use the verified canonical account key):

### `online_gm_accounts`
- One row per account.
- Primary/foreign key to the canonical account identity.
- `balance BIGINT NOT NULL DEFAULT 0 CHECK (balance >= 0)`.
- `created_at` and `updated_at` timestamps.
- No client write access.

### `online_gm_ledger`
- UUID event/row identifier.
- Canonical account foreign key.
- Entry type restricted to explicit values such as `match_reward`, `season_entry_fee`, `season_prize`, `refund`, and `reversal`.
- Signed delta or debit/credit representation with a strictly validated positive magnitude; never accept arbitrary client-supplied values.
- Balance-after snapshot for audit and reconciliation.
- Required unique idempotency/event key.
- Optional season and fixture references where applicable.
- Structured reason/metadata, server timestamp, and reference to the compensating event for reversals.
- Append-only application policy; corrections are compensating rows, never edits/deletes.

### `online_gm_season_issuance`
- Season-scoped accounting of reward issuance.
- Atomic enforcement of PHASE49's 95,000,000 GM season cap for the applicable 20-club schedule.
- Separate accounting from prize pool contributions and transfer budgets.

## 3. Transaction and integrity requirements

- Create the GM account lazily or during trusted account provisioning; do not initialize from KXP, VIP, transfer budget, .Xsave, or client data.
- Every credit/debit locks the GM account row and writes the ledger row in the same database transaction.
- Update balance only from a server-calculated ledger event; enforce non-negative balances at both application and database level.
- Use a unique event key so retries and concurrent workers cannot double-credit.
- Entry debit, ledger event, and league registration must later be atomic.
- A failed ledger insert, balance update, or issuance-cap check must roll back the whole transaction.
- Reversals append compensating entries and preserve the original event.
- Read APIs must derive balances from the authoritative account row and provide ledger history; no balance mutation API is exposed to clients.
- Add reconciliation checks comparing account balances to ledger totals and alert on any mismatch.

## 4. Strict currency separation

The GM implementation must not:
- reuse `wallet_accounts` or `wallet_ledger` (those are IDR-only);
- alter KXP top-up or VIP purchase flows;
- use `online_league_club_budgets` (transfer funds);
- read or write offline Master League `.Xsave` money;
- convert GM to/from IDR, KXP, or rank points;
- grant a GM multiplier for VIP.

## 5. Required work before production DDL

1. Inspect the actual deployed database schema and migration history, not only the repository files.
2. Decide and document the canonical account ID type.
3. Reconcile the UUID/BIGINT references through a forward-only migration plan that preserves existing account, session, league, fixture, and transfer data.
4. Run the complete migration chain against a clean PostgreSQL database and run an upgrade test against a representative existing database.
5. Only after those checks pass, add the GM account/ledger migration and database integration tests.

## 6. Acceptance tests for the eventual implementation

- New account receives exactly one zero-balance GM account.
- Existing account balances are not imported from any other currency.
- Positive credit and debit update balance and ledger atomically.
- Debit above available balance is rejected.
- Concurrent duplicate event requests create exactly one ledger event.
- Ledger history cannot be updated/deleted through application paths.
- Compensating reversal preserves both original and reversal records.
- Season issuance cap is enforced under concurrent transactions.
- UUID/BIGINT migration compatibility is tested against clean and upgrade databases.
- KXP wallet, VIP, transfer budgets, rank points, and .Xsave fixtures remain unchanged.

## 7. Explicit status

This PHASE51 commit is an audit/design gate only. No SQL migration, database mutation, GM account creation, GM issuance, API, or Android UI has been added. This is intentional: implementing the ledger before resolving the account identity mismatch could make the existing migration chain or production data unsafe.

PHASE49 remains the approved economy specification. PHASE50 remains the match-settlement audit and is still required before match reward issuance.
