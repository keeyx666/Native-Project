# KeeyX Admin Security – Phase 49

## Delivered
- Added an authenticated admin audit-log API (`GET /v1/admin/audit`, maximum 100 newest entries).
- Added an admin approval queue (`GET /v1/admin/approvals`).
- Manual VIP grant/revoke no longer applies immediately. It creates a pending approval request.
- A different allowlisted admin account must approve the request. The requesting admin cannot approve their own request.
- VIP changes are applied inside a database transaction and recorded in the audit log after approval.
- Added migration `008_admin_approvals.sql` and included it in the migration runner.
- Added dashboard tabs for approval queue and audit history.

## Important deployment requirements
- Apply database migrations before deploying the updated API.
- Configure at least two separately controlled admin accounts in `ADMIN_EMAILS`; with only one admin identity, VIP approval requests intentionally remain pending.
- Admin identity is still authenticated through the existing account session plus server-side email allowlist.
- This phase does **not** implement MFA/TOTP, hardware security keys, staff roles, or approval for price/promotion changes. Those remain follow-up security work.
- No production database migration or deployment was run in this environment.

## Validation
- Node syntax checks for server, migration runner, and dashboard JavaScript.
- Contract tests cover admin authentication, bounded audit retrieval, distinct-admin approval, migration schema, and dashboard views.
