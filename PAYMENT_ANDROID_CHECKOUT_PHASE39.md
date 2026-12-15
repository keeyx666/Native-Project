# KeeyX Phase 39 — Android Midtrans Checkout

## Implemented
- Added `NativeMidtransPaymentApiClient` for authenticated `POST /v1/payments/orders` and `GET /v1/payments/orders`.
- The client requires a configured HTTPS API origin, uses the current encrypted account access token, rejects malformed checkout URLs, limits response size, disables redirects/cache, and never contains Midtrans Server Key or Client Key.
- Added a native Android VIP plan screen with the server-owned plan identifiers/prices mirrored for display: 7, 14, 30, 90, 120, 180 days and 365 days.
- Checkout creation and payment history run on background threads.
- The returned HTTPS Midtrans checkout URL is opened using Android `ACTION_VIEW`; no embedded WebView is used.
- Added account screen navigation to VIP/payment page.
- UI states explain that login/backend configuration are prerequisites; buttons remain disabled when no valid local session or HTTPS API origin exists.
- Payment status is not inferred from the browser return. Server webhook + Midtrans Core API verification remains the only grant path.

## Verification
- Source-level review performed.
- JUnit tests added for HTTPS origin validation.
- Full Android Gradle build, JUnit execution, device checkout, and Sandbox transaction were not run because this environment does not provide the Android SDK/Gradle wrapper or Midtrans credentials/hosted HTTPS backend.

## Required before live use
- Deploy backend Phase 38 behind HTTPS and configure `keeyxApiBaseUrl` / `KEEYX_API_BASE_URL` at build time.
- Configure eligible adult/operator-managed Midtrans Sandbox merchant credentials and webhook URL on the backend.
- Complete real Google/email authentication and token refresh integration before checkout can be used; current Account screen still has authentication placeholders.
- Verify Sandbox success, pending, expiry, cancellation, duplicate webhook, and order-history behavior on an Android device.
- Production requires merchant approval, Production credentials, refunds/chargebacks/reconciliation, privacy/terms, and security review.

## Safety and payment boundary
- No payment secrets are embedded in APK.
- Android never activates VIP directly. It only displays server-backed order history and opens hosted checkout.
- Do not use a browser return/deep link as proof of payment.
