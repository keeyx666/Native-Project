# PHASE47 — Online League All Rank Entry Fee & Season Rewards

Status: DESIGN LOCKED FOR IMPLEMENTATION; backend/UI not yet changed.

## Scope
Apply only to system-managed scheduled Online League All Rank seasons (20 clubs, 38 rounds, 14-day season). Do not apply to quick-match matchmaking, friendly matches, UCL/UEL knockout competitions, VIP, KXP Wallet, or Club Fund purchases.

## Economy rules
- Entry fee: 25,000,000 GM per club, charged once per season at registration.
- The fee is paid from the club's earned in-game GM balance, not KXP Wallet, real money, or Club Fund.
- GM is closed-loop gameplay currency: no cash-out, transfer between users, purchase with real money, or conversion to KXP.
- No VIP multiplier, pay-to-win boost, or paid advantage.
- If registration fails before a 20-club season is activated, refund the fee automatically.
- If the season is cancelled by the server, refund all 20 fees.
- A player who lacks the fee can continue playing non-entry modes; never charge per match.
- Fee debit, registration membership, and ledger record must be one database transaction. Unique (season_id, account_id, entry_fee) ledger key prevents duplicate charges/retries.
- Use server-side balance checks and row locks. Client-provided GM balance or reward amount is never trusted.

## Prize pool
At 20 clubs, gross pool = 20 × 25,000,000 = 500,000,000 GM.

| Final position | Award per club | Total for band |
|---|---:|---:|
| 1 | 125,000,000 GM | 125,000,000 GM |
| 2 | 85,000,000 GM | 85,000,000 GM |
| 3 | 60,000,000 GM | 60,000,000 GM |
| 4 | 40,000,000 GM | 40,000,000 GM |
| 5–8 | 20,000,000 GM | 80,000,000 GM |
| 9–16 | 10,000,000 GM | 80,000,000 GM |
| 17–20 | 3,750,000 GM | 15,000,000 GM |
| System reserve | — | 15,000,000 GM |
| **Total** | | **500,000,000 GM** |

Awards consume 97% of the pool (485,000,000 GM); 3% (15,000,000 GM) remains as a disclosed system reserve. Do not mint rewards beyond collected fees. The prize schedule is season-end placement rewards, not a per-match wager. No separate win/draw/loss cash payout is added for scheduled league fixtures.

## Ranking
Use the existing deterministic standings order: points DESC, goal difference DESC, goals for DESC, wins DESC, club name ASC. If the existing tie-break policy is changed later, update the public rules before a season begins; never use random selection for prize placement.

## Settlement lifecycle
1. At registration, lock the GM account row; verify sufficient available GM; debit 25m; insert immutable debit ledger row and membership atomically.
2. When the 20th valid club joins, activate the season and lock the entry roster.
3. When all 380 fixtures are finalized and the season is completed, lock season and accounts; compute awards from server standings; insert one unique award per (season, account); credit GM and insert matching credit ledger entries in the same transaction.
4. Repeated finalization must be idempotent and must never double-credit.
5. Refunds for cancelled/unactivated seasons must be idempotent and separately ledgered.
6. Expose entry-fee status, prize table, current pool, reserve, and settlement status in league detail/standings UI. Show that prizes are virtual GM and have no cash value.
7. Log administrative adjustments with actor, reason, timestamp, and before/after values. No manual balance edits without audit trail.

## Required implementation work
- Inspect the canonical GM account/balance/ledger schema before writing migrations. Do not assume it is the KXP wallet schema.
- Add a dedicated league GM ledger/account if no suitable server-authoritative gameplay GM ledger exists. Keep it separate from KXP wallet and Club Fund.
- Add migration with constraints and unique idempotency keys.
- Integrate charge into registerSystemLeague without charging an already-registered account again.
- Integrate prize settlement into finalizeOnlineLeagueSeason after standings are finalized, in the same transaction as season completion.
- Add authenticated endpoints for current season fee/prize summary and personal ledger history.
- Add native Android Java UI for fee confirmation, low-balance messaging, prize table, and settlement history.
- Add unit and integration tests for concurrency, duplicate requests, insufficient funds, season cancellation/refund, all ranking bands, exact pool conservation, season finalization retry, and unrelated KXP wallet invariance.
- Run backend tests and CI; report exact run and commit. Do not claim production deployment until migrations and server deployment are verified.

## Acceptance criteria
- 20 clubs pay exactly 500,000,000 GM combined.
- Awards plus reserve equal exactly 500,000,000 GM.
- No negative GM balances.
- No duplicate charge or award under concurrent/retried requests.
- GM never changes KXP wallet balance or VIP entitlement.
- Existing quick-match and online match result/rank logic remain unchanged.
- No changes to .Xsave format or official roster rules.
