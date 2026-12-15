# KeeyX Wallet Top-up — Phase 41

## Implemented backend foundation

- IDR wallet account with integer rupiah balance.
- Authenticated wallet balance and transaction-history endpoints.
- Authenticated Midtrans Snap top-up order creation.
- Amount is accepted only as an integer from Rp10,000 through Rp5,000,000; provider price comes from this validated server-side amount, never from a client-supplied checkout URL or paid flag.
- Maximum three pending top-ups created per account in a rolling 24-hour window.
- Top-up provider order IDs use the `kxw-` prefix and are stored separately from VIP payment orders.
- Midtrans webhook validates its SHA-512 signature, then the backend fetches authoritative Core API status and checks exact order ID, amount, and IDR currency.
- A wallet credit is applied inside a database transaction after `settlement`, or `capture` with `fraud_status=accept`; row locking and unique `wallet_ledger.topup_id` prevent duplicate credits.
- Pending, failed, and paid top-ups are represented separately. Failed/expired/cancelled payments do not credit balance.

## API

- `POST /v1/wallet/topups` — bearer-authenticated `{ "amount": 50000 }`; returns local top-up, Snap checkout URL and token.
- `GET /v1/wallet` — bearer-authenticated IDR balance.
- `GET /v1/wallet/transactions` — bearer-authenticated latest 100 ledger entries.
- `GET /v1/wallet/topups/{id}/status` — bearer-authenticated status refresh from Midtrans Core API.
- Existing `POST /v1/payments/midtrans/webhook` also handles wallet top-up notifications.

## Migration and tests

Apply `005_wallet.sql` after migrations 001–004. `node src/migrate.js` now includes it. Run `npm test` from `backend/`.

## Not included / release blockers

- Android wallet UI/client is not wired in this phase.
- No spend/debit API exists; wallet balance cannot yet be used to purchase VIP or anything else.
- No admin adjustments, refunds, chargeback handling, reconciliation job, ledger export, or wallet terms/consumer disclosure.
- No live Midtrans credentials, merchant onboarding, webhook registration, database deployment, or end-to-end Sandbox transaction was performed.
- Wallet credits are internal app balance only, not cash, bank deposits, or a transferable payment instrument. Do not describe them as withdrawable.
- Production launch requires review by the responsible adult/business operator and applicable Indonesian payment, consumer-protection, privacy, and tax requirements.
