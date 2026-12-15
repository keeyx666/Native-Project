# KeeyX Phase 38 — Indonesia-first Midtrans Checkout

## Decision
Midtrans is the default Indonesian payment provider. The default catalog remains IDR. PayPal code is retained only as optional international/legacy integration and is not used by the default checkout endpoint.

## Implemented
- `POST /v1/payments/orders` now creates a Midtrans Snap transaction using the server-owned VIP plan and IDR amount.
- Returns the hosted `checkout_url` and `snap_token` only after Midtrans creates the transaction.
- `POST /v1/payments/midtrans/webhook` validates the SHA-512 notification signature and then calls Midtrans Core API GET Status before processing the transaction.
- Only `settlement`, or `capture` with `fraud_status=accept`, grants VIP.
- Pending notifications do not grant VIP.
- Payment event idempotency and database row locks protect against duplicate settlement processing.
- New migration `004_midtrans.sql` adds Midtrans order reference support.
- Migration runner now applies migrations 001 through 004 in order.
- Environment variables added for Sandbox/Production selection and server-side keys.

## Verification
- `node --check backend/src/server.js`: passed.
- `node --check backend/src/migrate.js`: passed.
- `node --check backend/test/contracts.test.js`: passed.
- `node --test backend/test/contracts.test.js`: 13/13 passed.
- ZIP integrity check: see archive validation.

## Not done / release blockers
- No Midtrans merchant account, credentials, webhook URL registration, or production activation was created.
- Sandbox network checkout was not executed because credentials and hosted HTTPS endpoint are unavailable.
- Android checkout UI is not yet wired to open the returned `checkout_url` and refresh order status.
- Payment method availability is controlled by the merchant dashboard and provider approval. Do not promise every method until enabled; examples include QRIS, GoPay, ShopeePay, bank transfer/VA, retail outlets, and cards.
- Refunds, chargebacks, reconciliation, merchant legal terms, privacy notices, and adult-managed merchant onboarding remain required before production.
- Never place Midtrans Server Key in the APK or source control.

## Adult account boundary
Any merchant account, business verification, payment settlement, and production financial credentials must be managed by an eligible adult/authorized business operator. This phase uses code/configuration placeholders and does not create or activate a merchant account.
