import test from 'node:test';
import assert from 'node:assert/strict';
import { ageRosterForNextSeason } from '../src/online-player-aging.mjs';

function rosterAt(age) {
  const parameters = Array(50).fill(70);
  parameters[46] = age;
  return [{ card_id: 'player-1', serial_id: '1', player: { name: 'Test Player', parameters } }];
}

test('advances player age by one year below age 30 without reducing abilities', () => {
  const before = rosterAt(22);
  const after = ageRosterForNextSeason(before);
  assert.equal(after[0].player.parameters[46], 23);
  assert.equal(after[0].player.parameters[14], 70);
  assert.equal(before[0].player.parameters[46], 22);
});

test('reduces ability values by one at age 30-32', () => {
  const after = ageRosterForNextSeason(rosterAt(30));
  assert.equal(after[0].player.parameters[46], 31);
  assert.equal(after[0].player.parameters[14], 69);
  assert.equal(after[0].player.parameters[40], 69);
});

test('reduces ability values by two at age 33-35', () => {
  const after = ageRosterForNextSeason(rosterAt(33));
  assert.equal(after[0].player.parameters[14], 68);
});

test('reduces ability values by three from age 36 and clamps at one', () => {
  const before = rosterAt(36);
  before[0].player.parameters[14] = 2;
  const after = ageRosterForNextSeason(before);
  assert.equal(after[0].player.parameters[46], 37);
  assert.equal(after[0].player.parameters[14], 0);
});

test('preserves zero-valued abilities and overall', () => {
  const before = rosterAt(36);
  before[0].player.parameters[14] = 0;
  before[0].player._overall = 0;
  const after = ageRosterForNextSeason(before);
  assert.equal(after[0].player.parameters[14], 0);
  assert.equal(after[0].player._overall, 0);
});

test('rejects a player whose age field is missing', () => {
  const before = rosterAt(25);
  before[0].player.parameters[46] = null;
  assert.throws(() => ageRosterForNextSeason(before), /age missing or invalid/);
});
