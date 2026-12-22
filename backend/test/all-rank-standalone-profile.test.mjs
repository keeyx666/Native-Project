import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';

const server = fs.readFileSync(new URL('../src/server.js', import.meta.url), 'utf8');
const migration = fs.readFileSync(new URL('../migrations/038_all_rank_profiles.sql', import.meta.url), 'utf8');
const stakeMigration = fs.readFileSync(new URL('../migrations/040_all_rank_stakes.sql', import.meta.url), 'utf8');
const pointsOnlyMigration = fs.readFileSync(new URL('../migrations/042_all_rank_points_only.sql', import.meta.url), 'utf8');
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
  assert.match(runner, /040_all_rank_stakes\.sql/);
  assert.match(runner, /042_all_rank_points_only\.sql/);
  assert.match(pointsOnlyMigration, /all_rank_points_only BOOLEAN NOT NULL DEFAULT FALSE/);
  assert.match(stakeMigration, /stake_gm BIGINT NOT NULL DEFAULT 10000000/);
  assert.match(stakeMigration, /all_rank_stake_settlement BOOLEAN NOT NULL DEFAULT FALSE/);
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
  assert.match(handler, /all_rank_points_only/);
  assert.match(handler, /if\(!scheduledFixture\.rowCount && mode === 'league'\)/);
  assert.doesNotMatch(handler, /ALL_RANK_STAKES_GM|stakeGm|invalid_stake/);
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


test('All Rank matchmaking is points-only and never debits GM', () => {
  const start = server.indexOf('async function onlineQueueJoin');
  const end = server.indexOf('async function onlineQueuePoll', start);
  const handler = server.slice(start, end);
  assert.match(handler, /all_rank_points_only/);
  assert.match(handler, /mode === 'all_rank'/);
  assert.doesNotMatch(handler, /ALL_RANK_STAKES_GM|stakeGm|invalid_stake|Taruhan All Rank/);
  assert.match(handler, /if\(!scheduledFixture\.rowCount && mode === 'league'\)/);
  const resultStart = server.indexOf('async function onlineMatchResult');
  const resultEnd = server.indexOf('function allRankLeaderboard', resultStart);
  const result = server.slice(resultStart, resultEnd);
  assert.match(result, /if \(!m\.all_rank_points_only\)/);
  assert.match(result, /if \(m\.all_rank_points_only\)/);
  assert.match(result, /points = side\.gf > side\.ga \? 3 : side\.gf === side\.ga \? 1 : 0/);
});
