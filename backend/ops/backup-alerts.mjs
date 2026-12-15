import { mkdir, readFile, writeFile, rename } from 'node:fs/promises';
import { dirname, resolve } from 'node:path';

const TYPES = new Set(['scheduler', 'verification', 'recovery', 'recovery_scheduler']);
const MAX_ALERTS = 500;

function safe(value, max = 240) {
  return typeof value === 'string' ? value.replace(/[\r\n\0]/g, ' ').trim().slice(0, max) : '';
}

async function readQueue(file) {
  try {
    const data = JSON.parse(await readFile(file, 'utf8'));
    return { version: 1, alerts: Array.isArray(data.alerts) ? data.alerts.slice(-MAX_ALERTS) : [] };
  } catch (error) {
    if (error.code === 'ENOENT') return { version: 1, alerts: [] };
    throw new Error('backup_alert_queue_corrupt');
  }
}

export async function enqueueBackupFailureAlert(event, statusFile = process.env.BACKUP_STATUS_FILE || './data/backup-status.json') {
  if (!event || event.status !== 'failed' || !TYPES.has(event.type)) throw new Error('invalid_backup_failure_alert');
  const file = resolve(process.env.BACKUP_ALERT_FILE || `${statusFile}.alerts.json`);
  await mkdir(dirname(file), { recursive: true, mode: 0o700 });
  const queue = await readQueue(file);
  const key = `${event.type}:${event.at}:${event.reference || ''}`;
  if (!queue.alerts.some(item => item.key === key)) {
    queue.alerts.push({ key, type: event.type, at: event.at, reference: safe(event.reference, 120), message: safe(event.message), status: 'pending', attempts: 0 });
    queue.alerts = queue.alerts.slice(-MAX_ALERTS);
    const temp = `${file}.${process.pid}.${Date.now()}.tmp`;
    await writeFile(temp, `${JSON.stringify(queue, null, 2)}\n`, { mode: 0o600, flag: 'wx' });
    await rename(temp, file);
  }
  return file;
}


export async function readBackupAlertQueue(env = process.env) {
  const file = resolve(env.BACKUP_ALERT_FILE || `${env.BACKUP_STATUS_FILE || './data/backup-status.json'}.alerts.json`);
  const queue = await readQueue(file);
  return {
    generated_at: new Date().toISOString(),
    summary: {
      pending: queue.alerts.filter(x => x.status === 'pending').length,
      sent: queue.alerts.filter(x => x.status === 'sent').length,
      exhausted: queue.alerts.filter(x => x.status === 'exhausted').length
    },
    alerts: queue.alerts.slice(-100).reverse().map(({ key, type, at, reference, message, status, attempts, sent_at, last_error }) => ({ key, type, at, reference, message, status, attempts, sent_at: sent_at || null, last_error: last_error || null }))
  };
}

export async function dispatchBackupFailureAlerts(env = process.env) {
  const file = resolve(env.BACKUP_ALERT_FILE || `${env.BACKUP_STATUS_FILE || './data/backup-status.json'}.alerts.json`);
  const queue = await readQueue(file);
  const pending = queue.alerts.filter(item => item.status === 'pending' && item.attempts < 5);
  if (!pending.length) return { pending: 0, sent: 0, failed: 0, delivery: env.SMTP_HOST && env.BACKUP_ALERT_EMAILS ? 'smtp_configured' : 'not_configured' };
  if (!env.SMTP_HOST || !env.SMTP_FROM || !env.BACKUP_ALERT_EMAILS) {
    return { pending: pending.length, sent: 0, failed: 0, delivery: 'not_configured', message: 'Configure SMTP_HOST, SMTP_PORT, SMTP_USER, SMTP_PASS, SMTP_FROM, and BACKUP_ALERT_EMAILS.' };
  }
  const nodemailer = (await import('nodemailer')).default;
  const transport = nodemailer.createTransport({ host: env.SMTP_HOST, port: Number(env.SMTP_PORT || 587), secure: env.SMTP_SECURE === 'true', auth: env.SMTP_USER ? { user: env.SMTP_USER, pass: env.SMTP_PASS || '' } : undefined, connectionTimeout: 10000, socketTimeout: 15000 });
  let sent = 0, failed = 0;
  for (const item of pending) {
    try {
      await transport.sendMail({ from: env.SMTP_FROM, to: env.BACKUP_ALERT_EMAILS, subject: `KeeyX backup/recovery ${item.type} failed`, text: `KeeyX backup/recovery operation failed.\nType: ${item.type}\nAt (UTC): ${item.at}\nReference: ${item.reference || 'n/a'}\nMessage: ${item.message || 'No details provided'}\n\nReview the Backup & Storage dashboard and server logs.` });
      item.status = 'sent'; item.sent_at = new Date().toISOString(); sent++;
    } catch (error) {
      item.attempts += 1; item.last_error = safe(error?.code || error?.message || 'smtp_delivery_failed', 120); if (item.attempts >= 5) item.status = 'exhausted'; failed++;
    }
  }
  const temp = `${file}.${process.pid}.${Date.now()}.tmp`;
  await writeFile(temp, `${JSON.stringify(queue, null, 2)}\n`, { mode: 0o600, flag: 'wx' });
  await rename(temp, file);
  await transport.close();
  return { pending: queue.alerts.filter(item => item.status === 'pending').length, sent, failed, delivery: 'smtp' };
}

if (import.meta.url === `file://${process.argv[1]}`) {
  const result = await dispatchBackupFailureAlerts();
  console.log(JSON.stringify(result));
}
