import test from 'node:test';
import assert from 'node:assert/strict';
import { toKeeyXCatalogRecord } from '../src/keeyx-catalog-mapper.mjs';
import { PLAYER_ATTRIBUTE_KEYS } from '../src/keeyx-player-model.mjs';

const player = {
  player_id: 'kx-100',
  name: 'Test Player',
  age: 22,
  nationality: 'IDN',
  positions: ['CF'],
  attributes: Object.fromEntries(PLAYER_ATTRIBUTE_KEYS.map(key => [key, 70])),
  skills: ['quick_release']
};
const record = { card_id: 'card-100', serial_id: '100', player };

test('maps approved semantic player record to KeeyX catalogue row', () => {
  const result = toKeeyXCatalogRecord(record, { source: 'licensed_feed', sourceRef: 'provider:100' });
  assert.equal(result.ok, true);
  assert.equal(result.catalog_record.player_data.name, 'Test Player');
  assert.equal(result.catalog_record.player_data.skills[0], 'quick_release');
});

test('rejects unapproved sources and invalid identities', () => {
  assert.equal(toKeeyXCatalogRecord(record, { source: 'pesdb_scrape', sourceRef: 'x' }).reason, 'catalog_source_not_approved');
  assert.equal(toKeeyXCatalogRecord({ ...record, serial_id: '../1' }, { source: 'approved_import', sourceRef: 'x' }).reason, 'catalog_identity_invalid');
});

test('requires a source reference and complete normalized attributes', () => {
  assert.equal(toKeeyXCatalogRecord(record, { source: 'approved_import' }).reason, 'catalog_source_ref_missing');
  assert.equal(toKeeyXCatalogRecord({ ...record, player: { ...player, attributes: {} } }, { source: 'approved_import', sourceRef: 'x' }).reason, 'player_attribute_invalid');
});
