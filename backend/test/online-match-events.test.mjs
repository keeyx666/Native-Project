import test from 'node:test';
import assert from 'node:assert/strict';
import { normalizeMatchReport, statRows, RANK_SORTS } from '../src/online-match.mjs';

const match = {
  home_team: {
    club: 'Home', clubId: 1,
    xi: [{ k: 'keeper', n: 'Keeper', g: 'GK' }, { k: 'forward', n: 'Forward', g: 'FW' }],
    bench: [{ k: 'sub', n: 'Sub', g: 'MF' }],
    t: { subs: [{ m: 65, out: 'forward', in: { k: 'sub', n: 'Sub', g: 'MF' } }] }
  },
  away_team: {
    club: 'Away', clubId: 2,
    xi: [{ k: 'away-gk', n: 'Away keeper', g: 'GK' }],
    bench: [], t: { subs: [] }
  }
};

test('normalizes cards and goalkeeper saves against match rosters', () => {
  const report = normalizeMatchReport(match, {
    goals: [{ s: 0, p: 'sub', a: 'keeper', m: 70 }],
    cards: [{ s: 0, p: 'sub', type: 'yellow', m: 72 }],
    saves: [{ s: 0, p: 'keeper', m: 80 }]
  });
  assert.ok(report);
  const rows = new Map(statRows(match, report).map(row => [row.k, row]));
  assert.equal(rows.get('sub').yellow_cards, 1);
  assert.equal(rows.get('keeper').saves, 1);
  // Home scored and away did not, so the home keeper keeps a clean sheet.
  assert.equal(rows.get('keeper').clean_sheets, 1);
});

test('card for an unused bench player still yields numeric stat counters', () => {
  const m = { ...match, home_team: { ...match.home_team, t: { subs: [] } } };
  const report = normalizeMatchReport(m, { goals: [], cards: [{ s: 0, p: 'sub', type: 'yellow', m: 10 }] });
  assert.ok(report);
  const row = statRows(m, report).find(r => r.k === 'sub');
  for (const f of ['goals', 'assists', 'clean_sheets', 'yellow_cards', 'red_cards', 'saves']) {
    assert.ok(Number.isInteger(row[f]), `${f} must be an integer, got ${row[f]}`);
  }
  assert.equal(row.yellow_cards, 1);
});

test('rejects saves credited to a non-goalkeeper or unknown player', () => {
  assert.equal(normalizeMatchReport(match, { goals: [], saves: [{ s: 0, p: 'forward' }] }), null);
  assert.equal(normalizeMatchReport(match, { goals: [], cards: [{ s: 1, p: 'missing', type: 'red' }] }), null);
});

test('counts goalkeeper clean sheet only when opponent scores zero', () => {
  const report = normalizeMatchReport(match, { goals: [], cards: [], saves: [] });
  const rows = new Map(statRows(match, report).map(row => [row.k, row]));
  assert.equal(rows.get('keeper').clean_sheets, 1);
  assert.equal(rows.get('away-gk').clean_sheets, 1);
});


test('exposes safe leaderboard sorts for all verified player events', () => {
  for (const key of ['goals','assists','rating','appearances','clean_sheets','saves','yellow_cards','red_cards']) {
    assert.equal(typeof RANK_SORTS[key], 'string');
    assert.match(RANK_SORTS[key], /^[a-zA-Z0-9_(), /]+ (?:ASC|DESC)(?:, [a-zA-Z0-9_(), /]+ (?:ASC|DESC))*$/);
  }
});
