# VIP & KXP Wallet Implementation Roadmap

**Branch:** `feature/email-cloud-sync`  
**Specification:** `docs/VIP-WALLET-SPEC.md`  
**Status:** Implementation planning checkpoint; do not treat payment features as release-ready.

## Architecture findings

The existing backend already has Midtrans checkout, a VIP catalog, a wallet ledger, wallet top-ups, and signed VIP entitlement responses. However, the current implementation does not yet satisfy the approved VIP/KXP product model:

1. Existing `wallet_accounts.balance` and `wallet_ledger.amount` represent IDR, not KXP.
2. Existing VIP catalog entries are duration-only, not tier-and-duration combinations.
3. Existing account entitlement stores only `vip_active` and `vip_expires_at`; it does not securely represent Silver, Gold, or Ultimate.
4. Existing wallet-funded VIP purchase flow spends the IDR wallet. This must not be reused as KXP spending because KXP and VIP are separate product systems.
5. Existing Midtrans VIP checkout is server-authoritative and can be extended for the approved tier/duration catalog.

## Approved VIP catalog

| Tier | 7 days | 14 days | 30 days | 90 days | 180 days | 365 days |
|---|---:|---:|---:|---:|---:|---:|
| Silver | 15000 | 30000 | 60000 | 170000 | 325000 | 600000 |
| Gold | 22500 | 45000 | 90000 | 255000 | 485000 | 900000 |
| Ultimate | 30000 | 60000 | 120000 | 340000 | 650000 | 1200000 |

Currency: IDR. Plan IDs should be stable and explicit, e.g. `silver-7d`, `gold-90d`, `ultimate-365d`.

## Implementation sequence

### Phase A — Database compatibility migration

- Add account VIP tier state with a constrained enum/value set.
- Extend catalog to support tier + duration + IDR price.
- Preserve historical payment records and prevent old pending orders from being silently repriced.
- Keep migrations additive and safe for existing accounts.
- Add KXP-specific wallet balance/ledger semantics without reinterpreting historical IDR wallet records as KXP.

### Phase B — Server-authoritative VIP

- Expose all 18 tier/duration products from the server catalog.
- Create Midtrans orders only from server-owned product IDs and prices.
- On verified settlement, atomically extend VIP expiry and set the purchased tier.
- Sign the tier together with account ID, active state, and expiry; update Android verification to reject unsigned or mismatched tier data.
- Handle duplicate notifications, failed/pending payments, and account locking idempotently.
- Keep Free access to every standard competition unchanged.

### Phase C — KXP wallet

- Use integer KXP units, never an IDR-denominated balance.
- Add explicit KXP package catalog only after package sizes/prices are approved.
- Convert verified IDR top-up purchases into the configured KXP amount on the server.
- Maintain immutable KXP ledger entries and idempotent provider references.
- Restrict KXP spending to approved cosmetic/personalization catalogue items.
- Do not allow KXP to buy VIP or competitive advantages under the approved product rules.

### Phase D — Native Android screens

- VIP screen: three tiers, six durations, server-returned IDR prices, selected plan, checkout and verified status.
- Wallet screen: KXP balance, approved KXP packages, cosmetic catalogue, and transaction history.
- Refresh entitlements and wallet after login, checkout return, restore, and account switch.
- Keep all payment provider secrets on the backend.

### Phase E — Tests and release gates

- Unit/contract tests for all 18 prices and plan IDs.
- Test Midtrans success, pending, cancellation, expiry, duplicate webhook, amount mismatch, and refund/reversal handling.
- Test VIP tier signature verification and expiry behavior on Android.
- Test KXP credit/debit atomicity, duplicate prevention, insufficient balance, and account isolation.
- Confirm Free accounts retain full online competition access.
- Run Android and backend CI; do not merge PR #3 until checks pass and the user explicitly approves.

## Explicit release blockers

- KXP package denominations and IDR prices are not approved yet.
- Cosmetic catalogue and KXP item prices are not approved yet.
- Production Midtrans merchant credentials, webhook configuration, refunds/reconciliation, and operational review must be completed by the responsible account owner before live payments.
- No claim of implementation completion or production readiness is valid until the above tests and deployment checks pass.
