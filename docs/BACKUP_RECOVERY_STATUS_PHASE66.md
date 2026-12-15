# KeeyX Phase 66 — Automated Recovery Drill Status Integration

The isolated S3-compatible recovery drill now reports `recovery` lifecycle events to the shared backup status store. It records `running` before validation/download, `success` only after restore and restored-object checks, and `failed` on an error. Status-store errors are warnings and do not replace the drill's actual exit result.

Run with `npm run backup:recovery-drill -- keeyx-<timestamp>.kxbak`. The operator must configure the S3 bucket/prefix, backup passphrase, source and dedicated recovery database URLs, AWS-compatible CLI credentials, `pg_restore`, and `RECOVERY_TARGET_CONFIRM=ISOLATED_EMPTY_RECOVERY_DATABASE`. The target must be a separate empty PostgreSQL database. The drill refuses a target matching the source database and refuses to restore into a non-empty target.

Set `BACKUP_STATUS_FILE` to the same persistent shared-local status file used by the backend dashboard and other backup jobs. The drill has not been run against a production bucket or database in this environment; tests validate contracts and target guards only.
