# KeeyX VIP catalog sync audit — 26 December 2026

Status: source-level audit complete; backend integration is blocked on the OTP/backend owner.
Working branch for this audit: `keeyx-gptx`.
Backend source inspected read-only on `KeeyX-Resend-OTP` at `f55c31c484cdedec8198f37e307a13b5bbb9b320`.
Product specification inspected: `docs/vip/PHASE59_VIP_SILVER_GOLD_ULTIMATE_SPEC.md` (Phase 59; status says approved product specification, implementation not yet enabled).

## 1. Canonical product catalog

The Phase 59 specification defines three tiers, each with six terms. Terms are 7, 14, 30, 90, 180, and 365 days. All prices are IDR, normal price before promotion.

| Term | Silver | Gold | Ultimate |
|---|---:|---:|---:|
| 7 days | Rp15,000 | Rp22,500 | Rp30,000 |
| 14 days | Rp30,000 | Rp45,000 | Rp60,000 |
| 30 days | Rp60,000 | Rp90,000 | Rp120,000 |
| 90 days | Rp170,000 | Rp255,000 | Rp340,000 |
| 180 days | Rp325,000 | Rp485,000 | Rp650,000 |
| 365 days | Rp600,000 | Rp900,000 | Rp1,200,000 |

Canonical IDs are `vip-silver-{7d,14d,30d,90d,180d,365d}`, with equivalent `vip-gold-*` and `vip-ultimate-*` IDs. No new 120-day plan is part of this model.

The public Indonesian and English website price tables match all 18 specified amounts. Benefits on the website match the tier progression in Phase 59; no numeric cloud quota is claimed.

## 2. Backend implementation found on the OTP branch

The inspected backend is still duration-only:

- `backend/src/server.js` declares seven `PAYMENT_PLANS`: 7d Rp50,000; 14d Rp100,000; 30d Rp200,000; 90d Rp500,000; 120d Rp650,000; 180d Rp900,000; and 365d Rp1,500,000.
- `paymentPlans()` reads `vip_catalog` and currently returns `id`, `days`, `amount`, currency, and provider availability; it does not return tier metadata or month/term metadata.
- `getVipPlan()` resolves only an existing database plan ID, and both Midtrans order creation and Wallet VIP purchase use this lookup.
- `updateAdminCatalog()` still validates exactly seven plans against the legacy `PAYMENT_PLANS` constant.
- `backend/migrations/007_admin_console.sql` seeds the seven legacy rows and amounts. Its `ON CONFLICT DO NOTHING` means a future migration must explicitly and safely handle existing rows; changing only the seed file will not update an already-populated database.
- `backend/migrations/035_vip_tier_schema.sql` is additive preparation: it adds tier/term/display columns and widens plan-ID checks to allow the new 18 IDs while preserving the old IDs. It does not insert the 18 canonical tier rows or migrate checkout/API logic.

The Phase 59 specification explicitly says the legacy catalog remains active until backend, signed entitlement, and Android changes are delivered together. It also requires preserving historic order references and not silently upgrading legacy active subscriptions.

## 3. Release risk

**Do not present the 18 tier prices as active checkout prices yet.** A client selecting a new `vip-silver-*`, `vip-gold-*`, or `vip-ultimate-*` ID would not be resolved by the currently inspected server plan lookup unless the corresponding catalog rows and server contract have been implemented. The server-owned fixed plan list, admin catalog validator, API response, and Android purchase/entitlement contract all need coordinated changes.

The public Indonesian and English pages now label the 18-tier list as a catalog preview and explicitly state that it is not available for purchase until server catalog, account entitlement, Android app, and payment-flow integration is complete. This is a customer-facing safeguard, not a backend activation.

No production database or hosted backend was accessed in this audit. These findings are source-level observations from the inspected branch and must not be read as a live production database query.

## 4. Required implementation sequence for the backend/OTP owner

1. Add the 18 canonical catalog rows with stable IDs, tier, days, term months, display name, and Phase 59 amounts. Define precise month-to-day terms as 30/90/180/365 days.
2. Preserve old plan rows and historical orders as legacy references. Never reprice old orders or silently convert existing active subscriptions to Silver/Gold/Ultimate.
3. Update the server-owned canonical plan model, `GET /v1/payments/catalog`, Midtrans checkout, Wallet VIP purchase, admin catalog validation/update, promotions, and purchase/order history as one compatible change.
4. Derive amount, tier, and term exclusively from server catalog data. Reject client price/tier/day/month tampering. Keep promotional discounts server-authoritative across all 18 plans.
5. Extend signed account entitlement to carry the trusted tier and expiry. Preserve account scoping, signature verification, stacking, idempotency, and atomic settlement/debit semantics.
6. Update Android tier-first selection and display to consume the server catalog. Do not ship client-only price constants as purchase authority.
7. Add coverage for all 18 combinations; client price/tier tampering; promotions; legacy orders/subscriptions; expiry; stacking; account switching; wallet idempotency; and duplicate/delayed Midtrans notifications.
8. Apply/test the migration on a disposable database first, run backend tests, Android compile/tests and CI, then complete a Midtrans Sandbox end-to-end test before enabling transactions.

## 5. Ownership boundary

This audit and the website preview safeguard are committed on `keeyx-gptx`. Backend/auth/catalog implementation remains owned by the OTP agent on `KeeyX-Resend-OTP`; this work intentionally does not modify that branch or the backend code.
