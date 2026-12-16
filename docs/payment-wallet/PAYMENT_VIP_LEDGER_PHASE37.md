# KeeyX Payment Ledger & VIP Grant — Phase 37

## Implemented in this phase
- Server-owned VIP plan catalog (IDR): 7, 14, 30, 90, 120, 180, and 365 days.
- Authenticated order creation; amount and duration are selected only from the server catalog.
- Account-scoped order history.
- Pending orders do not grant VIP.
- Generic webhook adapter verifies a timestamped HMAC-SHA256 signature over `timestamp.raw_body`, with a five-minute replay window.
- Webhook validates event ID, order ID, status, exact amount, and currency.
- Database transaction locks the order/account, records provider event IDs uniquely, and extends VIP from the later of now or the current expiry.
- Duplicate provider event IDs are idempotently acknowledged.
- Payment order and event ledger migrations added.

## Explicit limitations
- This is a provider-neutral webhook contract, not an integration with iPaymu, Midtrans, Xendit, Stripe, or another payment provider.
- No checkout URL/payment QR is generated. The order endpoint returns `checkout_available: false` until a provider adapter is implemented and configured.
- The webhook secret must be configured only after the real provider's signature format is mapped and independently verified. Do not assume a provider signs payloads using this generic format.
- No admin dashboard or manual VIP grant endpoint is included.
- No live payment, settlement, refund, chargeback, or reconciliation test was possible without provider credentials and a deployed environment.

## Deployment steps before enabling collection
1. Choose a supported payment provider and implement its official signature verification and event mapping.
2. Configure the provider's webhook URL over HTTPS and store its secret in a server secret manager.
3. Apply migrations with a migration role; use a least-privilege runtime database role.
4. Run provider sandbox tests for success, failure, duplicate delivery, mismatched amount/currency, expired orders, and delayed events.
5. Add refund/chargeback handling and reconciliation before production launch.

Never accept amount, plan duration, or VIP state from the Android client as proof of payment. Never expose webhook secrets or private signing keys in the APK.
