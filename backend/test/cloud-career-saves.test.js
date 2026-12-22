import test from 'node:test';
import assert from 'node:assert/strict';
import { gzipSync } from 'node:zlib';
import { inspectCloudSave, validCloudSaveSlot, cloudSaveRevisionMatches, equalCloudSaveDigest, cloudSaveRevisionPage } from '../src/cloud-career-saves.mjs';

function packed(source = { format: '73ml-save', schema: 6, tables: { squads: { cols: ['id'], rows: [[1]] } } }) {
  return gzipSync(Buffer.from(JSON.stringify({ format: 'keeyx-career-save', schema: 1, career: { sourceSave: source } })));
}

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
  assert.throws(() => inspectCloudSave(invalid), /envelope_invalid/);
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
