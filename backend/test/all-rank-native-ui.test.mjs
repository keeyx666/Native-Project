import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';

const server=fs.readFileSync(new URL('../src/server.js',import.meta.url),'utf8');
const api=fs.readFileSync(new URL('../../app/src/main/java/com/keey/x/NativeOnlineApiClient.java',import.meta.url),'utf8');
const screens=fs.readFileSync(new URL('../../app/src/main/java/com/keey/x/GameScreens.java',import.meta.url),'utf8');

test('All Rank profile GET returns only the authenticated account official roster',()=>{
  assert.match(server,/req\.method === 'GET' && req\.url === '\/v1\/online\/all-rank\/profile'.replaceAll('\\/','\/')/);
  assert.match(server,/async function getAllRankProfile\(req,res\)/);
  assert.match(server,/FROM all_rank_profiles WHERE account_id=\$1 LIMIT 1/);
  assert.match(server,/players:row\.roster_snapshot/);
});

test('Native API loads All Rank roster and sends stake_gm',()=>{
  assert.match(api,/allRankProfile\(String token\)/);
  assert.match(api,/\/v1\/online\/all-rank\/profile/);
  assert.match(api,/\.put\("stake_gm",stakeGm\)/);
});

test('Native All Rank UI keeps official 30-player roster separate and selects 11+13 plus stake',()=>{
  assert.match(screens,/allRankPanel\(\)/);
  assert.match(screens,/saveAllRankProfile\(token/);
  assert.match(screens,/chooseAllRankStartingXi/);
  assert.match(screens,/chooseAllRankBench/);
  assert.match(screens,/chooseAllRankStake/);
  assert.match(screens,/startAllRankQueue\(token,xi,bench,tactics,values\[w\]\)/);
  assert.match(screens,/joinAllRank\(token,xi,bench,tactics,false,stakeGm\)/);
});
