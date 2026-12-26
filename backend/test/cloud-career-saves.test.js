import test from 'node:test';
import { readFileSync } from 'node:fs';
import assert from 'node:assert/strict';
import { gzipSync, gunzipSync as gunzipForTest } from 'node:zlib';
import { generateKeyPairSync } from 'node:crypto';
import { signXsaveEnvelope, canonicalJson } from '../src/xsave-signature.mjs';
import { inspectCloudSave, validCloudSaveSlot, cloudSaveRevisionMatches, equalCloudSaveDigest, cloudSaveRevisionPage } from '../src/cloud-career-saves.mjs';

const { privateKey: signingPrivateKey, publicKey: signingPublicKey } = generateKeyPairSync('ed25519');
const signingKeys = { 'keeyx-ed25519-v1': signingPublicKey };
function signedPacked() {
  const root = { format: 'keeyx-career-save', schema: 1, career: { sourceSave: { format: '73ml-save', schema: 6, tables: { squads: { cols: ['id'], rows: [[1]] } } } } };
  return gzipSync(Buffer.from(JSON.stringify(signXsaveEnvelope(root, { privateKey: signingPrivateKey, keyId: 'keeyx-ed25519-v1' }))));
}

function packed(source = { format: '73ml-save', schema: 6, tables: { squads: { cols: ['id'], rows: [[1]] } } }) {
  return gzipSync(Buffer.from(JSON.stringify({ format: 'keeyx-career-save', schema: 1, career: { sourceSave: source } })));
}

test('canonical JSON uses Android-compatible ECMAScript number boundaries', () => {
  assert.equal(canonicalJson({
    negativeZero: -0,
    smallestDecimal: 1e-6,
    smallExponent: 1e-7,
    largeDecimal: 1e20,
    largeExponent: 1e21,
  }), '{"largeDecimal":100000000000000000000,"largeExponent":1e+21,"negativeZero":0,"smallExponent":1e-7,"smallestDecimal":0.000001}');
});

test('rejects unsafe integer tokens in compressed .Xsave before JSON.parse', () => {
  const raw = readFileSync(new URL('../../test-fixtures/xsave/numeric-unsafe.json', import.meta.url), 'utf8');
  assert.throws(() => inspectCloudSave(gzipSync(Buffer.from(raw))), /xsave_json_integer_unsafe/);
});

test('accepts a valid password-free .Xsave and computes its exact digest', () => {
  const bytes = packed();
  const result = inspectCloudSave(bytes);
  assert.equal(result.bytes, bytes.length);
  assert.match(result.sha256, /^[0-9a-f]{64}$/);
  assert.equal(result.schema, 6);
});

test('rejects encrypted, malformed, and invalid table payloads', () => {
  assert.throws(() => inspectCloudSave(Buffer.from('KXSV2 encrypted')), /unencrypted_gzip/);
  assert.throws(() => inspectCloudSave(gzipSync(Buffer.from('{bad json'))), /json_invalid/);
  assert.throws(() => inspectCloudSave(packed({ format: '73ml-save', schema: 1, tables: { x: { cols: ['a'], rows: [[]] } } })), /row_shape_invalid/);
});

test('rejects legacy 73ml-save payload even when gzip-compressed', () => {
  const legacy = gzipSync(Buffer.from(JSON.stringify({
    format: '73ml-save', schema: 6, tables: { squads: { cols: ['id'], rows: [[1]] } },
  })));
  assert.throws(() => inspectCloudSave(legacy), /envelope_invalid/);
});

test('rejects envelope with unsupported schema', () => {
  const invalid = gzipSync(Buffer.from(JSON.stringify({
    format: 'keeyx-career-save', schema: 2,
    career: { sourceSave: { format: '73ml-save', schema: 6, tables: { squads: { cols: ['id'], rows: [[1]] } } } },
  })));
  assert.throws(() => inspectCloudSave(invalid), /signature_invalid/);
});

test('validates slot identifiers and rejects path-like values', () => {
  assert.equal(validCloudSaveSlot('career_1'), true);
  assert.equal(validCloudSaveSlot('../career'), false);
  assert.equal(validCloudSaveSlot(''), false);
});

test('revision compare-and-swap prevents silent overwrites', () => {
  assert.equal(cloudSaveRevisionMatches(0, 0), true);
  assert.equal(cloudSaveRevisionMatches(2, 2), true);
  assert.equal(cloudSaveRevisionMatches(1, 2), false);
  assert.equal(cloudSaveRevisionMatches(-1, 0), false);
});

test('digest comparison validates shape and compares exact digests', () => {
  const digest = 'a'.repeat(64);
  assert.equal(equalCloudSaveDigest(digest, digest), true);
  assert.equal(equalCloudSaveDigest(digest, 'b'.repeat(64)), false);
  assert.equal(equalCloudSaveDigest('bad', digest), false);
});

test('revision pagination only advertises another page when a 51st row exists', () => {
  const rows = count => Array.from({ length: count }, (_, i) => ({ revision: count - i }));
  const empty = cloudSaveRevisionPage(rows(0));
  assert.deepEqual(empty.rows, []);
  assert.equal(empty.hasMore, false);
  assert.equal(empty.nextBeforeRevision, null);

  const exact = cloudSaveRevisionPage(rows(50));
  assert.equal(exact.rows.length, 50);
  assert.equal(exact.hasMore, false);
  assert.equal(exact.nextBeforeRevision, null);

  const more = cloudSaveRevisionPage(rows(51));
  assert.equal(more.rows.length, 50);
  assert.equal(more.rows[0].revision, 51);
  assert.equal(more.rows[49].revision, 2);
  assert.equal(more.hasMore, true);
  assert.equal(more.nextBeforeRevision, 2);
});

