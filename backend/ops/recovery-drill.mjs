import { createReadStream, createWriteStream } from 'node:fs';
import { mkdtemp, readFile, rm, stat } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { basename, join } from 'node:path';
import { createDecipheriv, createHash, scrypt as scryptCb } from 'node:crypto';
import { promisify } from 'node:util';
import { pipeline } from 'node:stream/promises';
import { spawn } from 'node:child_process';
import pg from 'pg';
import { assertRecoveryTarget } from './recovery-target.mjs';
import { recordBackupStatus } from './backup-status-store.mjs';

const scrypt = promisify(scryptCb);
const startedAt = Date.now();
const archive = process.argv[2];
const reference = archive ? basename(archive) : null;
async function record(status, message) {
  try { await recordBackupStatus({ type: 'recovery', status, duration_ms: status === 'running' ? null : Date.now() - startedAt, reference, message }); }
  catch (error) { process.stderr.write(`Recovery status store warning: ${error.message}\n`); }
}
await record('running', 'Isolated recovery drill started');
let work;
let client;
try {
  if (!archive || !/^keeyx-[A-Za-z0-9T_Z.-]+\.kxbak$/.test(reference)) throw new Error('Usage: npm run backup:recovery-drill -- keeyx-<timestamp>.kxbak');
  const bucket = process.env.BACKUP_S3_BUCKET;
  const passphrase = process.env.BACKUP_PASSPHRASE || '';
  const targetUrl = process.env.RECOVERY_DATABASE_URL || '';
  if (!bucket) throw new Error('BACKUP_S3_BUCKET is required');
  if (Buffer.byteLength(passphrase) < 16) throw new Error('BACKUP_PASSPHRASE must be at least 16 bytes');
  if (process.env.RECOVERY_TARGET_CONFIRM !== 'ISOLATED_EMPTY_RECOVERY_DATABASE') throw new Error('Set RECOVERY_TARGET_CONFIRM=ISOLATED_EMPTY_RECOVERY_DATABASE only after provisioning a dedicated empty recovery database');
  assertRecoveryTarget(process.env.DATABASE_URL || '', targetUrl);
  const prefix = (process.env.BACKUP_S3_PREFIX || 'keeyx/database').replace(/^\/+|\/+$/g, '');
  const region = process.env.BACKUP_S3_REGION || process.env.AWS_REGION || 'ap-southeast-1';
  const endpoint = process.env.BACKUP_S3_ENDPOINT_URL;
  work = await mkdtemp(join(tmpdir(), 'keeyx-recovery-drill-'));
  client = new pg.Client({ connectionString: targetUrl, connectionTimeoutMillis: 10000, statement_timeout: 30000 });
  for (const suffix of ['', '.tag', '.sha256']) {
    const key = `s3://${bucket}/${prefix}/${reference}${suffix}`;
    await run('aws', ['s3', 'cp', key, join(work, `${reference}${suffix}`), '--region', region, '--only-show-errors', ...(endpoint ? ['--endpoint-url', endpoint] : [])]);
  }
  const local = join(work, reference);
  const expected = (await readFile(`${local}.sha256`, 'utf8')).trim().split(/\s+/)[0];
  if (!/^[a-f0-9]{64}$/i.test(expected)) throw new Error('Remote SHA-256 sidecar is malformed');
  const hash = createHash('sha256');
  for await (const chunk of createReadStream(local)) hash.update(chunk);
  const actual = hash.digest('hex');
  if (actual !== expected.toLowerCase()) throw new Error('Downloaded backup SHA-256 mismatch');
  const { line, bytes } = await firstLine(local);
  const meta = JSON.parse(line);
  if (meta.format !== 'KEEYX-BACKUP-1' || meta.kdf !== 'scrypt' || meta.N !== 32768 || !Number.isInteger(meta.r) || !Number.isInteger(meta.p)) throw new Error('Unsupported encrypted backup header');
  const salt = Buffer.from(meta.salt, 'base64');
  const iv = Buffer.from(meta.iv, 'base64');
  const tag = await readFile(`${local}.tag`);
  if (salt.length !== 16 || iv.length !== 12 || tag.length !== 16) throw new Error('Invalid backup cryptographic metadata');
  const key = await scrypt(passphrase, salt, 32, { N: meta.N, r: meta.r, p: meta.p, maxmem: 64 * 1024 * 1024 });
  const decipher = createDecipheriv('aes-256-gcm', key, iv);
  decipher.setAuthTag(tag);
  const dump = join(work, 'recovery.dump');
  await pipeline(createReadStream(local, { start: bytes }), decipher, createWriteStream(dump, { mode: 0o600, flags: 'wx' }));
  if ((await stat(dump)).size === 0) throw new Error('Decrypted dump is empty');
  await run('pg_restore', ['--list', dump], true);
  await client.connect();
  const current = await client.query('SELECT current_database() AS database');
  const existing = await client.query("SELECT count(*)::int AS count FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace WHERE n.nspname NOT IN ('pg_catalog','information_schema') AND c.relkind IN ('r','p','v','m','S','f')");
  if (existing.rows[0].count !== 0) throw new Error('Recovery database is not empty; refusing to restore');
  await run('pg_restore', ['--no-owner', '--no-acl', '--exit-on-error', '--dbname', targetUrl, dump]);
  const restored = await client.query("SELECT count(*)::int AS count FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace WHERE n.nspname NOT IN ('pg_catalog','information_schema') AND c.relkind IN ('r','p','v','m','S','f')");
  if (restored.rows[0].count < 1) throw new Error('Restore completed but no user database objects were found');
  const result = { status: 'isolated_recovery_drill_passed', archive: reference, targetDatabase: current.rows[0].database, sha256: actual, restoredObjects: restored.rows[0].count, checks: ['cloud_download_triplet', 'sha256', 'aes-256-gcm', 'pg_restore_list', 'target_is_empty', 'isolated_restore', 'restored_objects_present'] };
  await record('success', `Isolated restore passed; ${restored.rows[0].count} database objects verified`);
  console.log(JSON.stringify(result));
} catch (error) {
  await record('failed', error?.message || 'Recovery drill failed');
  throw error;
} finally {
  await client?.end().catch(() => {});
  if (work) await rm(work, { recursive: true, force: true });
}
function firstLine(file) {
  return new Promise((resolvePromise, reject) => {
    let data = Buffer.alloc(0);
    const stream = createReadStream(file);
    stream.on('data', chunk => { data = Buffer.concat([data, chunk]); const i = data.indexOf(10); if (i >= 0) { stream.destroy(); resolvePromise({ line: data.subarray(0, i).toString('utf8'), bytes: i + 1 }); } else if (data.length > 8192) { stream.destroy(); reject(new Error('Backup header too large')); } });
    stream.on('error', error => { if (error.code !== 'ERR_STREAM_DESTROYED') reject(error); });
    stream.on('end', () => reject(new Error('Backup header missing')));
  });
}
function run(command, args, capture = false) {
  return new Promise((ok, fail) => { const child = spawn(command, args, { stdio: capture ? 'ignore' : 'inherit', env: process.env }); child.once('error', fail); child.once('exit', code => code === 0 ? ok() : fail(new Error(`${command} exited ${code}`))); });
}
