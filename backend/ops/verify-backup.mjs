import { createReadStream, createWriteStream } from 'node:fs';
import { mkdtemp, readFile, readdir, rm, stat } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { basename, join, resolve } from 'node:path';
import { createDecipheriv, createHash, scrypt as scryptCb } from 'node:crypto';
import { promisify } from 'node:util';
import { pipeline } from 'node:stream/promises';
import { spawn } from 'node:child_process';
import { recordBackupStatus } from './backup-status-store.mjs';

const scrypt = promisify(scryptCb);
const startedAt = Date.now();
const backupDir = resolve(process.env.BACKUP_DIR || './backups');
const passphrase = process.env.BACKUP_PASSPHRASE || '';
const requested = process.argv[2];
let reference = requested ? basename(requested) : null;

async function record(status, message) {
  try {
    await recordBackupStatus({ type: 'verification', status, duration_ms: status === 'running' ? null : Date.now() - startedAt, reference, message });
  } catch (error) {
    process.stderr.write(`Verification status store warning: ${error.message}\n`);
  }
}

await record('running', 'Backup integrity verification started');
try {
  if (Buffer.byteLength(passphrase) < 16) throw new Error('BACKUP_PASSPHRASE must be at least 16 characters');
  let file;
  if (requested) {
    file = resolve(requested);
    if (!file.startsWith(`${backupDir}${process.platform === 'win32' ? '\\\\' : '/'}`)) throw new Error('Backup file must be inside BACKUP_DIR');
  } else {
    const candidates = (await readdir(backupDir)).filter(name => /^keeyx-.*\.kxbak$/.test(name)).sort().reverse();
    if (!candidates.length) throw new Error('No backup archive found');
    file = join(backupDir, candidates[0]);
    reference = candidates[0];
  }
  const info = await stat(file);
  if (!info.isFile()) throw new Error('Backup archive is not a regular file');
  const hashFile = await readFile(`${file}.sha256`, 'utf8');
  const expected = hashFile.trim().split(/\s+/)[0]?.toLowerCase();
  const actual = await digest(file);
  if (!/^[a-f0-9]{64}$/.test(expected || '') || expected !== actual) throw new Error('Backup SHA-256 verification failed');

  const input = createReadStream(file);
  let header = Buffer.alloc(0);
  for await (const chunk of input) {
    const newline = chunk.indexOf(10);
    if (newline >= 0) {
      header = Buffer.concat([header, chunk.subarray(0, newline)]);
      input.destroy();
      break;
    }
    header = Buffer.concat([header, chunk]);
    if (header.length > 4096) throw new Error('Backup header is invalid');
  }
  if (!header.length) throw new Error('Backup header is missing');
  const metadata = JSON.parse(header.toString('utf8'));
  if (metadata.format !== 'KEEYX-BACKUP-1' || metadata.kdf !== 'scrypt' || metadata.N !== 32768 || metadata.r !== 8 || metadata.p !== 1) throw new Error('Unsupported backup format or KDF parameters');
  const salt = Buffer.from(metadata.salt, 'base64');
  const iv = Buffer.from(metadata.iv, 'base64');
  if (salt.length !== 16 || iv.length !== 12) throw new Error('Backup encryption metadata is invalid');
  const tag = await readFile(`${file}.tag`);
  if (tag.length !== 16) throw new Error('Backup authentication tag is invalid');
  const key = await scrypt(passphrase, salt, 32, { N: 1 << 15, r: 8, p: 1, maxmem: 64 * 1024 * 1024 });
  const decipher = createDecipheriv('aes-256-gcm', key, iv);
  decipher.setAuthTag(tag);
  const work = await mkdtemp(join(tmpdir(), 'keeyx-verify-'));
  try {
    const dump = join(work, 'database.dump');
    const source = createReadStream(file);
    let skipped = false;
    const stripHeader = async function* () {
      for await (const chunk of source) {
        if (!skipped) {
          const newline = chunk.indexOf(10);
          if (newline < 0) continue;
          skipped = true;
          if (newline + 1 < chunk.length) yield chunk.subarray(newline + 1);
        } else yield chunk;
      }
      if (!skipped) throw new Error('Backup header delimiter is missing');
    };
    await pipeline(stripHeader(), decipher, createWriteStream(dump, { mode: 0o600, flags: 'wx' }));
    await run('pg_restore', ['--list', dump]);
    const dumpBytes = (await stat(dump)).size;
    if (dumpBytes <= 0) throw new Error('Decrypted database archive is empty');
    const result = { status: 'verification_passed', file: reference, archive_bytes: info.size, dump_bytes: dumpBytes, integrity: 'sha256+aes-256-gcm+pg_restore-list' };
    await record('success', 'Backup checksum, authentication, decryption, and PostgreSQL archive listing passed');
    console.log(JSON.stringify(result));
  } finally {
    await rm(work, { recursive: true, force: true });
  }
} catch (error) {
  await record('failed', error?.message || 'Backup verification failed');
  throw error;
}

async function digest(file) {
  const hash = createHash('sha256');
  for await (const chunk of createReadStream(file)) hash.update(chunk);
  return hash.digest('hex');
}
function run(command, args) {
  return new Promise((resolveRun, reject) => {
    const child = spawn(command, args, { stdio: 'inherit', env: process.env });
    child.once('error', reject);
    child.once('exit', code => code === 0 ? resolveRun() : reject(new Error(`${command} exited ${code}`)));
  });
}
