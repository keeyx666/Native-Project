import test from 'node:test';
import assert from 'node:assert/strict';
import { normalizeKeeyXPlayer, PLAYER_ATTRIBUTE_KEYS, PLAYER_SKILLS, isKeeyXSkill } from '../src/keeyx-player-model.mjs';

const valid = {
  player_id: 'kx-player-001',
  name: 'Sample Player',
  nationality: 'IDN',
  age: 24,
  height_cm: 178,
  preferred_foot: 'right',
  positions: ['CF', 'SS'],
  attributes: Object.fromEntries(PLAYER_ATTRIBUTE_KEYS.map(key => [key, 75])),
  skills: ['quick_release', 'clinical_touch', 'unknown_source_skill']
};

test('normalizes a semantic player record into KeeyX vocabulary', () => {
  const result = normalizeKeeyXPlayer(valid);
  assert.equal(result.ok, true);
  assert.equal(result.player.attributes.pace, 75);
  assert.deepEqual(result.player.skills, ['clinical_touch', 'quick_release']);
  assert.equal(result.player.statistics.appearances, 0);
});

test('clamps numeric ratings to KeeyX range', () => {
  const result = normalizeKeeyXPlayer({ ...valid, attributes: { ...valid.attributes, pace: 120 } });
  assert.equal(result.player.attributes.pace, 99);
});

test('rejects missing name, invalid age, and missing attributes', () => {
  assert.equal(normalizeKeeyXPlayer({ ...valid, name: '' }).reason, 'player_name_missing');
  assert.equal(normalizeKeeyXPlayer({ ...valid, age: 14 }).reason, 'player_age_invalid');
  assert.equal(normalizeKeeyXPlayer({ ...valid, attributes: {} }).reason, 'player_attribute_invalid');
});

test('only KeeyX skill identifiers are accepted', () => {
  assert.equal(isKeeyXSkill('quick_release'), true);
  assert.equal(isKeeyXSkill('acrobaticFinishing'), false);
  assert.ok(Object.keys(PLAYER_SKILLS).every(key => /^[a-z_]+$/.test(key)));
});
