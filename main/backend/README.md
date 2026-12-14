# KeeyX Account & VIP API (Phase 36 foundation)

Node.js 20 API implementation aligned to the Android clients' Phase 24–35 contracts.
This is a deployable backend foundation, not a live hosted service. It requires an operator-owned PostgreSQL database, Google OAuth Web Client ID, SMTP account, OTP HMAC secret, and RSA private key.

## Implemented endpoints

- `POST /v1/auth/session`: Google ID-token verification (issuer/audience/signature/expiry via Google Auth Library), then KeeyX session issue.
- `POST /v1/auth/email/otp/request`: six-digit OTP, hashed with server HMAC, five-minute default expiry, per-email hourly request cap, SMTP delivery.
- `POST /v1/auth/email/otp/verify`: attempt cap, expiry check, one-time consumption, account/session issue.
- `POST /v1/auth/refresh`: refresh-token rotation; previous token revoked transactionally.
- `POST /v1/auth/logout`: revoke by supplied bearer/access and/or refresh token.
- `GET /v1/me/entitlement`: authenticated account lookup and RSA-SHA256 signature in the exact canonical format expected by Android.
- `GET /v1/payments/catalog`: server-owned IDR VIP plan catalog.
- `POST /v1/payments/orders`: authenticated PayPal Checkout order creation; returns an approval URL only when provider configuration is complete.
- `POST /v1/payments/paypal/capture`: authenticated server-side PayPal capture after payer approval; verifies completed capture and exact USD amount before granting VIP.
- `POST /v1/payments/paypal/webhook`: PayPal webhook verification through PayPal's official verification API; only `PAYMENT.CAPTURE.COMPLETED` can settle a matching order.
- `GET /v1/payments/orders`: account-scoped payment history.
- `POST /v1/payments/webhook`: retained generic timestamped HMAC-SHA256 contract for non-PayPal integrations; it cannot settle PayPal orders.
- `GET /healthz`: process health only (not a database readiness check).

Tokens are random opaque values; only SHA-256 hashes are stored. Access token default lifetime is 15 minutes; refresh lifetime default is 30 days. The server never sends OTP values back to the client and does not log bearer tokens, OTPs, or email addresses.

## Setup

1. Provision PostgreSQL 16 and a domain with HTTPS termination (Caddy, nginx, or a managed load balancer). Do not expose port 8080 directly to the public internet.
2. Create a Google OAuth **Web application** client. Set `GOOGLE_WEB_CLIENT_ID` to its client ID; do not put a client secret in the APK.
3. Generate a 2048-bit-or-stronger RSA key pair. Keep the private key in a secret manager / mounted secret file. Configure the matching public key (X.509 SubjectPublicKeyInfo DER, Base64) in Android build property `KEEYX_VIP_PUBLIC_KEY_BASE64`.
4. Copy `.env.example` to `.env` and set every required value. Generate `OTP_HMAC_SECRET` from a cryptographically secure random source (at least 32 bytes). Configure a real SMTP sender.
5. Apply `migrations/001_initial.sql` and `migrations/002_payments.sql` using a migration-capable database role. The runtime DB role should have only the permissions required by this schema.
6. Install dependencies with `npm ci` after creating and committing a lockfile in your deployment repository; run `npm test`, then `npm start` behind HTTPS.
7. Configure Android build with the public API origin only: `-PkeeyxApiBaseUrl=https://api.your-domain.example` and `-PkeeyxVipPublicKeyBase64="$KEEYX_VIP_PUBLIC_KEY_BASE64"`.

For local container development, copy `.env.example` to `.env`, configure secrets, set `POSTGRES_PASSWORD`, then use `docker compose up --build`. Apply the migration with a one-off Node environment configured with `DATABASE_URL`; the sample compose intentionally does not auto-run schema changes at API startup.

## Important integration boundaries

- The current Android `/v1/auth/session` client sends `{provider, identity_token}`. This server intentionally accepts `provider=google`; email OTP uses the separate request/verify endpoints.
- The current Android OTP client sends `{email}` and receives `{challenge_id, expires_at}`, then sends `{challenge_id, code}` and receives the standard session grant.
- The current Android refresh client sends `{refresh_token}`; response is `{account_id, access_token, refresh_token, expires_at}`.
- The current Android logout client sends `{access_token?, refresh_token?}` and expects a JSON success body.
- VIP canonical payload is exactly `keeyx-vip-v1\n<account_id>\n<true|false>\n<expires_at>` without a trailing newline, signed using RSA-SHA256.

