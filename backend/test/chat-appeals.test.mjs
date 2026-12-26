import test from 'node:test';
import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { createRequire } from 'node:module';
import { readFile } from 'node:fs/promises';
import { appeal, decideAppeal, pendingAppeals, restrictions } from '../src/chat-appeals.mjs';
import { reviewChatReport } from '../src/global-chat.mjs';

const id = randomUUID();
const input = {restriction_id:id,reason:'Please review this decision',decision:'revoked'};

test('malformed appeals never reach storage', async () => {
  for (const bad of [null, {}, {...input,restriction_id:'invalid'}, ...['short',' '.repeat(12),'a'.repeat(501),{},'bad\0characters'].map(reason=>({...input,reason}))]) {
    assert.equal(await appeal(null,id,bad),400);
    assert.equal(await decideAppeal(null,null,id,bad),400);
  }
  assert.equal(await decideAppeal(null,null,id,{...input,decision:'approve'}),400);
});

test('appeal scoped to session and replay returns conflict', async () => {
  const db = {query(sql,params) {
    assert.deepEqual(params,[id,id,input.reason]);
    assert.match(sql,/account_id=\$2 AND expires_at>now\(\) AND appeal_status IS NULL/);
    return {rowCount:0};
  }};
  assert.equal(await appeal(db,id,{...input,account_id:randomUUID()}),409);
});

test('audit failure rolls back appeal review',async () => {
  const calls=[];
  const db={query(sql){calls.push(sql.split(' ')[0]);return {rowCount:1};}, release(){calls.push('release');}};
  await assert.rejects(decideAppeal({connect:async()=>db},async()=>{throw Error('audit down');},id,input),/audit down/);
  assert.deepEqual(calls,['BEGIN','UPDATE','ROLLBACK','release']);
});

// Opt in only against a disposable PostgreSQL database. All fixtures stay in a random schema.
test('PostgreSQL: overlapping mutes, parallel appeals, reviewer separation and expiry',
  {skip:!process.env.KEEYX_TEST_DATABASE_URL}, async () => {
  const {Pool}=createRequire(import.meta.url)('pg');
  const schema='test_'+randomUUID().replaceAll('-','');
  const pool=new Pool({connectionString:process.env.KEEYX_TEST_DATABASE_URL,options:'-c search_path='+schema});
  const [author,reporter,issuer,reviewer]=Array.from({length:4},()=>randomUUID());
  const audit=async()=>{};
  try {
    await pool.query('CREATE SCHEMA '+schema);
    await pool.query('CREATE TABLE accounts(id uuid primary key)');
    await pool.query('INSERT INTO accounts SELECT unnest($1::uuid[])',[[author,reporter,issuer,reviewer]]);
    const migrate=async name=>pool.query(await readFile(new URL('../migrations/'+name+'.sql',import.meta.url),'utf8'));
    await migrate('041_global_chat');
    await pool.query("INSERT INTO global_chat_mutes(account_id,muted_until) VALUES($1,now()+interval '10 min')",[author]);
    await migrate('058_chat_restrictions');
    await migrate('058_chat_restrictions');
    await pool.query("INSERT INTO global_chat_messages(account_id,body) VALUES($1,'test')",[author]);
    await pool.query("INSERT INTO global_chat_reports(reporter_account_id,message_id,reason) VALUES($1,1,'spam')",[reporter]);
    assert.equal((await reviewChatReport(pool,audit,issuer,1,{action:'remove',mute_minutes:60})).code,200);
    const list=await restrictions(pool,author);
    assert.equal(list.length,2);
    const request={...input,restriction_id:list.find(r=>r.reason==='spam').id};
    assert.equal(await appeal(pool,reporter,request),409);
    assert.deepEqual((await Promise.all([appeal(pool,author,request),appeal(pool,author,request)])).sort(),[201,409]);
    assert.equal((await pendingAppeals(pool,issuer)).length,0);
    assert.equal((await pendingAppeals(pool,reviewer)).length,1);
    for (const user of [issuer,author]) assert.equal(await decideAppeal(pool,audit,user,request),409);
    assert.equal(await decideAppeal(pool,audit,reviewer,request),200);
    assert.equal(await decideAppeal(pool,audit,reviewer,request),409);
    const active=(await restrictions(pool,author)).filter(r=>r.active);
    assert.equal(active.length,1);
    await pool.query('UPDATE chat_restrictions SET expires_at=now()');
    assert.equal(await appeal(pool,author,{...input,restriction_id:active[0].id}),409);
  } finally {
    try { await pool.query('DROP SCHEMA '+schema+' CASCADE'); } finally { await pool.end(); }
  }
});
