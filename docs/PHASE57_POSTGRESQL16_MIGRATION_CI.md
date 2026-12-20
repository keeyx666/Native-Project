# PHASE57 — PostgreSQL 16 Migration CI

Date: 2026-12-20
Branch: feature/manual-wallet-topup
Status: CI configuration committed; execution result pending GitHub Actions

## Work completed

- Hardened the migration runner entrypoint check using Node's fileURLToPath() and path.resolve(), avoiding direct comparison of a URL pathname with an argv path.
- Extended .github/workflows/test-backend.yml with an isolated PostgreSQL 16 service job.
- The job installs backend dependencies, runs the complete ordered migration chain against a disposable CI database, then runs migration status to confirm the ledger recognizes the applied files.
- The existing Node test job remains intact. It continues to run backend/test via npm test, including the PHASE56 static UUID migration contract tests.

## Safety boundary

The PostgreSQL service exists only inside the GitHub Actions job. It does not use DATABASE_URL secrets, VPS credentials, Firebase, or any production data. No production database has been contacted or changed.

The CI run has not been observed from this session. Therefore no claim is made that all migrations pass. The first workflow run is the verification gate; if it fails, capture the exact migration filename and PostgreSQL error before changing SQL.

## Remaining work

1. Observe the GitHub Actions run and resolve any SQL compatibility failures.
2. Add integration assertions for schema_migrations row count and selected UUID foreign-key column types if the initial chain succeeds.
3. Build a separate, reviewed forward-upgrade/baseline procedure for existing databases. Never convert historical BIGINT account references without a trusted account mapping.
4. Only after clean-install and upgrade safety are proven, proceed to the Online GM account/ledger implementation.

All Rank entry fee remains 25,000,000 GM per club per season. No GM ledger, production schema, Firebase Firestore, KXP, VIP, or .Xsave data was changed.
