# KeeyX VIP Silver / Gold / Ultimate — Phase 59 Specification

Status: approved product specification; implementation is not yet enabled.
Target branch: feature/manual-wallet-topup
Baseline: PHASE58 (83b047ca55aeeacb607c01fa34022923e4a2760a)

## 1. Canonical product model

KeeyX VIP has three distinct tiers: Silver, Gold, and Ultimate. Each tier is sold for 7 days, 14 days, 1 month, 3 months, 6 months, or 12 months. Duration is a term of the selected tier, not a tier itself.

| Term | Silver | Gold | Ultimate |
|---|---:|---:|---:|
| 7 days | Rp15,000 | Rp22,500 | Rp30,000 |
| 14 days | Rp30,000 | Rp45,000 | Rp60,000 |
| 1 month (30 days) | Rp60,000 | Rp90,000 | Rp120,000 |
| 3 months | Rp170,000 | Rp255,000 | Rp340,000 |
| 6 months | Rp325,000 | Rp485,000 | Rp650,000 |
| 12 months | Rp600,000 | Rp900,000 | Rp1,200,000 |

All amounts are IDR and are normal prices before promotion. The 7- and 14-day prices extend the restored tier price ladder. The canonical terms are 7, 14, 30, 90, 180, and 365 days; do not add a 120-day term or silently substitute the legacy duration-only catalog or the temporary Rp1,500,000 annual revision.

## 2. Tier benefits

Benefits are progressive and non-competitive:

- Silver: Silver VIP identity/badge, exclusive Silver theme, additional career statistics, and additional cloud-save capacity.
- Gold: all Silver benefits, broader theme selection, more detailed statistics/history, and expanded profile customization.
- Ultimate: all Gold benefits, the complete VIP theme collection, special badge/visual effects, and the broadest profile customization.

The exact numeric cloud quotas and any additional feature entitlements are intentionally not invented here. They must be defined before enforcement is enabled.

## 3. Global rules

- KXP is a separate currency/product and is not bundled into VIP.
- Free accounts retain access to all league and competition participation.
- VIP must never increase player attributes, match strength, matchmaking priority, rewards, or competitive eligibility.
- Existing active VIP time stacks: a new term starts at max(now, current expiry) and extends from that timestamp.
- No automatic renewal. Every purchase is user initiated.
- Entitlements are account-bound and server-authoritative. A local save, local preference, client tier label, or payment-return URL is never proof of VIP.
- Expiry must be visible and verified; logout/account switching must not leak another account's entitlement.

## 4. Required implementation model

The current backend catalog and Android client still represent a single duration-only plan. Do not expose the three-tier catalog in production until all of the following are implemented together:

1. Add canonical catalog rows with stable IDs: vip-silver-7d, vip-silver-14d, vip-silver-30d, vip-silver-90d, vip-silver-180d, vip-silver-365d; corresponding vip-gold-* and vip-ultimate-* IDs.
2. Extend vip_catalog with tier metadata (tier, term_months, display_name) and preserve old plan rows for historical order references. Existing purchases/orders must remain readable and must not be repriced.
3. Add a trusted tier field to account VIP entitlement state and signed entitlement response. Preserve legacy active subscriptions as a documented legacy tier until expiry; do not silently upgrade them.
4. Update both Midtrans checkout and wallet purchase paths to resolve amount, tier and term exclusively from server catalog. Never accept client-supplied price, duration, or tier entitlement.
5. Extend purchase/order records and history responses to retain the purchased tier and term. Apply tier + expiry atomically with wallet debit/payment settlement.
6. Keep promo discounts server-authoritative and consistent across all 18 plans. A promotion may discount catalog prices but may not alter tier identity or term.
7. Update Android VIP UI to select tier first, then term; show included benefits, normal price, promo price, current tier and expiry. The app must consume the server catalog rather than duplicate mutable prices.
8. Add tests for all 18 catalog combinations, price tampering, tier tampering, expired entitlement, stacking, idempotent wallet purchases, duplicate Midtrans notifications, legacy orders, and account switching.
9. Run backend tests, migration tests, Android compile/tests and CI before calling the integration complete.

## 5. Explicit release gate

This specification commit does not activate or change checkout. Current code still has the old duration-only catalog and its current server/database contract. Keep the existing flow intact until the schema, backend, signed entitlement, Android UI, tests and migration are delivered as one compatible implementation. Do not claim Silver/Gold/Ultimate purchases are live before that verification.
