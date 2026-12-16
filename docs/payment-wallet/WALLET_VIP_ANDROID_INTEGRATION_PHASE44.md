# KeeyX Phase 44 — Wallet VIP purchase UI integration

## Delivered
- Added a native Android section to the existing Wallet screen for all seven server-defined VIP plan IDs.
- Each plan requires an explicit confirmation dialog showing the selected duration and displayed IDR price.
- Purchase calls the authenticated `NativeWalletApiClient.purchaseVipWithWallet` method on a background thread.
- The client validates the returned plan ID, `paid` status, IDR currency, amount, balance, and VIP expiry before the UI reports success.
- On success, the displayed balance is updated from the server response and wallet balance/ledger are reloaded.
- Errors (including insufficient balance, expired session, and backend unavailable) are shown without granting local VIP.
- Purchase controls remain disabled unless a valid local session and HTTPS backend configuration exist.
- VIP expiry is displayed as a local date/time rather than a raw epoch value.

## Server-side guarantees relied upon
The backend endpoint `POST /v1/wallet/vip-purchases` owns plan prices, locks the purchase/wallet/account rows, debits the wallet and extends VIP in one database transaction, and enforces account-scoped idempotency. The Android client does not set the price or entitlement.

## Verification
- `node --check backend/src/server.js`: passed.
- `npm test` in `backend/`: 22/22 tests passed.
- ZIP integrity: checked after packaging.
- Full Android Gradle build/device test: not run; this environment has no configured Android SDK/Gradle build toolchain.

## Not production-ready yet
- Backend must be deployed over HTTPS and database migrations applied by an authorized operator.
- Account authentication and Midtrans credentials must be configured server-side.
- Test a Sandbox top-up followed by a Wallet VIP purchase on a real Android device.
- Verify insufficient-balance behavior, network interruption/retry, duplicate tap behavior, logout/account switching, and expiry refresh.
