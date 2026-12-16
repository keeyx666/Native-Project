# KeeyX Phase 68 — Recovery Drill Scheduler Execution

## Delivered
- Added `backend/ops/recovery-drill-scheduler.mjs` as a one-shot scheduler runner suitable for an external UTC cron/system scheduler.
- Runner evaluates the Phase 67 policy, requires a recent successful verification record with a safe archive basename, and launches the existing isolated recovery drill.
- Uses an exclusive lock file (`wx`) to prevent concurrent scheduler invocations and re-reads status after locking to reduce race conditions.
- Schedule remains disabled by default. No daemon, cron entry, cloud credentials, or production schedule is installed by this source change.
- Added `npm run backup:recovery-scheduler` and documented environment variables in `.env.example`.

## Operation
1. Configure the same persistent `BACKUP_STATUS_FILE` for the backup, verification, recovery drill, and dashboard processes.
2. Configure cloud backup credentials, passphrase, a dedicated empty recovery database, and `RECOVERY_TARGET_CONFIRM=ISOLATED_EMPTY_RECOVERY_DATABASE` on the trusted operator host.
3. Set `RECOVERY_DRILL_SCHEDULE_ENABLED=true` and configure the UTC hour/minute and interval.
4. Invoke `npm run backup:recovery-scheduler` once per minute from an external scheduler in UTC. The runner exits without starting if outside the configured minute, disabled, too early, a recovery is running, verification is stale/missing, or the verified archive reference is invalid.
5. Monitor the recovery status store and admin dashboard.

Example cron (UTC): `* * * * * cd /srv/keeyx/backend && npm run backup:recovery-scheduler`.

## Safety and limitations
- The drill continues to use the existing isolated-target validation and empty-database guard. Do not point `RECOVERY_DATABASE_URL` at production.
- The runner is one-shot; it does not install or manage cron/systemd/Kubernetes schedules.
- No live cloud download or database restore was performed in this environment. Production activation requires operator-managed credentials and a separately provisioned recovery database.
- A local lock file only coordinates processes sharing that filesystem. Multi-host deployments must use a shared distributed lock or a single designated scheduler host.
