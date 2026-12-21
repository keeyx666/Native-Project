import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';

const server = fs.readFileSync(new URL('../src/server.js', import.meta.url), 'utf8');
const migration = fs.readFileSync(new URL('../migrations/038_all_rank_profiles.sql', import.meta.url), 'utf8');
const runner = fs.readFileSync(new URL('../src/migrate.js', import.meta.url), 'utf8');

test('All Rank profile uses a server-owned official 30-player roster independently of Online League', () => {
  const start = server.indexOf('async function saveAllRankProfile');
  const end = server.indexOf('async function onlineCatalogClubs', start);
  const handler = server.slice(start, end);
  assert.ok(start >= 0 && end > start);
  assert.match(handler, /competitive_player_baselines/);
  assert.match(handler, /WITH latest_catalog AS/);
  assert.match(handler, /catalog_version=\(SELECT catalog_version FROM latest_catalog\)/);
  assert.match(handler, /onlineCanonicalRoster/);
  assert.match(handler, /all_rank_profiles/);
  assert.match(migration, /account_id UUID PRIMARY KEY REFERENCES accounts\(id\)/);
  assert.match(migration, /jsonb_array_length\(roster_snapshot\)=30/);
  assert.match(runner, /038_all_rank_profiles\.sql/);
});

test('All Rank matchmaking requires its own profile, not Online League membership', () => {
  const start = server.indexOf('async function onlineQueueJoin');
  const end = server.indexOf('async function onlineQueuePoll', start);
  const handler = server.slice(start, end);
  assert.ok(start >= 0 && end > start);
  assert.match(handler, /FROM all_rank_profiles WHERE account_id=\$1/);
  assert.match(handler, /buildCanonicalOnlineMatchTeam/);
  assert.match(handler, /mode=input\.mode==='all_rank'\|\|!memberQ\.rowCount/);
  assert.match(handler, /q\.queue_mode=\$3/);
  assert.match(handler, /FROM all_rank_profiles/);
  assert.match(handler, /if \(mode === 'league'\)/);
  assert.match(handler, /Only league-mode queue matches may consume scheduled league fixtures/);
  assert.match(handler, /online_league_fixtures/);
  assert.match(handler, /MATCH_ENTRY_FEE_GM/);
  assert.match(handler, /debitGm/);
});

test('Ad-hoc All Rank result resolves club identity from All Rank profile records', () => {
  const start = server.indexOf('async function onlineMatchResult');
  const end = server.indexOf('function allRankLeaderboard', start);
  const handler = server.slice(start, end);
  assert.ok(start >= 0 && end > start);
  assert.match(handler, /m\.home_team\?\.club/);
  assert.match(handler, /m\.away_team\?\.club/);
  assert.doesNotMatch(handler, /FROM online_league_members/);
});


test('All Rank matchmaking accepts a selected reward tier without splitting queues by tier', () => {
  const start = server.indexOf('async function onlineQueueJoin');
  const end = server.indexOf('async function onlineQueuePoll', start);
  const handler = server.slice(start, end);
  assert.match(handler, /ALL_RANK_REWARD_TIERS_GM\.includes\(rewardTierGm\)/);
  assert.match(handler, /q\.queue_mode=\$3/);
  assert.doesNotMatch(handler, /q\.reward_tier_gm\s*=\$/);
  assert.match(handler, /home_reward_tier_gm,away_reward_tier_gm/);
  assert.match(handler, /reward_tier_gm\) VALUES\(\$1,\$2,\$3,\$4,\$5\)/);
  assert.match(server, /matchRewardsForScore\(score\[0\], score\[1\], Number\(m\.home_reward_tier_gm/);
});
