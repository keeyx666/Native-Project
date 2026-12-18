# VIP & KXP Wallet Implementation Roadmap

**Branch:** `feature/email-cloud-sync`  
**Status:** In progress. Database schema phase committed; payment and Android integration are not complete.

## Architecture findings

The existing backend has Midtrans checkout, a legacy duration-only VIP catalog, an IDR wallet, and signed VIP entitlement responses. The new design keeps legacy IDR balances and payment history intact while adding separate VIP tier and KXP records.

1. `wallet_accounts` and `wallet_ledger` remain IDR-only for compatibility.
2. VIP tiers are stored separately as `silver`, `gold`, or `ultimate`.
3. The new `vip_tier_catalog` stores tier, duration, and server-owned IDR price.
4. KXP uses dedicated `kxp_wallet_accounts` and `kxp_wallet_ledger` tables. Existing IDR wallet balances are never converted or relabeled as KXP.
5. Competitive access remains available to Free accounts; VIP is for cosmetic and convenience benefits only.

## Initial proposed VIP packages

These are the example prices discussed for the first release, not live checkout prices until the catalog and Android UI are integrated and reviewed.

| Package | Duration | Proposed price |
|---|---:|---:|
| Silver | 30 days | Rp15.000 |
| Gold | 30 days | Rp25.000 |
| Ultimate | 30 days | Rp40.000 |
| Gold | 90 days | Rp65.000 |
| Ultimate | 365 days | Rp299.000 |

Product IDs: `silver-30d`, `gold-30d`, `ultimate-30d`, `gold-90d`, `ultimate-365d`.

Additional durations should be added only after their pricing and tier-upgrade behavior are defined.

## Implementation status

### Phase A — Database compatibility migration

<badge>Committed, not yet database-applied</badge>

- Migration `037_vip_tiers_kxp_wallet.sql` adds constrained VIP tier fields to accounts and payment orders.
- Adds `vip_tier_catalog` and seeds the five proposed packages.
- Adds dedicated KXP account and ledger tables.
- Preserves the legacy IDR wallet and all existing payment records.
- Adds migration 037 to `backend/src/migrate.js`.

The migration has been committed to the feature branch. It has not been applied to any hosted database from this chat.

### Phase B — Server-authoritative VIP (next)

- Read checkout plans from `vip_tier_catalog`.
- Create Midtrans orders using server-owned plan IDs, prices, tier, and duration.
- On verified settlement, atomically extend VIP expiry and set the tier.
- Include tier in the signed entitlement payload and update Android verification to reject unsigned or mismatched tier data.
- Preserve idempotent webhook settlement and account locking.
- Define safe tier upgrade/downgrade and renewal rules before enabling purchase.

### Phase C — KXP wallet

- Use integer KXP units only.
- Add package denominations and IDR prices only after approval.
- Credit KXP only after verified provider settlement.
- Keep immutable ledger entries and idempotency protection.
- Restrict KXP spending to cosmetics and personalization.
- Do not allow KXP to buy VIP or competitive advantages.

### Phase D — Native Android screens

- VIP screen: tier cards, supported durations, server-returned IDR prices, checkout, and verified status.
- Wallet screen: KXP balance, top-up packages, cosmetic catalogue, and transaction history.
- Refresh entitlements and wallet after login, checkout return, and account switch.
- Keep provider secrets exclusively on the backend.

### Phase E — Tests and release gates

- Contract tests for package IDs, tier, duration, and price.
- Test Midtrans success, pending, cancellation, expiry, duplicate webhook, amount mismatch, and refund/reversal handling.
- Test tier signature verification and expiry behavior on Android.
- Test KXP credit/debit atomicity, duplicate prevention, insufficient balance, and account isolation.
- Confirm Free accounts retain full online competition access.
- Run Android and backend CI; do not merge PR #3 until checks pass and the user explicitly approves.

## Release blockers

- KXP package denominations, prices, and cosmetic item catalogue are not yet defined.
- Tier renewal and upgrade/downgrade rules need server-side implementation.
- The migration has not been applied to a production database.
- Production Midtrans merchant credentials, webhook configuration, refunds/reconciliation, and operational review must be completed by the responsible account owner.
- No feature is considered production-ready until integration tests and deployment checks pass.