test('cloud accepts only correctly signed schema-2 Xsave when signature is required', () => {
  const bytes = signedPacked();
  const inspected = inspectCloudSave(bytes, { requireSignature: true, publicKeys: signingKeys });
  assert.equal(inspected.schema, 6);
});

test('cloud rejects unsigned, altered, and wrong-key schema-2 Xsave', () => {
  assert.throws(() => inspectCloudSave(packed(), { requireSignature: true, publicKeys: signingKeys }), /signature_invalid/);
  const signed = JSON.parse(requireGzip(signedPacked()));
  signed.career.sourceSave.tables.squads.rows[0][0] = 99;
  const changed = gzipSync(Buffer.from(JSON.stringify(signed)));
  assert.throws(() => inspectCloudSave(changed, { requireSignature: true, publicKeys: signingKeys }), /signature_invalid/);
});

function requireGzip(bytes) {
  // Kept local to the test so the inspected object is the exact signed envelope.
  return gunzipForTest(bytes);
}

const serverSource = readFileSync(new URL('../src/server.js', import.meta.url), 'utf8');

const cloudSaveHeadsMigration = readFileSync(
  new URL('../migrations/051_cloud_career_save_heads.sql', import.meta.url), 'utf8'
);
const cloudSaveHeadSyncMigration = readFileSync(
  new URL('../migrations/052_cloud_career_save_head_sync.sql', import.meta.url), 'utf8'
);
const cloudSaveHeadNoopGuardMigration = readFileSync(
  new URL('../migrations/053_cloud_career_save_head_noop_guard.sql', import.meta.url), 'utf8'
);
const migrationRunnerSource = readFileSync(new URL('../src/migrate.js', import.meta.url), 'utf8');

test('cloud-save uploads use a locked atomic head compare-and-swap plus history insert', () => {
  const start = serverSource.indexOf('async function putCloudCareerSave(');
  const end = serverSource.indexOf('async function rawBodyLimit(', start);
  assert.ok(start >= 0 && end > start, 'cloud-save upload handler must remain present');
  const handler = serverSource.slice(start, end);

  assert.ok(handler.includes('slot_lock AS MATERIALIZED'));
  assert.ok(handler.includes('pg_advisory_xact_lock(hashtextextended($1,0))'));
  assert.ok(handler.includes('FROM slot_lock'));
  assert.ok(handler.includes('advanced AS ('));
  assert.ok(handler.includes('INSERT INTO cloud_career_save_heads'));
  assert.ok(handler.includes('WHERE $4=0 OR EXISTS'));
  assert.ok(handler.includes('current_head.account_id=$2 AND current_head.slot_id=$3::varchar(48)'));
  assert.ok(handler.includes('WHERE cloud_career_save_heads.revision=$4'));
  assert.ok(handler.includes('INSERT INTO cloud_career_saves'));
  assert.ok(handler.includes('FROM advanced'));
  assert.ok(handler.includes('cloud_save_revision_conflict'));
  assert.ok(!handler.includes('pg_advisory_unlock('));
  assert.ok(!handler.includes('SELECT COALESCE(MAX(revision)'));
});

test('cloud-save revision head migration backfills the latest revision for every existing slot', () => {
  assert.match(cloudSaveHeadsMigration, /CREATE TABLE IF NOT EXISTS cloud_career_save_heads/);
  assert.match(cloudSaveHeadsMigration, /PRIMARY KEY \(account_id, slot_id\)/);
  assert.match(cloudSaveHeadsMigration, /SELECT account_id, slot_id, MAX\(revision\)/);
  assert.match(cloudSaveHeadsMigration, /ON CONFLICT \(account_id, slot_id\) DO UPDATE/);
});

test('cloud-save head trigger keeps legacy inserts synchronized with revision heads', () => {
  assert.match(cloudSaveHeadSyncMigration, /CREATE OR REPLACE FUNCTION sync_cloud_career_save_head/);
  assert.match(cloudSaveHeadSyncMigration, /AFTER INSERT ON cloud_career_saves/);
  assert.match(cloudSaveHeadSyncMigration, /GREATEST\(cloud_career_save_heads.revision, EXCLUDED.revision\)/);
  assert.match(cloudSaveHeadSyncMigration, /SELECT account_id, slot_id, MAX\(revision\)/);
  assert.doesNotMatch(cloudSaveHeadSyncMigration, /WHERE cloud_career_save_heads\.revision < EXCLUDED\.revision/);
});

test('cloud-save head no-op guard is a forward-only migration after the already applied trigger migration', () => {
  assert.match(migrationRunnerSource, /"052_cloud_career_save_head_sync\.sql",\s*"053_cloud_career_save_head_noop_guard\.sql"/);
  assert.match(cloudSaveHeadNoopGuardMigration, /CREATE OR REPLACE FUNCTION sync_cloud_career_save_head/);
  assert.match(cloudSaveHeadNoopGuardMigration, /WHERE cloud_career_save_heads\.revision < EXCLUDED\.revision/);
});
