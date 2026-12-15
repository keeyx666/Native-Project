import { mkdir, readFile, rename, writeFile, open } from 'node:fs/promises';
import { dirname, resolve } from 'node:path';
import { enqueueBackupFailureAlert } from './backup-alerts.mjs';

const TYPES = new Set(['scheduler', 'verification', 'recovery', 'recovery_scheduler']);
const STATES = new Set(['running', 'success', 'failed', 'skipped']);
const MAX_EVENTS = 200;

function cleanText(value, max = 240) {
  return typeof value === 'string' ? value.replace(/[\r\n\0]/g, ' ').trim().slice(0, max) : '';
}

export function validateBackupStatus(input) {
  if (!input || !TYPES.has(input.type) || !STATES.has(input.status)) throw new Error('invalid_backup_status');
  const at = input.at ? new Date(input.at) : new Date();
  if (!Number.isFinite(at.getTime())) throw new Error('invalid_status_timestamp');
  return {
    type: input.type,
    status: input.status,
    at: at.toISOString(),
    duration_ms: Number.isSafeInteger(input.duration_ms) && input.duration_ms >= 0 ? Math.min(input.duration_ms, 86400000) : null,
    reference: cleanText(input.reference, 120) || null,
    message: cleanText(input.message, 240) || null
  };
}

async function readState(file) {
  try {
    const parsed = JSON.parse(await readFile(file, 'utf8'));
    return { version: 1, latest: parsed.latest && typeof parsed.latest === 'object' ? parsed.latest : {}, events: Array.isArray(parsed.events) ? parsed.events.slice(-MAX_EVENTS) : [] };
  } catch (error) {
    if (error.code === 'ENOENT') return { version: 1, latest: {}, events: [] };
    throw new Error('backup_status_store_corrupt');
  }
}

export async function readBackupStatusStore(file = process.env.BACKUP_STATUS_FILE || './data/backup-status.json') {
  const path = resolve(file);
  const state = await readState(path);
  return { generated_at: new Date().toISOString(), latest: state.latest, recent_events: state.events.slice(-30).reverse(), source: 'shared_local_status_store' };
}

export async function recordBackupStatus(input, file = process.env.BACKUP_STATUS_FILE || './data/backup-status.json') {
  const event = validateBackupStatus(input);
  const path = resolve(file);
  await mkdir(dirname(path), { recursive: true, mode: 0o700 });
  const lockPath = `${path}.lock`;
  let lock;
  const deadline = Date.now() + 5000;
  while (!lock) {
    try { lock = await open(lockPath, 'wx', 0o600); }
    catch (error) {
      if (error.code !== 'EEXIST' || Date.now() >= deadline) throw new Error('backup_status_store_busy');
      await new Promise(resolveWait => setTimeout(resolveWait, 40));
    }
  }
  try {
    const state = await readState(path);
    state.latest[event.type] = event;
    state.events.push(event);
    state.events = state.events.slice(-MAX_EVENTS);
    const temp = `${path}.${process.pid}.${Date.now()}.tmp`;
    await writeFile(temp, `${JSON.stringify(state, null, 2)}\n`, { mode: 0o600, flag: 'wx' });
    await rename(temp, path);
    if (event.status === 'failed') {
      try { await enqueueBackupFailureAlert(event, file); }
      catch (error) { process.stderr.write(`Backup alert queue warning: ${error.message}\n`); }
    }
    return event;
  } finally {
    await lock.close();
    const { unlink } = await import('node:fs/promises');
    await unlink(lockPath).catch(() => {});
  }
}
