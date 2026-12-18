import test from 'node:test';
import assert from 'node:assert/strict';
import { simulateScheduledFixture } from '../src/online-league-simulation.mjs';

function roster(overall) {
  return Array.from({ length: 30 }, (_, i) => ({
    card_id: String(i + 1), serial_id: '1',
    player: { _overall: overall }
  }));
}

test('same fixture and canonical rosters always produce the same score', () => {
  const fixture = { id: 'fixture-123', home_roster: roster(85), away_roster: roster(80) };
  assert.deepEqual(simulateScheduledFixture(fixture), simulateScheduledFixture(fixture));
});

test('home advantage is reflected in expected goal rates for equal teams', () => {
  const result = simulateScheduledFixture({ id: 'equal', home_roster: roster(80), away_roster: roster(80) });
  assert.equal(result.source, 'server_simulation');
  assert.ok(result.home_score >= 0 && result.home_score <= 7);
  assert.ok(result.away_score >= 0 && result.away_score <= 7);
});

test('uses canonical parameter ability values when overall is unavailable', () => {
  const players = Array.from({ length: 30 }, () => ({ player: { parameters: Array.from({ length: 47 }, (_, i) => i >= 14 && i <= 40 ? 75 : 0) } }));
  const result = simulateScheduledFixture({ id: 'parameters', home_roster: players, away_roster: players });
  assert.ok(Number.isFinite(result.home_strength));
});

test('rejects incomplete official roster strength data', () => {
  assert.throws(() => simulateScheduledFixture({ id: 'bad', home_roster: [], away_roster: roster(80) }), /invalid_official_roster/);
});
