import { createReadStream, createWriteStream } from 'node:fs';
import { mkdtemp, readFile, rm, stat } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join, resolve } from 'node:path';
import { createDecipheriv, createHash, scrypt as scryptCb } from 'node:crypto';
import { promisify } from 'node:util';
import { pipeline } from 'node:stream/promises';
import { spawn } from 'node:child_process';
const scrypt=promisify(scryptCb), file=resolve(process.argv[2]||'');
if(!process.env.DATABASE_URL) throw new Error('DATABASE_URL is required');
if(process.env.RESTORE_CONFIRM!=='RESTORE_KEEYX_DATABASE') throw new Error('Set RESTORE_CONFIRM=RESTORE_KEEYX_DATABASE after verifying the target database');
const pass=process.env.BACKUP_PASSPHRASE||''; if(Buffer.byteLength(pass)<16) throw new Error('BACKUP_PASSPHRASE must be at least 16 characters');
const dir=await mkdtemp(join(tmpdir(),'keeyx-restore-'));
try{
 const header=await firstLine(file); const meta=JSON.parse(header.line);
 if(meta.format!=='KEEYX-BACKUP-1'||meta.kdf!=='scrypt'||meta.N!==32768) throw new Error('Unsupported backup format');
 const hash=createHash('sha256'); for await(const c of createReadStream(file)) hash.update(c);
 const expected=(await readFile(`${file}.sha256`,'utf8')).trim().split(/\s+/)[0]; const actual=hash.digest('hex');
 if(expected!==actual||expected.length!==64) throw new Error('Backup SHA-256 verification failed');
 const salt=Buffer.from(meta.salt,'base64'),iv=Buffer.from(meta.iv,'base64'),tag=await readFile(`${file}.tag`);
 const key=await scrypt(pass,salt,32,{N:meta.N,r:meta.r,p:meta.p,maxmem:64*1024*1024});
 const decipher=createDecipheriv('aes-256-gcm',key,iv); decipher.setAuthTag(tag);
 const dump=join(dir,'restore.dump'); await pipeline(createReadStream(file,{start:header.bytes}),decipher,createWriteStream(dump,{mode:0o600}));
 await run('pg_restore',['--clean','--if-exists','--no-owner','--no-acl','--exit-on-error','--dbname',process.env.DATABASE_URL,dump]);
 console.log(JSON.stringify({status:'restore_completed',file,integrity:'sha256+aes-256-gcm'}));
} finally { await rm(dir,{recursive:true,force:true}); }
async function firstLine(path){let line='',bytes=0;for await(const c of createReadStream(path)){const i=c.indexOf(10);if(i>=0){line+=c.subarray(0,i).toString('utf8');bytes+=i+1;return{line,bytes};}line+=c.toString('utf8');bytes+=c.length;if(bytes>8192)throw new Error('Backup header too large');}throw new Error('Backup header missing');}
function run(cmd,args){return new Promise((ok,fail)=>{const p=spawn(cmd,args,{stdio:'inherit',env:process.env});p.on('error',fail);p.on('exit',c=>c===0?ok():fail(new Error(`${cmd} exited ${c}`)));});}
