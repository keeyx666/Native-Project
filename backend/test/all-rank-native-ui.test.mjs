import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';

const server=fs.readFileSync(new URL('../src/server.js',import.meta.url),'utf8');
const api=fs.readFileSync(new URL('../../app/src/main/java/com/keey/x/NativeOnlineApiClient.java',import.meta.url),'utf8');
const screens=fs.readFileSync(new URL('../../app/src/main/java/com/keey/x/GameScreens.java',import.meta.url),'utf8');

test('All Rank profile GET returns only the authenticated account official roster',()=>{
  assert.ok(server.includes("req.method === 'GET' && req.url === '/v1/online/all-rank/profile'"));
  assert.match(server,/async function getAllRankProfile\(req,res\)/);
  assert.match(server,/FROM all_rank_profiles WHERE account_id=\$1 LIMIT 1/);
  assert.match(server,/players:row\.roster_snapshot/);
});

test('Native API loads All Rank roster without sending GM stakes',()=>{
  assert.match(api,/allRankProfile\(String token\)/);
  assert.ok(api.includes('/v1/online/all-rank/profile'));
  const start = api.indexOf('public Match joinAllRank');
  const end = api.indexOf('public Match joinOfficial', start);
  const method = api.slice(start, end);
  assert.ok(method.includes('.put("mode","all_rank")'));
  assert.ok(!method.includes('stake_gm'));
  assert.ok(!method.includes('stakeGm'));
  assert.equal((api.match(/public Match joinAllRank\(/g) || []).length, 1);
});

test('Native All Rank UI keeps official 30-player roster separate and selects 11+13 for competitive points',()=>{
  assert.match(screens,/allRankPanel\(\)/);
  assert.match(screens,/saveAllRankProfile\(token/);
  assert.match(screens,/chooseAllRankStartingXi/);
  assert.match(screens,/chooseAllRankBench/);
  assert.doesNotMatch(screens,/chooseAllRankStake|PILIH TARUHAN ALL RANK|Taruhan dipotong/);
  assert.match(screens,/startAllRankQueue\(token,xi,bench,tactics\)/);
  assert.match(screens,/joinAllRank\(token,xi,bench,tactics,false\)/);
  assert.match(screens,/tidak ada taruhan atau pemotongan saldo GM/i);
});
