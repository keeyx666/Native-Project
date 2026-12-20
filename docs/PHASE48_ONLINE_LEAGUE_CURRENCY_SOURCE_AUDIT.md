# PHASE48 — Online League Currency Source Audit

Date: 2026-12-20
Branch: feature/manual-wallet-topup
Scope: verify the actual source of funds before implementing PHASE47's 25,000,000 GM season entry fee and rank rewards.

## Verified findings

### 1. No server-authoritative general GM account/ledger found
- Backend migrations 001–current contain account/authentication, IDR wallet, VIP purchases, online league tables, transfer finances, and career identity records.
- wallet_accounts and wallet_ledger are explicitly IDR. They are real-money wallet infrastructure and MUST NOT be reused for gameplay GM.
- wallet_ledger supports IDR only and records top-ups/VIP purchases. It is not an in-game currency ledger.

### 2. Existing online club budget is a separate seasonal transfer budget
Migration 028_online_transfer_finances.sql creates online_league_club_budgets keyed by (season_id, account_id), with a default balance of 100,000,000 and an upper bound. It is seeded for existing league members. The table is described as per-season online club transfer budgets and negotiated fees.
- This is a transfer/club budget, not a documented GM wallet.
- No evidence yet that this balance is the canonical GM balance or intended source for league entry fees.
- Reusing it would directly reduce transfer funds and change existing game balance semantics; do not silently do this.

### 3. Offline Master League finance is stored in .Xsave
- NativeFinanceRepository reads meta.iml_finance_v1 and explicitly describes itself as read-only for the observed save structure.
- NativeCareerRepository reads/writes iml_finance_v1.budget and iml_coach_v1.wallet.balance_eur locally in the career save.
- These values are client-side save data and can be edited offline. They are not authoritative for online entry fees and must not be accepted by backend as payment proof.
- Do not modify .Xsave finance structure for this feature.

### 4. Existing Online League system
- registerSystemLeague builds the official 30-player server roster, places accounts in system-managed 20-club leagues, and creates 38 rounds/380 fixtures.
- finalizeOnlineLeagueSeason computes final standings and season rewards currently expressed as competitive reward points. It does not credit GM.
- These server transactions are the appropriate integration points once the authoritative gameplay currency is defined.

## Safety decision
No fee debit or prize credit was implemented in this phase. There is no verified existing GM account/ledger that can be charged without conflating:
1. IDR KXP Wallet (real-money balance),
2. online seasonal transfer budget,
3. offline .Xsave club/manager finances,
4. competitive rank points.

Creating an independent server-owned GM account/ledger is technically possible, but its initial balance/earning sources and whether the 25m fee should be paid from that new balance must be explicitly defined before launch. Do not seed arbitrary balances or silently deduct transfer budgets.

## Required product decision
Choose the actual source of the 25,000,000 GM entry fee:
- A. Existing online transfer budget (100m seasonal budget) — this changes transfer spending power.
- B. New independent server-owned Online GM balance — requires defining how users earn/receive GM before they can register.
- C. Offline Master League save budget — not safe for online; client save can be modified, so rejected for competitive entry.

Recommendation: B only if a clear gameplay earning path is defined; otherwise do not charge an entry fee yet. Preserve the proposed rank prize table as a design proposal, not an active promise.

## Acceptance guardrails
- Never touch IDR KXP wallet, VIP entitlements, or .Xsave finance.
- No client-supplied balance or reward values.
- No code changes until the GM source and earning model are confirmed.