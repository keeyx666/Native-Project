import { spawn } from 'node:child_process';
import { open, mkdir, unlink } from 'node:fs/promises';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { readBackupStatusStore, recordBackupStatus } from './backup-status-store.mjs';
import { getRecoveryDrillPolicy, evaluateRecoveryDrillPolicy } from './recovery-drill-policy.mjs';

const here = dirname(fileURLToPath(import.meta.url));

export function selectVerifiedArchive(latest = {}) {
  const verification = latest.verification;
  if (verification?.status !== 'success' || typeof verification.reference !== 'string') return null;
  const reference = verification.reference;
  return /^keeyx-[A-Za-z0-9T_Z.-]+\.kxbak$/.test(reference) ? reference : null;
}

export async function runScheduledRecoveryDrill({ env = process.env, now = new Date(), spawnProcess = spawn } = {}) {
  const startedAt = Date.now();
  const report = async (status, message, reference = null) => {
    try { await recordBackupStatus({ type: 'recovery_scheduler', status, duration_ms: status === 'running' ? null : Date.now() - startedAt, reference, message }, env.BACKUP_STATUS_FILE || './data/backup-status.json'); }
    catch (error) { process.stderr.write(`Recovery scheduler status warning: ${error.message}\n`); }
  };
  await report('running', 'Recovery scheduler evaluation started');
  const policy = getRecoveryDrillPolicy(env);
  const statusFile = resolve(env.BACKUP_STATUS_FILE || './data/backup-status.json');
  const store = await readBackupStatusStore(statusFile);
  const decision = evaluateRecoveryDrillPolicy({ policy, latest: store.latest, now });
  if (!decision.eligible) { await report('skipped', decision.reason); return { started: false, reason: decision.reason }; }

  const archive = selectVerifiedArchive(store.latest);
  if (!archive) { await report('skipped', 'verified_archive_reference_missing'); return { started: false, reason: 'verified_archive_reference_missing' }; }

  const lockPath = resolve(env.RECOVERY_DRILL_LOCK_FILE || `${statusFile}.recovery-scheduler.lock`);
  await mkdir(dirname(lockPath), { recursive: true, mode: 0o700 });
  let lock;
  try { lock = await open(lockPath, 'wx', 0o600); }
  catch (error) {
    if (error.code === 'EEXIST') { await report('skipped', 'scheduler_already_running'); return { started: false, reason: 'scheduler_already_running' }; }
    throw error;
  }

  try {
    // Re-read after acquiring the lock to close the race with another scheduler process.
    const fresh = await readBackupStatusStore(statusFile);
    const freshDecision = evaluateRecoveryDrillPolicy({ policy, latest: fresh.latest, now: new Date() });
    if (!freshDecision.eligible) { await report('skipped', freshDecision.reason); return { started: false, reason: freshDecision.reason }; }
    const freshArchive = selectVerifiedArchive(fresh.latest);
    if (!freshArchive) { await report('skipped', 'verified_archive_reference_missing'); return { started: false, reason: 'verified_archive_reference_missing' }; }
    const child = spawnProcess(process.execPath, [resolve(here, 'recovery-drill.mjs'), freshArchive], {
      cwd: resolve(env.KEEYX_BACKEND_CWD || process.cwd()),
      env,
      stdio: 'inherit'
    });
    const exitCode = await new Promise((resolveExit, reject) => {
      child.once('error', reject);
      child.once('exit', code => resolveExit(code ?? 1));
    });
    await report(exitCode === 0 ? 'success' : 'failed', exitCode === 0 ? 'Recovery drill scheduler completed successfully' : `Recovery drill process exited ${exitCode}`, freshArchive);
    return { started: true, archive: freshArchive, exit_code: exitCode };
  } catch (error) {
    await report('failed', error?.message || 'Recovery scheduler failed');
    throw error;
  } finally {
    await lock.close();
    await unlink(lockPath).catch(() => {});
  }
}

if (process.argv[1] && fileURLToPath(import.meta.url) === resolve(process.argv[1])) {
  try {
    const result = await runScheduledRecoveryDrill();
    console.log(JSON.stringify(result));
    if (result.started && result.exit_code !== 0) process.exitCode = result.exit_code;
  } catch (error) {
    console.error(error.message);
    process.exitCode = 1;
  }
}
