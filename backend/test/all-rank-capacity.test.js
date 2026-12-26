import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';

const root = new URL('../../', import.meta.url);
const server = await readFile(new URL('backend/src/server.js', root), 'utf8');
const migrations = await readFile(new URL('backend/src/migrate.js', root), 'utf8');
const coveringMigration = await readFile(new URL('backend/migrations/049_all_rank_covering_order.sql', root), 'utf8');
const rankKeyMigration = await readFile(new URL('backend/migrations/050_all_rank_lexicographic_rank_key.sql', root), 'utf8');

const start = server.indexOf('async function allRankLeaderboard');
const end = server.indexOf('async function onlineRankSeasons', start);
const handler = server.slice(start, end);

test('All Rank top-100 window is applied only after ordered LIMIT 100', () => {
  const limit = handler.indexOf('LIMIT 100');
  const closeSubquery = handler.indexOf(') ranked', limit);
  const window = handler.indexOf('ROW_NUMBER() OVER');
  assert.ok(window >= 0);
  assert.ok(limit >= 0 && closeSubquery > limit);
  assert.ok(window < limit);
  assert.match(handler, /ORDER BY s\.points DESC,\(s\.goals_for-s\.goals_against\) DESC/);
  assert.match(handler, /s\.club_name ASC,s\.account_id ASC/);
  const monthValidation = handler.split('\n').find(line => line.includes('invalid_month'));
  assert.ok(monthValidation.includes(String.raw`\d{4}`));
  assert.equal((monthValidation.match(/\\/g) || []).length, 1);
});

test('All Rank endpoint performs one DB round-trip and preserves response contract', () => {
  assert.equal((handler.match(/pool\.query\(/g) || []).length, 1);
  assert.match(handler, /period_start/);
  assert.match(handler, /next_reset_at/);
  assert.match(handler, /'is_me',t\.account_id=\$2/);
  assert.match(handler, /'rank',m\.rank/);
  assert.match(handler, /leaderboard:row\.leaderboard \|\| \[\]/);
  assert.match(handler, /me:row\.me \|\| null/);
  assert.doesNotMatch(handler, /const periodQ/);
  assert.doesNotMatch(handler, /const resetQ/);
});

test('current-account rank uses an indexable lexicographic range, not a wide OR predicate', () => {
  assert.match(handler, /ROW\(-ahead\.points,ahead\.goals_against-ahead\.goals_for,-ahead\.goals_for,-ahead\.won,ahead\.club_name,ahead\.account_id\)/);
  assert.match(handler, /< ROW\(-me\.points,me\.goals_against-me\.goals_for,-me\.goals_for,-me\.won,me\.club_name,me\.account_id\)/);
  assert.match(handler, /SELECT COUNT\(\*\) FROM all_rank_monthly_standings ahead/);
  assert.doesNotMatch(handler, /ahead\.points > me\.points/);
  assert.doesNotMatch(handler, /ahead\.club_name < me\.club_name/);
  assert.doesNotMatch(handler, /ahead\.account_id < me\.account_id/);
});

test('covering top-100 and lexicographic current-rank indexes are both registered', () => {
  assert.ok(coveringMigration.includes('(goals_for-goals_against) DESC'));
  assert.ok(rankKeyMigration.includes('all_rank_monthly_standings_rank_key_idx'));
  assert.ok(rankKeyMigration.includes('((goals_against-goals_for))'));
  assert.ok(migrations.includes('049_all_rank_covering_order.sql'));
  assert.ok(migrations.includes('050_all_rank_lexicographic_rank_key.sql'));
});
