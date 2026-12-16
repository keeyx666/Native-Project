# KeeyX Admin Security – Phase 50

## Delivered
- Added TOTP MFA enrollment and confirmation endpoints for allowlisted admin accounts.
- TOTP secrets are encrypted at rest with AES-256-GCM using a server-only 32-byte key.
- Admin API calls require a current six-digit TOTP in `X-KeeyX-Admin-TOTP`; verification accepts the current 30-second period plus/minus one period.
- Added server-side role mapping (`viewer`, `auditor`, `operator`, `approver`, `owner`) through `ADMIN_ROLE_MAP`.
- Read-only overview/orders/account/catalog views require `viewer`; audit requires `auditor`; catalog and promotion changes require `operator`; VIP requests/approvals require `approver`; MFA enrollment requires `owner`.
- Added migration `009_admin_mfa_roles.sql` and updated migration runner.
- Admin dashboard now accepts an authenticator code and provides MFA setup/confirmation controls.

## Required server configuration
- `ADMIN_EMAILS`: allowlisted admin emails.
- `ADMIN_ROLE_MAP`: explicit `email:role` mappings. Example: `operator@example.com:owner,finance@example.com:auditor`.
- `ADMIN_MFA_ENCRYPTION_KEY`: exactly 64 hexadecimal characters (32 random bytes), stored only in the backend secret manager.
- Apply migration 009 before deploying the updated backend.

## MFA setup
1. Sign in to the admin account and paste its access token in `/admin`.
2. Select **Siapkan MFA** and add the returned secret to an authenticator app.
3. Enter the six-digit authenticator code and select **Aktifkan MFA**.
4. Enter a fresh code in the MFA field when connecting to the dashboard. Every admin API request includes that code.

The setup secret is shown once in the page response; store it securely. There is no self-service MFA reset endpoint. Recovery must be handled through a controlled server/database recovery process by an authorized operator.

## Limitations / deployment status
- This is a TOTP implementation, not hardware-key/WebAuthn MFA.
- Role assignments are server environment configuration, not a self-service staff management UI.
- The current admin session token is not cryptographically bound to the MFA factor; the backend requires a valid TOTP header on each admin API request.
- No production database migration or deployment was performed.
- This phase does not build an Android APK. Full APK build remains unavailable in this environment without Android SDK/Gradle setup.

## Validation
- `node --check backend/src/server.js`
- `node --check backend/src/migrate.js`
- `node --check backend/admin/admin.js`
- Backend contract tests: 31/31 passed.
