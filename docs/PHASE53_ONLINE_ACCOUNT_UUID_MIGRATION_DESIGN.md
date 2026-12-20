# PHASE53 — Online Account UUID Migration Design

Date: 2026-12-20
Branch: feature/manual-wallet-topup
Status: migration design and source inventory; no SQL/runtime changes

## 1. Decision

Canonical application account identity is `accounts.id UUID`, returned by email OTP/Google auth and `authenticatedAccount`. Every account-owned Online League table must use UUID for account references. Do not introduce a second numeric account identity.

The All Rank entry fee requirement is **25,000,000 GM per club per season**. This supersedes the earlier 5,000,000 GM draft value in PHASE49. GM remains separate from IDR KXP, VIP, transfer budgets, rank points, and offline save finance.

## 2. Confirmed affected columns

| Migration | Table | Column(s) |
|---|---|---|
| 020 | online_leagues | created_by |
| 020 | online_league_members | account_id |
| 020 | online_league_fixtures | home_account, away_account |
| 020 | online_league_standings | account_id |
| 022 | online_league_movements | account_id |
| 024 | online_league_season_awards | account_id |
| 024 | online_league_account_totals | account_id |
| 026 | online_player_transfers | from_account, to_account |
| 027 | online_player_transfer_offers | from_account, to_account |
| 028 | online_league_club_budgets | account_id |
| 029 | online_league_wage_budgets | account_id |
| 029 | online_player_contracts | account_id |
| 030 | push_device_tokens | account_id |
| 031 | online_competition_qualifications | account_id |

All listed columns are declared BIGINT while their foreign keys point to accounts(id), declared UUID by migration 001. `backend/src/server.js` supplies UUID account.id directly to these operations.

Migration 016 `player_identity_lineage.account_id` and migration 017 `career_identity_events.account_id` are BIGINT without an accounts foreign key. Keep them out of this account-FK migration until their semantics and all writers/readers are traced. They may represent legacy career identity rather than account ownership.

## 3. Why a blind ALTER TYPE migration is unsafe

PostgreSQL cannot convert arbitrary BIGINT account references into UUID account references. No trustworthy mapping from existing BIGINT values to UUID accounts is present in the repository. A numeric cast, UUID substring, row order, email hash, or generated mapping would risk assigning club history, contracts, transfers, tokens, and rewards to the wrong user.

Also, the checked-in migration runner executes files 001–034 in sequence without a migration ledger. A clean database encounters the incompatible foreign-key declaration in migration 020. A new migration 035 alone cannot repair a clean install if execution stops at 020 before reaching it.

## 4. Required two-track remediation

### Track A — clean installs

Before release, correct the source definitions in the original migration files so all listed account references use UUID. Keep FK actions and nullability consistent with existing behavior. Specifically:

- `online_leagues.created_by`: UUID, nullable after migration 021 system-managed behavior; FK `accounts(id) ON DELETE RESTRICT` when non-null.
- `online_league_members.account_id`: UUID, FK `accounts(id) ON DELETE CASCADE`.
- `online_league_fixtures.home_account` and `away_account`: UUID, FK `accounts(id) ON DELETE RESTRICT`.
- `online_league_standings.account_id`: UUID, FK `accounts(id) ON DELETE CASCADE`.
- Movement, award, total, transfer, offer, budget, contract, push-token, and qualification account columns: UUID, preserving each existing FK delete action and key/index definition.

Do not alter the career identity fields in 016/017 as part of this track.

### Track B — existing installations

Do not assume the live database matches the checked-in migration chain. Before writing a forward migration:

1. Obtain a read-only schema baseline from the actual target database: `accounts.id` type, all affected column types, constraints, indexes, row counts, null counts, and sample values (no secrets).
2. Identify whether any account-owned tables actually exist and whether their account columns are UUID, BIGINT, or absent.
3. If existing account references are already UUID, migration should be a no-op for those columns after verifying constraints.
4. If any BIGINT values exist, stop and require a trusted, complete mapping table from the database owner. Validate every old value maps to exactly one existing UUID account and that every child row is accounted for. No mapping means no conversion.
5. Build shadow UUID columns and constraints, backfill only through the validated mapping, compare row counts and per-table relationships, then swap columns in a controlled maintenance window. Preserve old columns/tables until post-migration verification and backup retention complete.
6. Recreate indexes and constraints with the original delete semantics. Verify every member, fixture participant, standings row, award, movement, transfer, offer, budget, contract, device token, and qualification still points to the same account.
7. Keep a reversible recovery snapshot. Do not drop legacy values in the same deployment that performs the conversion.

## 5. Migration runner changes required

Before any schema rollout, add a migration ledger (for example `schema_migrations`) and transactional per-file application. The runner must:

- Record a migration filename and checksum only after successful application.
- Refuse to silently re-run an already-recorded migration with a changed checksum.
- Apply each migration in a transaction where PostgreSQL permits it; explicitly mark any non-transactional operation.
- Acquire a database advisory lock so two deploys cannot apply migrations concurrently.
- Support a dry-run/status mode that reports applied and pending migrations.
- Fail closed on an unknown or partially applied schema; never continue to later files after an error.

Historical migration corrections are for clean-install source only. For databases where older files have already been applied, the migration ledger/baseline must prevent replay and a separate forward-only migration must be used.

## 6. Backend compatibility inventory

After schema remediation, inspect and test all runtime paths that use these columns:

- Authentication: `authenticatedAccount`, `issueSession`, email OTP, Google session, refresh.
- League registration: `registerSystemLeague`, existing membership lookup, standings insert, round-robin fixture generation.
- Fixture and match settlement: player-submitted match result and scheduled server simulation.
- Season completion: movements, awards, totals, division placement, UCL/UEL qualification.
- Transfer proposals and resolution; club budgets; player contracts and wage budgets.
- Push-device registration/unregistration.
- League/profile/leaderboard read queries and admin/reporting joins.

All query parameters should remain UUID strings from authenticated account context. Do not parse them as Number, use BIGINT serializers, or derive numeric aliases.

## 7. Required test matrix

1. Empty PostgreSQL database: apply the complete corrected migration set from 001 onward.
2. Upgrade database with valid UUID account-owned Online League records: preserve all rows and relationships.
3. Database with legacy BIGINT values and no mapping: migration must stop before changing data.
4. Mapping with missing, duplicate, or orphan UUID targets: migration must reject it.
5. Full valid mapping: verify row counts, references, and representative historical records before and after.
6. Concurrent migration invocations: only one runner applies a migration.
7. Runtime registration and match settlement: UUID account IDs flow through all tables without type conversion.
8. Regression: wallet/KXP, VIP, `.Xsave`, cloud saves, roster snapshots, transfer budgets, rank points, and match history remain unchanged.

## 8. Release gate

No PHASE54 GM account/ledger DDL until:
- the target DB schema baseline is available;
- account UUID remediation is completed or confirmed already consistent;
- the clean-install and upgrade tests pass on PostgreSQL;
- all account-owned references are verified;
- migration ledger and backup/recovery procedure are in place.

## 9. Explicit status

This document is a design only. No SQL migration file, backend runtime code, Firebase database, production schema, or Android UI was changed. Do not claim database tests passed: no PostgreSQL target or test execution was available in this audit.