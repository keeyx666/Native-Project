# KeeyX VIP & Wallet System Specification

**Status:** Product decision approved  
**Scope:** Android-first; server-authoritative entitlements and wallet  
**Branch:** `feature/email-cloud-sync`

## 1. Approved product decisions

| Area | Decision |
|---|---|
| Wallet | KeeyX Points (KXP) is a separate wallet and balance. |
| VIP term options | Offer 7-day, 14-day, 1-month, 3-month, 6-month, and 12-month fixed-term options. |
| Free access | Free accounts retain full access to all online leagues and competitions. |

These are the approved baseline decisions. VIP prices below are approved product pricing. Exact tier benefits, KXP package sizes, and cosmetic catalogue contents remain **TBD**.

## 2. Product principles

1. Competitive fairness is mandatory: payment must never grant a gameplay advantage.
2. VIP and KXP are independent entitlements. Buying KXP does not grant VIP; VIP does not automatically add KXP unless a separately approved promotion explicitly says so.
3. Free users can register for and participate in every standard online league and competition under the same gameplay rules as VIP users.
4. Purchases are optional. Core gameplay, official squad selection, matchmaking eligibility, and competitive progression cannot be paywalled.
5. The server is authoritative for wallet balances, transactions, VIP status, expiry, and purchase verification.

## 3. KXP wallet

- Each account has one KXP wallet with a server-maintained integer balance.
- KXP is used only for approved virtual cosmetic or personalization items.
- Every balance change must create an immutable ledger entry with transaction ID, account ID, amount (+/-), reason, timestamp, and related purchase/reference ID.
- The client must never be allowed to set or directly overwrite a balance.
- Prevent duplicate credit/debit with idempotency keys and server-side transaction validation.
- Validate sufficient balance on the server before completing a KXP purchase.
- Show current balance and transaction history in the Wallet screen.
- Failed or cancelled purchases must not debit KXP. Refunds and reversals must create compensating ledger entries rather than editing history.
- No cash-out, peer-to-peer transfer, or conversion to real currency in this baseline specification.

## 4. VIP membership

- Offer fixed-term VIP durations of 7 days, 14 days, 1 month, 3 months, 6 months, and 12 months for each tier.\n- Approved VIP prices (IDR):\n\n  | Tier | 7 days | 14 days | 1 month | 3 months | 6 months | 12 months |\n  |---|---:|---:|---:|---:|---:|---:|\n  | Silver | Rp15.000 | Rp30.000 | Rp60.000 | Rp170.000 | Rp325.000 | Rp600.000 |\n  | Gold | Rp22.500 | Rp45.000 | Rp90.000 | Rp255.000 | Rp485.000 | Rp900.000 |\n  | Ultimate | Rp30.000 | Rp60.000 | Rp120.000 | Rp340.000 | Rp650.000 | Rp1.200.000 |\n\n- These are fixed-term purchases; do not imply automatic renewal. Display the exact duration and total price before purchase.\n- When a user purchases another term while VIP is active, add the purchased duration to the existing expiry date, subject to server validation.
- VIP status is an account entitlement, verified and time-bounded by the server.
- The client displays the current plan, active/expired status, and next renewal or expiry date when available.
- Support restore/refresh entitlement after reinstall or login on another device.
- Expired, refunded, revoked, or chargeback membership must no longer unlock VIP-only cosmetic conveniences.
- Exact plan names, prices, renewal terms, and benefit list are TBD.

### Permitted VIP benefits

VIP may provide cosmetic and personalization benefits, for example:
- Additional themes and visual customization.
- Profile frames, badges, presentation styles, and cosmetic effects.
- Convenience features that do not alter competition outcomes.

### Prohibited VIP/KXP benefits

Neither VIP nor KXP may provide:
- Higher player attributes, stronger players, exclusive competitive players, or gameplay boosts.
- Better matchmaking, easier opponents, extra competitive attempts, or preferential league placement.
- Extra squad slots or selection rules that change competitive fairness.
- Faster progression, paid wins, or competitive rewards unavailable under the same gameplay conditions to Free users.

## 5. Free account guarantees

Free accounts retain:
- Access to all standard online leagues and competitions.
- The same registration eligibility and competitive rules as VIP accounts.
- Official club and player catalog access needed to build an eligible squad.
- Normal gameplay, matchmaking, results, standings, and competitive progression.

VIP-only cosmetic customization may be limited, but this must not restrict participation or competitive functionality.

## 6. Purchase and entitlement flow

1. The user selects an available KXP package or one of the approved VIP tier/duration combinations.
2. The Android app starts the supported Google Play Billing purchase flow.
3. The app sends the purchase token and product identifier to the KeeyX backend.
4. The backend verifies the purchase with the billing provider before crediting KXP or granting VIP.
5. The backend records the provider transaction and applies the entitlement exactly once.
6. The app refreshes wallet balance and VIP status from the backend.
7. Restore/sync checks revalidate purchases on sign-in and app reinstall.

Never grant paid currency or VIP based solely on a client-side success callback. Handle pending, cancelled, refunded, revoked, and duplicate purchase states safely. Clearly disclose price, billing period, renewal/cancellation terms, and obtain required parent/guardian approval for purchases where applicable.

## 7. Suggested native screens

- **Wallet:** KXP balance, available KXP packages, cosmetic catalogue, transaction history.
- **VIP:** Silver, Gold, and Ultimate plans with 7-day, 14-day, 1-month, 3-month, 6-month, and 12-month choices; benefit comparison, current membership status, and restore purchase.
- **Purchase result:** pending/success/failure state with server-confirmed status.
- **Account entitlements:** a unified server-synced view of VIP and KXP, while keeping their balances and lifecycle separate.

## 8. Minimum backend data concepts

- `wallet_accounts`: account ID, KXP balance, updated timestamp, version.
- `wallet_ledger`: immutable transaction records and idempotency key.
- `store_products`: provider product ID, product type, active status, configured price metadata.
- `purchase_records`: provider transaction/token reference, account ID, state, verification timestamps.
- `vip_entitlements`: account ID, plan ID, start/end timestamps, status, provider purchase reference.

Use database transactions or equivalent atomic operations for ledger writes and entitlement grants. Enforce unique provider transaction references and idempotency keys.

## 9. Acceptance criteria

- A Free account can access and compete in every standard online league and competition.
- VIP and KXP are independent: either can exist without the other.
- All six approved VIP durations and their tier-specific prices can be configured and shown.
- KXP balance changes only after a verified server-side event.
- Duplicate purchase callbacks cannot duplicate KXP credits or VIP grants.
- Refund/revocation updates the relevant entitlement safely and leaves an auditable record.
- No VIP/KXP feature changes player strength, matchmaking fairness, league allocation, or competitive eligibility.
- Wallet and VIP state recover correctly after login on another device or reinstall.

## 10. Open decisions

The following are intentionally not fixed by this document:
- VIP plan names and exact cosmetic benefits.
- Monthly and annual prices.
- KXP package denominations and prices.
- Cosmetic catalogue and individual item prices.
- Whether VIP is implemented as auto-renewing subscriptions or fixed-term memberships, subject to billing-provider rules and product approval.
