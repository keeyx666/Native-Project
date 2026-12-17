# Phase 120 — Online Player Transfer Execution

- Added recipient-approved transfer offers for clubs in the same active system-managed league season.
- Source club proposes a player by canonical `card_id:serial_id`; client-supplied player attributes are never accepted.
- Destination club can list incoming offers and accept/reject them. Offers expire after seven days and duplicate pending offers for one player/season are blocked.
- Acceptance locks the offer and both club memberships in one database transaction, verifies ownership and roster limits, loads the active canonical player baseline, updates both roster snapshots and SHA-256 digests, writes the transfer ledger, then marks the offer accepted.
- Source roster must retain at least 11 players. The original offline Master League save is not modified.
- Added migration `027_online_transfer_offers.sql` and native API client methods for incoming offers, proposing, and resolving transfers.

## Validation
- `node --check backend/src/server.js`: passed.
- `node --test backend/test/online-league-management.test.js`: 7/7 passed (existing league-management suite; no live DB transaction test).
- Native API client Java structural check: braces and parentheses balanced.
- Android Gradle build/device test and live database migration/API test were not run.
