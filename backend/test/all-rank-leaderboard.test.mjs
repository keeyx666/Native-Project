import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';

const server = fs.readFileSync(new URL('../src/server.js', import.meta.url), 'utf8');
const migration = fs.readFileSync(new URL('../migrations/037_all_rank_monthly_leaderboard.sql', import.meta.url), 'utf8');
const runner = fs.readFileSync(new URL('../src/migrate.js', import.meta.url), 'utf8');
const api = fs.readFileSync(new URL('../../app/src/main/java/com/keey/x/NativeOnlineApiClient.java', import.meta.url), 'utf8');

test('All Rank leaderboard is global and uses monthly WIB periods', () => {
  assert.match(server, /date_trunc\('month',now\(\) AT TIME ZONE 'Asia\/Jakarta'\)/);
  assert.match(server, /points_policy:\{win:3,draw:1,loss:0\}/);
  assert.match(server, /async function allRankLeaderboard/);
  assert.match(server, /\/v1\/online\/all-rank/);
  assert.match(server, /period_start,account_id/);
  assert.match(migration, /PRIMARY KEY\(period_start,account_id\)/);
  assert.match(runner, /037_all_rank_monthly_leaderboard\.sql/);
  assert.match(api, /allRankLeaderboard\(String token, String month\)/);
});

test('Only verified ad-hoc matchmaking results enter All Rank, not scheduled league fixtures', () => {
  const start = server.indexOf('async function onlineMatchResult');
  const end = server.indexOf('async function allRankLeaderboard');
  const handler = server.slice(start, end);
  assert.match(handler, /if \(!fixtureQ\.rowCount\) \{/);
  assert.match(handler, /INSERT INTO all_rank_monthly_matches/);
  assert.match(handler, /ON CONFLICT\(match_id\) DO NOTHING/);
  assert.match(handler, /side\.gf > side\.ga \? 3 : side\.gf === side\.ga \? 1 : 0/);
  assert.match(handler, /if \(fixtureQ\.rowCount\) \{/);
});

test('All Rank monthly history is retained and sorted by points then goal difference', () => {
  assert.match(migration, /CREATE TABLE IF NOT EXISTS all_rank_monthly_standings/);
  assert.match(migration, /CREATE TABLE IF NOT EXISTS all_rank_monthly_matches/);
  assert.match(server, /ORDER BY points DESC,\(goals_for-goals_against\) DESC/);
  assert.match(server, /next_reset_at/);
});
