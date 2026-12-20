# PHASE49 — Competitive GM Economy & All Rank Balance

Date: 2026-12-20
Branch: feature/manual-wallet-topup
Status: product/economy specification; implementation not included

## Objective

Make All Rank competitive while preserving fair access to GM earning, controlling GM issuance, and keeping gameplay currency separate from real-money products.

This phase supersedes PHASE47's proposed 25,000,000 GM entry fee and 500,000,000 GM prize pool as a historical proposal only. The current approved All Rank entry fee is 25,000,000 GM per club per season. The 5,000,000 GM value in the prior revision of this PHASE49 is superseded and MUST NOT be implemented.

## 1. Currency boundaries

Create a new server-authoritative Online GM balance and immutable ledger in a later implementation phase.

Online GM MUST remain separate from:
- IDR KXP wallet and all payment/top-up records;
- VIP entitlement and VIP purchase records;
- seasonal online transfer/club budget;
- offline Master League finance and .Xsave;
- rank points, trophies, and competitive rating.

GM must not be purchasable with IDR/KXP, converted to KXP, withdrawn, transferred between accounts, or multiplied by VIP. Client-supplied balances and reward amounts are never trusted.

## 2. All Rank entry and prize pool

- All Rank format remains 20 clubs, 38 rounds, 380 fixtures, over the existing 14-day season cadence.
- Entry fee: **25,000,000 GM per club per season**, charged once only after the server confirms an eligible place in an activated season.
- At 20 paid clubs, gross entry pool is **500,000,000 GM**.
- **485,000,000 GM** is distributed as season prizes; **15,000,000 GM** remains in a clearly disclosed system reserve.

| Final position | Reward per club | Total |
|---|---:|---:|
| 1st | 125,000,000 | 125,000,000 |
| 2nd | 85,000,000 | 85,000,000 |
| 3rd | 60,000,000 | 60,000,000 |
| 4th | 40,000,000 | 40,000,000 |
| 5th–8th | 20,000,000 each | 80,000,000 |
| 9th–16th | 10,000,000 each | 80,000,000 |
| 17th–20th | 3,750,000 each | 15,000,000 |
| **Total prizes** |  | **485,000,000** |
| **Reserve** |  | **15,000,000** |
| **Total pool** |  | **500,000,000** |

The prize pool must be calculated from actual collected entry fees. If fewer than 20 eligible clubs activate, scale every prize and reserve proportionally from collected fees; never mint the missing amount. Do not publish a guaranteed fixed prize amount before the season reaches its activation threshold. Recommended launch rule: activate only when all 20 slots are filled and fees are settled; otherwise cancel and refund all collected fees.

## 3. Earn GM through fair gameplay

Players should earn GM through server-verified online matches in eligible divisions, so new clubs can build the entry fee before entering All Rank.

Proposed rewards per completed fixture, credited to each participating club:
- Completed match: 100,000 GM.
- Win bonus: +50,000 GM.
- Draw bonus: +25,000 GM.
- Loss: completed-match reward only.
- No reward for forfeits, abandoned matches, duplicate submissions, or matches invalidated by anti-cheat review.

At the 20-club / 38-match-per-club format, the maximum scheduled match issuance is 95,000,000 GM per season across the league: 76,000,000 GM base participation rewards plus at most 19,000,000 GM result bonuses. Draw and win bonuses are mutually exclusive for a fixture. The server must enforce a season issuance cap of 95,000,000 GM and reject duplicate fixture settlement. Do not add a separate login, VIP, or paid reward multiplier.

The exact same per-fixture rates should apply across eligible divisions. Do not reward higher divisions at a higher rate; advancement should be earned through performance, not a richer currency faucet.

## 4. Fairness and anti-abuse

- Reward only a fixture with a canonical server fixture ID and a finalized, validated result.
- One base reward per account/fixture; one outcome reward per account/fixture.
- Use idempotency keys and unique database constraints for each reward event.
- Do not credit either club until the fixture is finalized and anti-cheat validation passes.
- Detect repeated opponent collusion, suspicious score patterns, forfeits, account farming, and multi-account abuse; hold suspicious credits for review.
- A reversed/invalidated result must create a compensating ledger entry; never delete ledger history.
- Registration fee debit, ledger entry, and league membership must be one atomic transaction.
- Reward settlement must be atomic and idempotent.
- If a season is cancelled before activation, refund collected entry fees in full. Once activated, use the published cancellation policy and auditable refund events.
- Show the entry fee, earned GM, prize pool, reserve, and refund rules before confirmation.

## 5. Competitive integrity

- GM must not buy player attributes, stronger match outcomes, or competitive rating.
- No VIP advantage, paid boosts, or KXP-to-GM conversion.
- Keep online roster and player attributes server-authoritative; offline .Xsave edits cannot affect online GM or team strength.
- Transfers continue to use their existing separate seasonal transfer budget unless a later, independently reviewed economy design changes it.

## 6. UI requirements

The Online League economy screen should show:
- Online GM balance and recent ledger entries;
- match rewards with base and result components;
- All Rank entry fee and eligibility;
- season prize distribution and actual funded pool;
- pending/settled/refunded status;
- a clear confirmation step before entry fee debit.

Do not display a fixed prize pool as guaranteed until the season activation conditions are met.

## 7. Implementation sequence

1. Audit the actual online match-finalization and reward-points paths, plus all eligible divisions and anti-cheat review states.
2. Add a dedicated Online GM account/ledger migration; do not modify IDR wallet or transfer-budget tables.
3. Add idempotent match-reward settlement with the season issuance cap.
4. Add atomic All Rank entry debit and season-pool accounting using the approved 25,000,000 GM fee.
5. Add idempotent end-of-season prize settlement and cancellation/refund handling using the funded pool.
6. Add authenticated read APIs and native Android UI.
7. Add tests for duplicate results, concurrent entry, cap enforcement, cancelled seasons, invalidated results, and strict currency separation.

## 8. Explicit non-implementation status

This phase records the approved economy rules only. It does not create a GM balance, issue currency, debit entry fees, pay prizes, alter the database, or change Android UI. PHASE48's audit and PHASE50's settlement audit remain binding: implementation must first confirm the complete server-side match settlement and anti-cheat lifecycle.
