import test from 'node:test';
import assert from 'node:assert/strict';
import { regenerationIntervalForCycle, isPlayerRegenerationDue, selectRegenerationNames, PLAYER_REGENERATION_RULES } from '../src/online-player-regeneration.mjs';

test('regeneration interval is stable and always five or six seasons', () => {
  for (let cycle = 1; cycle <= 100; cycle++) {
    const interval = regenerationIntervalForCycle(cycle);
    assert.ok(interval === 5 || interval === 6);
    assert.equal(interval, regenerationIntervalForCycle(cycle));
  }
});

test('regeneration does not run before its full interval', () => {
  const interval = regenerationIntervalForCycle(1);
  assert.equal(isPlayerRegenerationDue(10, 10 - interval + 1, 1), false);
  assert.equal(isPlayerRegenerationDue(10, 10 - interval, 1), true);
});

test('first regeneration waits for the first five- or six-season interval', () => {\n  const interval = regenerationIntervalForCycle(1);\n  assert.equal(isPlayerRegenerationDue(interval - 1, null, 1), false);\n  assert.equal(isPlayerRegenerationDue(interval, null, 1), true);\n});

test('invalid season inputs do not trigger regeneration', () => {
  assert.equal(isPlayerRegenerationDue(5, 5, 1), false);
  assert.equal(isPlayerRegenerationDue(5, 6, 1), false);
  assert.throws(() => regenerationIntervalForCycle(0), /positive integer/);
});

test('selection is deterministic, unique, and excludes names already used', () => {
  const candidates = [{name:'Kaká',category:'legend'},{name:'Carles Puyol',category:'legend'},{name:'Luka Modrić',category:'active'},{name:'KAKÁ',category:'legend'},{name:''}];
  const options = {cycleNo:2,limit:2,usedNames:['Kaká']};
  const first = selectRegenerationNames(candidates, options);
  assert.deepEqual(first, selectRegenerationNames(candidates, options));
  assert.equal(first.length, 2);
  assert.ok(first.every(x => x.name.toLocaleLowerCase('en') !== 'kaká'));
});

test('rules include active players and legends with fresh IDs and archive retention', () => {
  assert.equal(PLAYER_REGENERATION_RULES.includeActivePlayers, true);
  assert.equal(PLAYER_REGENERATION_RULES.includeLegends, true);
  assert.equal(PLAYER_REGENERATION_RULES.sameDisplayNameAllowed, true);
  assert.equal(PLAYER_REGENERATION_RULES.playerIdMustBeNew, true);
  assert.equal(PLAYER_REGENERATION_RULES.retiredPlayerRemainsArchived, true);
});
