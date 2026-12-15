import { spawn } from 'node:child_process';
import { createReadStream, createWriteStream } from 'node:fs';
import { mkdtemp, readFile, readdir, rename, rm, stat, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join, resolve } from 'node:path';
import { createCipheriv, createHash, randomBytes, scrypt as scryptCb } from 'node:crypto';
import { promisify } from 'node:util';
import { pipeline } from 'node:stream/promises';
import { recordBackupStatus } from './backup-status-store.mjs';
const scrypt = promisify(scryptCb);
const startedAt = Date.now();
let backupFile = null;

async function status(status, message, reference = null) {
  try {
    await recordBackupStatus({ type: 'scheduler', status, duration_ms: status === 'running' ? null : Date.now() - startedAt, message, reference });
  } catch (error) {
    process.stderr.write(`Backup status store warning: ${error.message}\n`);
  }
}

await status('running', 'Automated database backup started');
try {
  const dir = resolve(process.env.BACKUP_DIR || './backups');
  const pass = process.env.BACKUP_PASSPHRASE || '';
  if (!process.env.DATABASE_URL) throw new Error('DATABASE_URL is required');
  if (Buffer.byteLength(pass) < 16) throw new Error('BACKUP_PASSPHRASE must be at least 16 characters');
  const work = await mkdtemp(join(tmpdir(), 'keeyx-backup-'));
  try {
    await (await import('node:fs/promises')).mkdir(dir, { recursive: true, mode: 0o700 });
    const dump = join(work, 'database.dump');
    await run('pg_dump', ['--format=custom', '--no-owner', '--no-acl', '--file', dump, process.env.DATABASE_URL]);
    const salt = randomBytes(16), iv = randomBytes(12), key = await scrypt(pass, salt, 32, { N: 1 << 15, r: 8, p: 1, maxmem: 64 * 1024 * 1024 });
    const cipher = createCipheriv('aes-256-gcm', key, iv);
    const stamp = new Date().toISOString().replaceAll(':','').replaceAll('.','-');
    const output = join(dir, `keeyx-${stamp}.kxbak`), partial = `${output}.partial`;
    const header = Buffer.from(JSON.stringify({ format:'KEEYX-BACKUP-1', kdf:'scrypt', N:32768, r:8, p:1, salt:salt.toString('base64'), iv:iv.toString('base64') })+'\n');
    const out = createWriteStream(partial, { mode:0o600 }); out.write(header);
    await pipeline(createReadStream(dump), cipher, out);
    const tag = cipher.getAuthTag();
    await writeFile(`${partial}.tag`, tag, { mode:0o600 });
    await rename(partial, output); await rename(`${partial}.tag`, `${output}.tag`);
    const bytes = (await stat(output)).size;
    const hash = await digest(output); await writeFile(`${output}.sha256`, `${hash}  ${output.split('/').at(-1)}\n`, { mode:0o600 });
    const keep = Math.max(2, Math.min(90, Number(process.env.BACKUP_RETENTION_COUNT || 14)));
    const backups = (await readdir(dir)).filter(x => /^keeyx-.*\.kxbak$/.test(x)).sort().reverse();
    for (const old of backups.slice(keep)) await rm(join(dir,old),{force:true}), await rm(join(dir,`${old}.tag`),{force:true}), await rm(join(dir,`${old}.sha256`),{force:true});
    backupFile = output;
    await status('success', `Backup created (${bytes} bytes)`, output.split('/').at(-1));
    console.log(JSON.stringify({ status:'backup_created', file:output, bytes, sha256:hash, retention:keep }));
  } finally { await rm(work,{recursive:true,force:true}); }
} catch (error) {
  await status('failed', error?.message || 'Backup failed', backupFile ? backupFile.split('/').at(-1) : null);
  throw error;
}
async function run(cmd,args){ await new Promise((ok,fail)=>{ const p=spawn(cmd,args,{stdio:'inherit',env:process.env}); p.on('error',fail); p.on('exit',c=>c===0?ok():fail(new Error(`${cmd} exited ${c}`))); }); }
async function digest(file){ const h=createHash('sha256'); for await (const chunk of createReadStream(file)) h.update(chunk); return h.digest('hex'); }
