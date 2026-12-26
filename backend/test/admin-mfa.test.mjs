import test from 'node:test';
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import {confirmedAdminMfa} from '../src/admin-mfa.mjs';

const enrolled = {totp_enabled:true,totp_secret_enc:'fixture'};

test('missing enrollment, secret or header never authorizes an admin action', async () => {
  for (const security of [null, {}, {...enrolled,totp_enabled:false}, {totp_enabled:true}])
    assert.equal(await confirmedAdminMfa(security,'fixture',()=>true),false);
  assert.equal(await confirmedAdminMfa(enrolled,undefined,()=>true),false);
});

test('waits for verification and requires an explicit boolean approval', async () => {
  for (const result of [false, undefined, null, 'true', 1, {}, true]) {
    let complete;
    const pending = new Promise(resolve=>{complete=resolve;});
    const outcome = confirmedAdminMfa(enrolled,'input',()=>pending);
    complete(result);
    assert.equal(await outcome, result===true);
  }
  assert.equal(await confirmedAdminMfa(enrolled,'input',()=>true),true);
});

test('verifier errors fail closed', async () => {
  for (const verify of [()=>{throw Error('unavailable');},async()=>{throw Error('unavailable');}])
    assert.equal(await confirmedAdminMfa(enrolled,'input',verify),false);
});

test('admin middleware awaits the factor check before recording access', async () => {
  const source=await readFile(new URL('../src/server.js',import.meta.url),'utf8');
  const guard=source.slice(source.indexOf('async function requireAdmin('),source.indexOf("'admin.access_granted'"));
  assert.match(guard,/if \(!allowMfaSetup && \(await confirmedAdminMfa\([\s\S]*?\)\) !== true\)[\s\S]*?admin_mfa_required[\s\S]*?return null/);
});
