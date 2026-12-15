import test from 'node:test';
import assert from 'node:assert/strict';
import { evaluatePlayerIdentityCatalog } from '../src/player-identity-catalog.mjs';

const official = [{ catalog_version: '2026.1', card_id: 'card-a', serial_id: '10', active: true }];

test('accepts an identity present in trusted official catalog', () => {
  const r = evaluatePlayerIdentityCatalog({ identities: ['card-a:10'], catalogVersion: '2026.1', catalogRows: official });
  assert.equal(r.verified, true);
  assert.equal(r.officialCount, 1);
});
test('accepts career-generated identity only with server lineage', () => {
  const r = evaluatePlayerIdentityCatalog({ identities: ['newgen-x:22'], catalogVersion: '2026.1', catalogRows: official, lineageRows: [{ card_id: 'newgen-x', serial_id: '22', origin: 'newgen' }] });
  assert.equal(r.verified, true);
  assert.equal(r.careerGeneratedCount, 1);
});
test('rejects unknown identities without lineage', () => {
  const r = evaluatePlayerIdentityCatalog({ identities: ['newgen-x:22'], catalogVersion: '2026.1', catalogRows: official });
  assert.equal(r.reason, 'unknown_player_identity');
});
test('rejects inactive and wrong-version catalog rows', () => {
  const rows = [{ ...official[0], active: false }, { ...official[0], catalog_version: 'old' }];
  const r = evaluatePlayerIdentityCatalog({ identities: ['card-a:10'], catalogVersion: '2026.1', catalogRows: rows });
  assert.equal(r.reason, 'unknown_player_identity');
});
test('fails closed on missing catalog and malformed/duplicate identities', () => {
  assert.equal(evaluatePlayerIdentityCatalog({ identities: ['card-a:10'], catalogVersion: '2026.1' }).reason, 'catalog_unavailable');
  assert.equal(evaluatePlayerIdentityCatalog({ identities: ['bad id:10'], catalogVersion: '2026.1', catalogRows: official }).reason, 'identity_roster_invalid');
  assert.equal(evaluatePlayerIdentityCatalog({ identities: ['card-a:10', 'card-a:10'], catalogVersion: '2026.1', catalogRows: official }).reason, 'identity_roster_invalid');
});
