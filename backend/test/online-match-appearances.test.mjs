import test from 'node:test';
import assert from 'node:assert/strict';
import { statRows } from '../src/online-match.mjs';

test('appearance counts include starters and substitutes who entered, but not unused bench', () => {
  const match = {
    home_team: {
      club: 'Home', clubId: 1,
      xi: [{ k: 'gk', n: 'Keeper', g: 'GK' }, { k: 'p1', n: 'Starter', g: 'FW' }],
      bench: [{ k: 'unused', n: 'Unused', g: 'MF' }, { k: 'sub', n: 'Substitute', g: 'FW' }],
      t: { subs: [{ m: 60, out: 'p1', in: { k: 'sub', n: 'Substitute', g: 'FW' } }] }
    },
    away_team: {
      club: 'Away', clubId: 2,
      xi: [{ k: 'away1', n: 'Away player', g: 'FW' }],
      bench: [], t: { subs: [] }
    }
  };
  const rows = statRows(match, [{ s: 0, p: 'sub', a: null, m: 70 }]);
  const byKey = new Map(rows.map(row => [row.k, row]));
  assert.equal(byKey.get('gk').appearances, 1);
  assert.equal(byKey.get('p1').appearances, 1);
  assert.equal(byKey.get('sub').appearances, 1);
  assert.equal(byKey.has('unused'), false);
  assert.equal(byKey.get('sub').goals, 1);
});
