# KeeyX Wallet VIP Purchase — Phase 43

## Implemented
- Added `POST /v1/wallet/vip-purchases`, authenticated to the current KeeyX account.
- Plan IDs and IDR prices are resolved only from the server-owned `PAYMENT_PLANS` catalog. The client cannot submit a price or duration.
- Requires a UUID `Idempotency-Key`; account/key uniqueness prevents duplicate debit and entitlement grants on retries.
- Uses one PostgreSQL transaction and row locks for purchase, wallet, and account.
- Checks available balance before debit. Insufficient balance returns HTTP 409 and does not change wallet balance or VIP entitlement.
- Successful purchase debits wallet ledger, updates account VIP expiry, and marks purchase paid in the same transaction.
- Extends an existing valid VIP expiry rather than replacing remaining time.
- Added Android `NativeWalletApiClient.purchaseVipWithWallet(...)`, which sends the plan ID and idempotency key and accepts only a paid server response.

## Database
Apply `backend/migrations/006_wallet_vip_purchase.sql` after migrations 001–005.

## Not implemented / release blockers
- This endpoint is not yet wired to a visible purchase button in the Android Wallet/VIP screen.
- No refund/reversal workflow for wallet-funded VIP purchases yet.
- No production database migration has been applied.
- No full Gradle APK build or device test was run in this environment.
- Wallet credits and VIP entitlements remain server-authoritative; do not edit local saves to obtain VIP.
