import test from 'node:test';
import assert from 'node:assert/strict';
import { extractStablePlayerRoster } from '../src/xsave-player-roster.mjs';

function source(rows = [['card-a', 1, JSON.stringify({ name: 'A', _overall: 70 })], ['card-b', 2, JSON.stringify({ name: 'B', _overall: 80 })]], cols = ['card', 'serial', 'json']) {
  return { format: '73ml-save', schema: 6, tables: { gameplayers: { cols, rows } } };
}

test('extracts stable card identities and sorts independently of row order', () => {
  const a = extractStablePlayerRoster(source());
  const b = extractStablePlayerRoster(source([['card-b', 2, JSON.stringify({ name: 'Changed', _overall: 99 })], ['card-a', 1, JSON.stringify({ name: 'A', _overall: 70 })]]));
  assert.equal(a.verified, true);
  assert.equal(a.identityCount, 2);
  assert.equal(a.identityDigest, b.identityDigest);
  assert.equal(a.officialCatalogVerified, false);
});

test('does not treat mutable career fields as identity', () => {
  const first = source([['card-a', 1, JSON.stringify({ name: 'Original', _overall: 65, uniform_number: 7 })]]);
  const progressed = source([['card-a', 1, JSON.stringify({ name: 'Renamed', _overall: 91, uniform_number: 10, club: 500 })]]);
  assert.equal(extractStablePlayerRoster(first).identityDigest, extractStablePlayerRoster(progressed).identityDigest);
});

test('fails closed for missing table or unknown identity columns', () => {
  assert.equal(extractStablePlayerRoster({ format: '73ml-save', tables: {} }).reason, 'gameplayers_table_unavailable');
  assert.equal(extractStablePlayerRoster(source([], ['id', 'json'])).reason, 'gameplayers_identity_columns_unknown');
});

test('rejects duplicate or malformed player identities', () => {
  assert.equal(extractStablePlayerRoster(source([['same', 1, '{}'], ['same', 1, '{}']])).reason, 'duplicate_player_identity');
  assert.equal(extractStablePlayerRoster(source([['bad id', 1, '{}']])).reason, 'player_identity_invalid');
  assert.equal(extractStablePlayerRoster(source([['card-a', 1, '{bad']])).reason, 'player_json_invalid');
});

test('accepts the real save layout: id, serial, json, source, acquired_at', () => {
  const r = extractStablePlayerRoster(source([[105760348479465, 1500000269, '{}', 'x', 0]], ['id', 'serial', 'json', 'source', 'acquired_at']));
  assert.equal(r.verified, true);
  assert.deepEqual([...r.identities], ['105760348479465:1500000269']);
});