## PayPal Sandbox setup (operator-managed)

1. Use a PayPal Business/merchant account managed by an eligible adult account owner. Keep all credentials in the backend secret manager; never place them in Android or source control.
2. Create a PayPal REST app in Sandbox and set `PAYPAL_ENV=sandbox`, `PAYPAL_CLIENT_ID`, `PAYPAL_CLIENT_SECRET`, and the webhook ID created for the HTTPS listener `POST /v1/payments/paypal/webhook`.
3. Subscribe the webhook to `PAYMENT.CAPTURE.COMPLETED`. The backend verifies each notification using PayPal's `/v1/notifications/verify-webhook-signature` API before processing it.
4. Set HTTPS return/cancel URLs and configure all seven `PAYPAL_PRICE_VIP_*_USD` values as server-owned two-decimal USD prices. These are deliberately not calculated from IDR at runtime: an operator must approve the displayed USD prices and FX/fee policy first.
5. Apply `003_paypal.sql`, run tests, and use Sandbox buyer/merchant accounts for end-to-end tests. Switch to Live only after merchant eligibility, pricing, refunds, legal terms, and production webhook configuration have been reviewed by the responsible adult/business operator.

PayPal's Orders API is called only by this backend. The buyer approval URL is opened outside the app; after return, the authenticated app calls the backend capture endpoint. A verified `PAYMENT.CAPTURE.COMPLETED` webhook is an additional settlement path. Both paths share an idempotent database transaction so VIP is not extended twice.

## Not included / release blockers

No live PayPal credentials, merchant account, webhook registration, USD price approval, admin interface, refund/chargeback handling, account deletion workflow, privacy/consent UI, distributed abuse throttling, device-risk policy, production TLS/proxy config, backups/restore drills, monitoring, or deployment secrets are provided. Sandbox integration code is present but not connected to a hosted service or Android checkout UI. VIP columns default to inactive; do not manually update production VIP records outside a verified payment/admin workflow. The API is not live until hosted and security-reviewed.


## Indonesia-first payments (Midtrans Sandbox)

The primary `/v1/payments/orders` checkout now creates an IDR Midtrans Snap transaction. The API returns `checkout_url` and `snap_token`; the client opens the hosted checkout page. The actual payment methods shown are controlled by the merchant's Midtrans account/dashboard activation. Available methods can include QRIS, GoPay, ShopeePay, bank Virtual Accounts/transfers, retail outlets, and cards; do not promise every channel until it is enabled and approved for the merchant.

Configure `MIDTRANS_ENV=sandbox`, `MIDTRANS_SERVER_KEY`, and `MIDTRANS_CLIENT_KEY` on the backend only. Snap checkout uses `https://app.sandbox.midtrans.com` in Sandbox and `https://app.midtrans.com` in Production. Core API status verification uses `https://api.sandbox.midtrans.com` and `https://api.midtrans.com`, respectively. Production requires approved merchant onboarding and production credentials. The notification endpoint is `POST /v1/payments/midtrans/webhook`. It validates Midtrans's SHA-512 signature, then fetches the transaction status directly from Midtrans before changing the local order or granting VIP. Only `settlement`, or `capture` with `fraud_status=accept`, grants VIP. Pending notifications do not grant access.

Migration `004_midtrans.sql` adds the Midtrans order reference. Apply migrations in order using `node src/migrate.js`. Do not expose Server Key or Client Key in the Android APK. For production, configure the notification URL in the Midtrans dashboard to the HTTPS endpoint above, enable only merchant-approved methods, and test success/pending/expire/cancel/duplicate callbacks in Sandbox. Refunds, chargebacks, and settlement reconciliation remain production launch requirements.

The previous PayPal implementation remains optional legacy/international code; the default checkout path is now Midtrans IDR. Do not activate PayPal for Indonesia unless a separate international pricing and merchant review is completed.
