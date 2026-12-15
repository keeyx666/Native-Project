import { readBackupStatusStore } from './backup-status-store.mjs';

const integer = (value, fallback, min, max, name) => {
  const parsed = value === undefined || value === '' ? fallback : Number(value);
  if (!Number.isInteger(parsed) || parsed < min || parsed > max) throw new Error(`${name} must be an integer from ${min} to ${max}`);
  return parsed;
};

export function getRecoveryDrillPolicy(env = process.env) {
  const enabled = env.RECOVERY_DRILL_SCHEDULE_ENABLED === 'true';
  const intervalDays = integer(env.RECOVERY_DRILL_INTERVAL_DAYS, 30, 1, 365, 'RECOVERY_DRILL_INTERVAL_DAYS');
  const utcHour = integer(env.RECOVERY_DRILL_UTC_HOUR, 3, 0, 23, 'RECOVERY_DRILL_UTC_HOUR');
  const utcMinute = integer(env.RECOVERY_DRILL_UTC_MINUTE, 0, 0, 59, 'RECOVERY_DRILL_UTC_MINUTE');
  const requireVerification = env.RECOVERY_DRILL_REQUIRE_VERIFICATION !== 'false';
  const maxVerificationAgeHours = integer(env.RECOVERY_DRILL_MAX_VERIFICATION_AGE_HOURS, 168, 1, 2160, 'RECOVERY_DRILL_MAX_VERIFICATION_AGE_HOURS');
  return { enabled, interval_days: intervalDays, utc_hour: utcHour, utc_minute: utcMinute, require_recent_verification: requireVerification, max_verification_age_hours: maxVerificationAgeHours, timezone: 'UTC' };
}

export function evaluateRecoveryDrillPolicy({ policy, latest = {}, now = new Date() }) {
  if (!policy.enabled) return { eligible: false, reason: 'schedule_disabled' };
  if (now.getUTCHours() !== policy.utc_hour || now.getUTCMinutes() !== policy.utc_minute) return { eligible: false, reason: 'outside_scheduled_minute' };
  const last = latest.recovery;
  if (last?.status === 'running') return { eligible: false, reason: 'recovery_already_running' };
  const lastSuccess = last?.status === 'success' ? Date.parse(last.at) : NaN;
  if (Number.isFinite(lastSuccess) && now.getTime() - lastSuccess < policy.interval_days * 86400000) return { eligible: false, reason: 'interval_not_elapsed' };
  if (policy.require_recent_verification) {
    const verification = latest.verification;
    const verifiedAt = Date.parse(verification?.at || '');
    if (verification?.status !== 'success' || !Number.isFinite(verifiedAt) || now.getTime() - verifiedAt > policy.max_verification_age_hours * 3600000 || verifiedAt > now.getTime() + 60000) return { eligible: false, reason: 'recent_backup_verification_required' };
  }
  return { eligible: true, reason: 'policy_satisfied' };
}

export async function getRecoveryDrillDecision({ env = process.env, now = new Date() } = {}) {
  const policy = getRecoveryDrillPolicy(env);
  const store = await readBackupStatusStore(env.BACKUP_STATUS_FILE || './data/backup-status.json');
  return { evaluated_at: now.toISOString(), policy, decision: evaluateRecoveryDrillPolicy({ policy, latest: store.latest, now }) };
}

if (process.argv[1] && import.meta.url === new URL(`file://${process.argv[1]}`).href) {
  try { console.log(JSON.stringify(await getRecoveryDrillDecision(), null, 2)); }
  catch (error) { console.error(error.message); process.exitCode = 1; }
}
