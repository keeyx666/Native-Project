import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';

const root = new URL('../../', import.meta.url);
const server = await readFile(new URL('backend/src/server.js', root), 'utf8');
const migrations = await readFile(new URL('backend/src/migrate.js', root), 'utf8');
const migration = await readFile(new URL('backend/migrations/049_all_rank_covering_order.sql', root), 'utf8');

test('All Rank top-100 window is applied only after ordered LIMIT 100', () => {
  const start = server.indexOf('async function allRankLeaderboard');
  const end = server.indexOf('async function onlineRankSeasons', start);
  const handler = server.slice(start, end);
  const limit = handler.indexOf('LIMIT 100');
  const closeSubquery = handler.indexOf(') ranked', limit);
  const window = handler.indexOf('ROW_NUMBER() OVER');
  assert.ok(window >= 0);
  assert.ok(limit >= 0 && closeSubquery > limit);
  assert.ok(window < limit);
  const monthValidation = handler.split('\n').find(line => line.includes('invalid_month'));
  assert.ok(monthValidation.includes(String.raw`\d{4}`));
  assert.equal((monthValidation.match(/\\/g) || []).length, 1);
  assert.match(handler, /ORDER BY points DESC,\(goals_for-goals_against\) DESC,goals_for DESC,won DESC,club_name ASC,account_id ASC/);
});

test('All Rank own-rank query counts only rows ordered ahead of the account', () => {
  const start = server.indexOf('async function allRankLeaderboard');
  const end = server.indexOf('async function onlineRankSeasons', start);
  const handler = server.slice(start, end);
  const mineStart = handler.indexOf('const mine =');
  const resetStart = handler.indexOf('const resetQ', mineStart);
  const mine = handler.slice(mineStart, resetStart);
  assert.match(mine, /SELECT COUNT\(\*\) FROM all_rank_monthly_standings ahead/);
  assert.match(mine, /ahead\.points > me\.points/);
  assert.match(mine, /ahead\.club_name < me\.club_name/);
  assert.match(mine, /ahead\.account_id < me\.account_id/);
  assert.doesNotMatch(mine, /ROW_NUMBER\(\) OVER/);
});

test('Covering All Rank order index is registered as migration 049', () => {
  assert.match(migration, /period_start,[\s\S]*points DESC,[\s\S]*\\(goals_for-goals_against\\) DESC,[\s\S]*account_id ASC/);
  assert.match(migrations, /"049_all_rank_covering_order\\.sql"/);
});
