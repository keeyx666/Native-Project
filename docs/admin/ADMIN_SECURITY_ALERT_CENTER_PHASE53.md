# KeeyX Admin Security Alert Center — Phase 53

## Delivered
- Severity-specific alert thresholds for `warning` and `critical`, editable only by an Owner with valid MFA.
- Configurable event-count windows with strict server-side bounds (2–1,000 events; 1–1,440 minutes).
- Incident aggregation with open / acknowledged / resolved workflow. Repeated activity reopens a resolved incident within the same deduplication window.
- Email alert outbox using the backend SMTP transport and `ADMIN_ALERT_EMAILS`; delivery retries are bounded to five attempts.
- Dashboard view for thresholds, incidents, and acknowledge/resolve actions.
- Auditor role can inspect alert configuration and incidents; Operator can acknowledge/resolve; Owner can change thresholds.
- Migration `012_admin_security_alerts.sql` added to the ordered migration runner.

## Default thresholds
- Warning: 5 events in 10 minutes.
- Critical: 2 events in 5 minutes.

## Configuration
Set `ADMIN_ALERT_EMAILS` on the backend only to a comma-separated list of approved security mailbox addresses. If empty, incidents are still recorded but email delivery is disabled. SMTP credentials remain backend-only.

## Limitations / deployment
- Migration 012 is prepared but not applied to a production database.
- Email delivery requires working SMTP and verified recipient mailboxes.
- Alert thresholds are count-based and should be tuned after observing real traffic; they are not a substitute for an external SIEM or 24/7 incident response.
- No production deployment or APK build was performed.

## Phase 53.1 verification fix
- Corrected PostgreSQL queue-claim clause ordering to `ORDER BY ... LIMIT ... FOR UPDATE SKIP LOCKED`, so bounded concurrent outbox workers can claim rows with valid PostgreSQL syntax.
- Added a contract test that guards this ordering and retry bound.
