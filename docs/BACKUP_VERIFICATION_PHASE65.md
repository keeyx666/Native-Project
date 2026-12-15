# KeeyX Phase 65 — Automated Backup Verification Integration

This phase adds `backend/ops/verify-backup.mjs` and the `npm run backup:verify` operator command.

The verifier selects the newest `keeyx-*.kxbak` archive in `BACKUP_DIR` by default, or accepts an explicit archive path within that directory. It checks the SHA-256 sidecar, validates the backup envelope and supported scrypt parameters, authenticates/decrypts the AES-256-GCM payload using the configured `BACKUP_PASSPHRASE`, and runs `pg_restore --list` against a temporary decrypted dump. Temporary plaintext is removed after the check.

Verification emits `running`, `success`, or `failed` events to the shared backup status store using `BACKUP_STATUS_FILE`. It does not restore a database, modify an archive, delete retained backups, or contact an offsite bucket.

## Run

From `backend/`:

```sh
npm run backup:verify
# or verify a specific archive inside BACKUP_DIR
npm run backup:verify -- ./backups/keeyx-example.kxbak
```

Required: `BACKUP_PASSPHRASE`, `pg_restore`, an archive plus `.tag` and `.sha256` sidecars. Set `BACKUP_DIR` and `BACKUP_STATUS_FILE` consistently with the backup job and dashboard backend.

## Limitations

This validates the local encrypted archive and PostgreSQL custom-archive readability. It is not a full database recovery drill, does not prove application-level consistency, and does not verify remote object storage. A live backup archive was not available in this build environment; tests validate contracts and supporting logic only.
