# KeeyX Wallet Native Android — Phase 42

## Delivered
- Added `NativeWalletApiClient` for authenticated HTTPS calls to wallet balance, top-up creation, top-up status, and ledger history endpoints.
- Added a native Wallet entry point on the home screen and a native Wallet page.
- Wallet page displays server-reported IDR balance, accepts top-up amount from Rp10,000 to Rp5,000,000, opens the Midtrans HTTPS checkout URL, checks the latest top-up status, and loads ledger history.
- Network operations run on background threads. Access token is read from the encrypted Android session store and is never written to logs or preferences by this client.
- UI explicitly describes wallet balance as internal app credit, not withdrawable cash.

## API contract used
- `GET /v1/wallet`
- `POST /v1/wallet/topups` with `{ "amount": <IDR integer> }`
- `GET /v1/wallet/topups/{id}/status`
- `GET /v1/wallet/transactions`

## Not yet complete
- No wallet spend/debit endpoint or VIP purchase using wallet balance exists yet.
- Login provider is not active in the current app UI; a valid authenticated session is required.
- Production HTTPS backend, Midtrans credentials, database migration application, and Sandbox/device tests remain required.
- Full Gradle/APK build has not been run in this environment because Android SDK/Gradle are unavailable.
