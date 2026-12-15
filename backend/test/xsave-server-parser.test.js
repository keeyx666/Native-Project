import test from 'node:test';
import assert from 'node:assert/strict';
import { randomBytes, pbkdf2Sync, createCipheriv } from 'node:crypto';
import { gzipSync } from 'node:zlib';
import { decryptXsaveBytes, inspectEncryptedXsave } from '../src/xsave-server-parser.mjs';

function fixture(password = 'test-password-123', source = {
  format: '73ml-save', schema: 6, tables: { squads: { cols: ['id'], rows: [[1]] } },
}) {
  const envelope = { format: 'keeyx-career-save', schema: 1, name: 'Test Career', career: { club: 101, sourceSave: source } };
  const compressed = gzipSync(Buffer.from(JSON.stringify(envelope)));
  const salt = randomBytes(16); const nonce = randomBytes(12);
  const key = pbkdf2Sync(password, salt, 210_000, 32, 'sha256');
  const cipher = createCipheriv('aes-256-gcm', key, nonce);
  cipher.setAAD(Buffer.from('KXSV2'));
  const ciphertext = Buffer.concat([cipher.update(compressed), cipher.final(), cipher.getAuthTag()]);
  key.fill(0);
  return Buffer.concat([Buffer.from('KXSV2'), salt, nonce, ciphertext]);
}

test('decrypts valid KXSV2 and inspects .Xsave table structure', () => {
  const packed = fixture();
  assert.ok(decryptXsaveBytes(packed, 'test-password-123').length > 0);
  const result = inspectEncryptedXsave(packed, 'test-password-123');
  assert.equal(result.validContainer, true);
  assert.equal(result.competitiveEligible, false);
  assert.equal(result.tableCount, 1);
  assert.equal(result.totalRows, 1);
});

test('rejects incorrect password and ciphertext tampering', () => {
  const packed = fixture();
  assert.throws(() => inspectEncryptedXsave(packed, 'wrong-password-123'), /integrity_invalid/);
  const altered = Buffer.from(packed); altered[altered.length - 1] ^= 1;
  assert.throws(() => inspectEncryptedXsave(altered, 'test-password-123'), /integrity_invalid/);
});

test('rejects malformed save envelope and malformed table rows', () => {
  assert.throws(() => inspectEncryptedXsave(fixture('test-password-123', { format: 'other', schema: 1, tables: {} }), 'test-password-123'), /source_save_invalid/);
  assert.throws(() => inspectEncryptedXsave(fixture('test-password-123', { format: '73ml-save', schema: 6, tables: { x: { cols: ['a'], rows: [[]] } } }), 'test-password-123'), /row_shape_invalid/);
});

test('rejects non-KXSV2, undersized, and oversized input', () => {
  assert.throws(() => decryptXsaveBytes(Buffer.from('not-xsave'), 'test-password-123'), /size_invalid|magic_invalid/);
  assert.throws(() => decryptXsaveBytes(Buffer.alloc(80 * 1024 * 1024), 'test-password-123'), /size_invalid/);
});
