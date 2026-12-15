# KeeyX Admin Staff Management — Phase 51

## Delivered
- Database-backed admin staff role overrides: viewer, auditor, operator, approver, owner.
- `GET /v1/admin/staff` and `PUT /v1/admin/staff` endpoints restricted to active owner admins with valid MFA.
- Only accounts already present in backend `ADMIN_EMAILS` can be managed; dashboard cannot expand the server trust boundary.
- Owners can set/restore roles or disable an allowlisted admin account.
- Disabled staff are rejected by `requireAdmin` on subsequent admin API requests.
- Role and disable changes are written to the admin audit log in the same database transaction.
- An owner cannot demote or disable their own account through this endpoint.
- Added dashboard tab and migration `010_admin_staff.sql`.

## Deployment
1. Back up the production database.
2. Apply migrations using `npm run migrate` with production backend environment.
3. Keep `ADMIN_EMAILS` and initial `ADMIN_ROLE_MAP` in backend-only secrets.
4. Deploy backend and dashboard assets together.
5. Ensure each staff account has MFA enabled before operational access.

## Constraints
- No production deployment or database migration was performed.
- Staff must already exist in `accounts` and remain in `ADMIN_EMAILS`.
- MFA remains required on every admin API request.
- No Android APK changes in this phase.

## Validation
- `node --check src/server.js`, `node --check src/migrate.js`, `node --check admin/admin.js` passed.
- Backend contract tests: 32/32 passed.
