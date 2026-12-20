# PHASE50 — Online Match Settlement & GM Reward Integration Audit

Date: 2026-12-20
Branch: feature/manual-wallet-topup
Scope: inspect the actual server match-result and scheduled-fixture settlement paths before implementing PHASE49 GM issuance.
Status: audit only; no runtime code or database changes.

## Verified code paths

### 1. Player-submitted online match result
`backend/src/server.js` — `onlineMatchResult(req,res,id)`:
- Authenticates the submitting account and locks the `online_matches` row in a transaction.
- Accepts a report only from one of the two participating accounts.
- Requires the live match to reach minute 90 when `m.live` is true.
- Normalizes the report against the stored match teams.
- Waits for both home and away reports; if the normalized reports differ, marks the match `void`.
- When reports match, updates player statistics, marks the linked league fixture `played`, updates standings, marks the match `done`, and calls `finalizeOnlineLeagueSeason` in the same transaction.
- A non-league match has no matching `online_league_fixtures` row and must not receive a league GM reward.

### 2. Server-simulated scheduled fixture
`backend/src/server.js` — `simulateDueOnlineLeagueFixtures()`:
- Runs from a server-owned timer every 15 seconds.
- Locks due scheduled fixtures using `FOR UPDATE ... SKIP LOCKED`.
- Calculates the score using server-owned roster snapshots and deterministic fixture-ID seeding.
- Marks the fixture `played`, updates both clubs' standings, calls `finalizeOnlineLeagueSeason`, and commits in one transaction.
- This path does not call `onlineMatchResult` and currently has no player-submitted report or anti-cheat review step.

### 3. Season finalization
`finalizeOnlineLeagueSeason(client,seasonId)`:
- Locks the season and system league.
- Completes only after exactly 380 fixtures exist and all 380 have status `played`.
- Requires exactly 20 standings rows.
- Applies roster aging, movement, European qualification, competitive reward points, season totals, and next-season placement.
- Current season awards are competitive points only. There is no GM balance or ledger credit.
- The season status changes to `completed` in the same transaction.

### 4. Existing validation and test coverage
- `backend/src/online-match.mjs` validates player-reported goals/cards/saves against stored match squads and compares the two normalized reports.
- `backend/src/online-league-simulation.mjs` creates deterministic results from server-owned roster strength.
- Existing tests cover pure match validation/stat calculations and deterministic simulation, but the inspected tests do not demonstrate database-level GM settlement, cross-path idempotency, season issuance caps, concurrent ledger writes, or reversal handling.

## Approved All Rank economy input (PHASE49)

- The approved All Rank entry fee is **25,000,000 GM per club per season**; any earlier 5,000,000 GM draft value is superseded and must not be implemented.
- With all 20 clubs paid and the season activated, the gross entry pool is **500,000,000 GM**. PHASE49 allocates 485,000,000 GM to prizes and 15,000,000 GM to the disclosed reserve.
- This audit does not validate or implement fee collection. The fee must be debited only at the dedicated atomic All Rank registration/activation boundary described below, not during generic division promotion or season finalization.

## Critical design implications

1. GM issuance must be integrated into **both** fixture completion paths: validated player-submitted league results and server-simulated scheduled fixtures. Integrating only into `onlineMatchResult` would leave simulated league fixtures unrewarded.
2. The shared reward helper must accept only a locked canonical fixture row and server-calculated score. Never accept reward amounts or fixture IDs from the client as proof of completion.
3. Use a unique ledger event key based on `(season_id, fixture_id, account_id, reward_type)` so retries and concurrent workers cannot double-credit.
4. For each fixture, credit both participating clubs in the same transaction as the fixture status and standings update. The transaction must fail as a unit if any ledger or cap check fails.
5. For player-submitted matches, matching reports are a mutual-consensus check, not proof of a complete independent anti-cheat review. The reward policy must either treat this as the current accepted validation standard with a reversal/hold mechanism, or introduce a stronger server-side review state before crediting GM.
6. For simulated fixtures, the deterministic server simulation is authoritative; a separate anti-cheat review is not applicable, but the fixture and roster snapshots must remain server-owned.
7. Season reward settlement must occur after the final fixture reward transaction and must be idempotent. Do not pay GM from the existing competitive-points award loop without a separate GM ledger event.
8. The existing season finalizer also creates the next forming season and moves clubs. Entry-fee collection for a future All Rank season must be handled at its own atomic registration/activation boundary, not mixed into generic division promotion.

## Recommended next implementation sequence

1. Design and add a dedicated Online GM account/ledger migration with non-negative balance constraints, immutable ledger rows, unique event keys, and explicit season issuance accounting.
2. Add a shared server-only fixture reward function and call it from both settlement paths before transaction commit.
3. Decide the exact anti-cheat policy for mutual-consensus player reports: immediate credit with auditable reversal, or pending credit until review. Do not silently describe consensus as independent verification.
4. Add database integration tests for both result paths, duplicate retries, simultaneous submissions, concurrent scheduled workers, cancelled/void fixtures, and cap exhaustion.
5. Only after those pass, implement All Rank entry debit and prize settlement.

## Scope and non-implementation

This audit does not create or credit GM, change fixture results, alter competitive reward points, create database tables, or change the Android app. PHASE48 currency separation and PHASE49 economy rules remain in force.
