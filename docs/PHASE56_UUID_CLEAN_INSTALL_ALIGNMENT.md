# PHASE56 — UUID Clean-Install Alignment

Date: 2026-12-20
Branch: feature/manual-wallet-topup
Status: migration source and static contract tests committed; PostgreSQL execution not verified

## Changes made

Corrected account-owned Online League foreign-key declarations to UUID in:
- 020_online_leagues.sql: created_by, member account_id, fixture home_account/away_account, standings account_id.
- 022_online_league_movements.sql: account_id.
- 024_online_league_rewards_stats.sql: season-award account_id and account-total primary key.
- 026_online_player_transfers.sql: from_account/to_account.
- 027_online_transfer_offers.sql: from_account/to_account.
- 028_online_transfer_finances.sql: account_id.
- 029_online_player_contracts.sql: wage-budget and player-contract account_id.
- 030_push_device_tokens.sql: account_id.
- 031_online_european_qualifications.sql: account_id.

Added `backend/test/identity-migrations.test.js` to assert these declarations remain UUID and that the separate career identity BIGINT fields in migrations 016/017 are not accidentally treated as account foreign keys.

## Deliberate scope boundary

Migrations 016/017 retain BIGINT account_id fields without a foreign key. Their career identity semantics are not established as the canonical authenticated account ID, so they are excluded until all readers/writers and data are traced.

## Critical upgrade warning

These edits repair the checked-in migration source for a fresh clean install. They do not convert any already-created database tables or existing BIGINT values. The new migration runner records checksums; if an environment previously applied the old contents of these historical migration files and has a corresponding ledger, the checksum guard will reject the modified source. If the environment used the old runner and has no ledger, the runner will reject it as an untracked database. Do not bypass either guard.

An existing deployment requires a separately reviewed forward-only upgrade/baseline process based on its actual schema and data. No automatic BIGINT-to-UUID conversion is included because no trustworthy mapping has been supplied.

## Verification

GitHub read-back confirms all nine migration files and the static contract test are committed. PostgreSQL was not available in this session, so `npm test`, clean-install migration execution, and database integration tests have not been run. Static source assertions are not a substitute for PostgreSQL verification.

## Next gate

Before GM DDL: run the complete backend test suite, run all migrations against an isolated empty PostgreSQL 16 database, verify all foreign keys and account ownership, then create a documented baseline/forward migration for any existing database. Only after that can PHASE57 add the dedicated Online GM account and immutable ledger.

All Rank entry fee remains 25,000,000 GM per club per season. No production database, Firebase Firestore, KXP, VIP, `.Xsave`, or live account data was changed.