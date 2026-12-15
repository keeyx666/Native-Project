# KeeyX Phase 70 — Backup & Recovery Alerting

## Implemented
- Failed backup, verification, recovery, and recovery-scheduler events are queued by the shared backup status store.
- Alert queue supports deduplication and bounded retention (500 records).
- SMTP dispatcher sends pending alerts when `SMTP_HOST`, `SMTP_FROM`, `BACKUP_ALERT_EMAILS`, and SMTP credentials are configured.
- Delivery failures increment retry attempts; after five failed attempts an alert is marked `exhausted` rather than remaining silently pending forever.
- Admin API `GET /v1/admin/backup/alerts` exposes bounded, sanitized alert metadata to authenticated admins with at least Auditor role and records an audit event.
- Backup & Storage dashboard displays pending, sent, and exhausted counts plus recent alert history.
- No SMTP credentials or message secrets are returned by the dashboard API.

## Operator configuration
Set `BACKUP_STATUS_FILE` to the persistent shared status-store path. Optionally set `BACKUP_ALERT_FILE` to a persistent alert queue path. Configure `SMTP_HOST`, `SMTP_PORT`, `SMTP_SECURE`, `SMTP_USER`, `SMTP_PASS`, `SMTP_FROM`, and `BACKUP_ALERT_EMAILS` on the trusted backend host. Run `npm run backup:alerts:dispatch` from `backend` on an operator-controlled schedule (for example, a system scheduler). The dispatcher is not automatically installed or activated by this change.

## Validation
- `node --check` passed for the modified alert module, server, and dashboard JavaScript.
- `npm test`: 67/67 tests passed.
- Tests cover queue visibility, Auditor authorization/audit logging, dashboard states, and retry exhaustion.

## Not performed
No production SMTP delivery, live backup failure, server scheduler installation, or cloud recovery operation was performed. Delivery remains inactive until the operator configures SMTP and schedules the dispatcher.
