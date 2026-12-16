# KeeyX Admin Dashboard — Phase 48

## Delivered
- Responsive dark-themed web dashboard served by the backend at `/admin`.
- Overview cards for account count, active VIP, pending/paid orders and paid IDR.
- Payment order listing and status filter.
- Email account search and VIP status display.
- Editable seven-plan VIP catalog prices.
- Promotion editor with plan, discount, active flag and start/end timestamps.
- Uses existing authenticated `/v1/admin/*` endpoints; server-side `ADMIN_EMAILS` allowlist remains the authorization authority.
- Bearer token is held in page memory only; no localStorage/sessionStorage or third-party scripts.
- Content Security Policy, no-store, no-referrer and frame denial headers on dashboard assets.

## Open
Visit `/admin` on the deployed backend. Authenticate normally with a verified account in the server-side admin allowlist, then paste that account's short-lived access token into the dashboard. The dashboard is not a separate login provider and does not elevate privileges.

## Not included / not verified
- No production deployment, domain, HTTPS certificate, database migration, admin account or MFA setup was performed.
- No refund/chargeback, manual VIP grant/revoke controls, staff hierarchy or two-person approval UI.
- The dashboard is browser-based and does not add an Android native admin screen.
- Android APK build is unrelated and was not run. Full Gradle/Android SDK availability is not assumed.
