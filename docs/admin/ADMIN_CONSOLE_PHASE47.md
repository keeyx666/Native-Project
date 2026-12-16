# KeeyX Admin Console — Phase 47

## Delivered
- Server-side admin allowlist (`ADMIN_EMAILS`) checked against the authenticated account email; no client-supplied role is trusted.
- Admin overview metrics for accounts, active VIP, payment orders and pending top-ups.
- Account-scoped search by email and read-only payment order listing/filtering.
- Server-owned VIP catalog price editing. Checkout and wallet VIP purchase both resolve plan amount/duration through the database catalog.
- Time-bounded per-plan promotions with a maximum 80% discount; public catalog exposes only an active promotion's discounted price.
- Audited manual VIP grant/revoke actions with reason and bounded expiry.
- Migration `007_admin_console.sql`; migration runner now applies `006_wallet_vip_purchase.sql` and `007_admin_console.sql` after earlier migrations.

## Admin setup
Set `ADMIN_EMAILS` on the backend only to a comma-separated list of verified operator account email addresses. Do not add this setting to Android or a public repository. Sign in using a normal verified account matching the allowlist. Admin endpoints require its normal bearer session. If the allowlist is empty, admin endpoints return `503 admin_allowlist_not_configured`.

## Endpoints
- `GET /v1/admin/overview`
- `GET /v1/admin/orders?status=pending|paid|failed`
- `GET /v1/admin/accounts?email=...`
- `GET /v1/admin/catalog`
- `PUT /v1/admin/catalog` with `{ "plans": [{"id":"vip-7d","days":7,"amount":50000}, ...all seven plans] }`
- `GET /v1/admin/promotions`
- `POST /v1/admin/promotions` with `{ "plan_id":"vip-30d", "discount_percent":10, "enabled":true, "starts_at":"ISO-8601", "ends_at":"ISO-8601" }`
- `POST /v1/admin/accounts/{uuid}/vip` with `{ "action":"grant|revoke", "reason":"...", "expires_at":<epoch-seconds for grant> }`

## Safety / limitations
- This is an API foundation, not a graphical admin dashboard. No Android admin screen was added.
- Admin access is email-allowlist based and requires secure operation of the backend environment; production should additionally require MFA and network/access controls.
- Manual VIP changes are audited, but they do not represent a payment and must be reserved for documented support corrections/compensation.
- No refund/chargeback automation, staff role hierarchy, two-person approval, admin UI, deployment, or production database migration has been performed.
- The migration runner applies all migrations in order. Back up the database before production migration.
- No production secrets or merchant credentials are included.
