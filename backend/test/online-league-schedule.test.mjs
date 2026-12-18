import test from 'node:test';
import assert from 'node:assert/strict';
import { scheduleLeagueRound, buildRoundRobinFixtures } from '../src/online-league-management.mjs';

test('schedules 38 rounds over exactly 14 days', () => {
  const rows = Array.from({length:38}, (_,i) => scheduleLeagueRound(i+1));
  assert.equal(Math.max(...rows.map(x => x.day)), 13);
  assert.equal(rows.filter(x => x.day < 10).length, 30);
  assert.equal(rows.filter(x => x.day >= 10).length, 8);
  for (let day=0; day<10; day++) assert.equal(rows.filter(x => x.day===day).length, 3);
  for (let day=10; day<14; day++) assert.equal(rows.filter(x => x.day===day).length, 2);
});

test('round schedule rejects invalid round numbers', () => {
  assert.throws(() => scheduleLeagueRound(0), /between 1 and 38/);
  assert.throws(() => scheduleLeagueRound(39), /between 1 and 38/);
});

test('round robin still creates 38 rounds with 10 fixtures each', () => {
  const ids = Array.from({length:20}, (_,i) => String(i+1));
  const rounds = buildRoundRobinFixtures(ids);
  assert.equal(rounds.length,38);
  assert.ok(rounds.every(round => round.length===10));
});
