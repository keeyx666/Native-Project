import test from 'node:test';
import assert from 'node:assert/strict';
import { gzipSync } from 'node:zlib';
import { inspectXsaveBytes } from '../src/xsave-server-parser.mjs';

function fixture(source = {
  format: '73ml-save', schema: 6, tables: { squads: { cols: ['id'], rows: [[1]] } },
}) {
  const envelope = {
    format: 'keeyx-career-save', schema: 1, name: 'Test Career',
    career: { club: 101, sourceSave: source },
  };
  return gzipSync(Buffer.from(JSON.stringify(envelope)));
}

test('inspects valid password-free .Xsave and table structure', () => {
  const result = inspectXsaveBytes(fixture());
  assert.equal(result.validContainer, true);
  assert.equal(result.passwordProtected, false);
  assert.equal(result.competitiveEligible, false);
  assert.equal(result.tableCount, 1);
  assert.equal(result.totalRows, 1);
});

test('rejects raw legacy payload even when compressed', () => {
  const legacy = gzipSync(Buffer.from(JSON.stringify({
    format: '73ml-save', schema: 6, tables: { squads: { cols: ['id'], rows: [[1]] } },
  })));
  assert.throws(() => inspectXsaveBytes(legacy), /envelope_invalid/);
});

test('rejects non-gzip and malformed envelopes', () => {
  assert.throws(() => inspectXsaveBytes(Buffer.from('KXSV2 old encrypted')), /passwordless_gzip/);
  assert.throws(() => inspectXsaveBytes(gzipSync(Buffer.from('{bad json'))), /json_invalid/);
  assert.throws(() => inspectXsaveBytes(fixture({ format: 'other', schema: 1, tables: {} })), /source_save_invalid/);
});

test('rejects malformed table rows', () => {
  assert.throws(() => inspectXsaveBytes(fixture({
    format: '73ml-save', schema: 6, tables: { x: { cols: ['a'], rows: [[]] } },
  })), /row_shape_invalid/);
});

test('rejects undersized and oversized input', () => {
  assert.throws(() => inspectXsaveBytes(Buffer.alloc(0)), /size_invalid/);
  assert.throws(() => inspectXsaveBytes(Buffer.alloc(80 * 1024 * 1024)), /size_invalid/);
});
