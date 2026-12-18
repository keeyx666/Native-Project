# VIP & KXP Wallet Implementation Roadmap

**Branch:** `feature/email-cloud-sync`  
**Status:** In progress. Database schema and tiered VIP checkout integration are committed; deployment and CI verification remain blocked.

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

**Status:** Committed, not yet database-applied.

- Migration `037_vip_tiers_kxp_wallet.sql` adds constrained VIP tier fields to accounts and payment orders.
- Adds `vip_tier_catalog` and seeds the five proposed packages.
- Adds dedicated KXP account and ledger tables.
- Preserves the legacy IDR wallet and all existing payment records.
- Adds migration 037 to `backend/src/migrate.js`.

The migration has been committed to the feature branch. It has not been applied to any hosted database from this chat.

### Phase B — Server-authoritative VIP

**Status:** Implementation committed; not yet deployment- or CI-verified.

- Added `GET /v1/payments/vip-tiers`; Android loads package IDs and prices from this server catalog rather than hardcoding prices.
- Midtrans order creation now accepts the five tiered plan IDs and stores the tier on the order.
- Verified settlement and status refresh grant the server-owned tier; a lower tier cannot replace a higher active tier.
- Entitlements return the legacy v1 signature plus a v2 tier-aware signature. Android verifies v2 for account VIP feature gates while retaining v1 compatibility for legacy status readers.
- The native account runtime now refreshes signed VIP entitlements on app resume and after login.
- VIP checkout UI now displays Silver, Gold, and Ultimate packages from the server. VIP is no longer purchased from the legacy IDR Wallet; that endpoint returns HTTP 410.
- Legacy active VIP accounts and old tierless grants map to Silver to preserve access.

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
- The current tier rule preserves the higher tier while its paid term remains active; more complex scheduled tier changes are not implemented.
- The migration has not been applied to a production database.
- Production Midtrans merchant credentials, webhook configuration, refunds/reconciliation, and operational review must be completed by the responsible account owner.
- The latest GitHub Actions runs failed before any job steps started (runner ID 0 and no step logs); backend tests and Android compilation therefore remain unverified. No passing CI claim is made.
- No feature is considered production-ready until integration tests and deployment checks pass.
