# KeeyX Phase 54 — Backup & Disaster Recovery

## Delivered
- Operator-run PostgreSQL custom-format dump via `pg_dump`.
- AES-256-GCM encryption; key derived from a secret passphrase with scrypt (N=32768, r=8, p=1).
- Separate authentication-tag and SHA-256 integrity sidecars.
- Bounded local retention (2–90 archives; default 14).
- Restore verifies the archive hash and GCM authentication before invoking `pg_restore`.
- Destructive restore requires `RESTORE_CONFIRM=RESTORE_KEEYX_DATABASE`.
- Operational instructions, offsite-storage and recovery-drill limitations documented.

## Verification
- `node --check backend/ops/backup-db.mjs` — passed.
- `node --check backend/ops/restore-db.mjs` — passed.
- `node --check backend/src/server.js` — passed.
- `npm test` — 40/40 passed.
- ZIP integrity checked after packaging.

## Not performed / limitations
- No production database was accessed or backed up.
- No restore was run; restore is destructive and must first target a separate recovery database.
- No cloud/offsite upload, scheduled job, WAL archiving, or point-in-time recovery was configured.
- PostgreSQL client binaries (`pg_dump`, `pg_restore`) must be installed on the trusted operator host. Backup passphrase must be held separately in a secret manager.
- No Android APK build or server deployment was performed.
