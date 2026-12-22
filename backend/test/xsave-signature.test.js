import test from 'node:test';
import { readFileSync } from 'node:fs';
import assert from 'node:assert/strict';
import { createPublicKey, generateKeyPairSync } from 'node:crypto';
import {
  canonicalJson, signXsaveEnvelope, validateXsaveJsonNumbers, verifyXsaveEnvelope, xsaveKeyFingerprint,
} from '../src/xsave-signature.mjs';

const { privateKey, publicKey } = generateKeyPairSync('ed25519');
const { publicKey: otherPublicKey } = generateKeyPairSync('ed25519');
const keyId = 'keeyx-ed25519-v1';
const unsafeNumericFixture = readFileSync(new URL('../../test-fixtures/xsave/numeric-unsafe.json', import.meta.url), 'utf8');
const safeNumericFixture = readFileSync(new URL('../../test-fixtures/xsave/numeric-safe.json', import.meta.url), 'utf8');
const signedCrossRuntimeFixture = JSON.parse(readFileSync(new URL('../../test-fixtures/xsave/signed-cross-runtime.json', import.meta.url), 'utf8'));
const signedCrossRuntimePublicKey = readFileSync(new URL('../../test-fixtures/xsave/signed-cross-runtime-public-key.txt', import.meta.url), 'utf8').trim();
const crossRuntimePublicKey = createPublicKey({ key: Buffer.concat([Buffer.from('302a300506032b6570032100', 'hex'), Buffer.from(signedCrossRuntimePublicKey, 'base64')]), format: 'der', type: 'spki' });
const keys = { [keyId]: publicKey };
const sourceSave = {
  format: '73ml-save',
  schema: 6,
  tables: { squads: { cols: ['id', 'name'], rows: [[1, 'KeeyX FC']] } },
};
const unsigned = {
  format: 'keeyx-career-save',
  schema: 1,
  career: { manager: 'Manager', sourceSave },
};

test('rejects unsafe integer JSON tokens before JavaScript parsing can round them', () => {
  assert.equal(validateXsaveJsonNumbers(safeNumericFixture), true);
  assert.throws(() => validateXsaveJsonNumbers(unsafeNumericFixture), /xsave_json_integer_unsafe/);
  assert.throws(() => validateXsaveJsonNumbers('{"unsafe":-9007199254740992}'), /xsave_json_integer_unsafe/);
});

test('canonical JSON sorts object keys recursively and preserves array order', () => {
  assert.equal(canonicalJson({ z: 1, a: { y: 2, b: 3 }, list: [2, 1] }),
    '{"a":{"b":3,"y":2},"list":[2,1],"z":1}');
});

test('canonical JSON escapes unpaired UTF-16 surrogates like Android', () => {
  assert.equal(canonicalJson({ unpaired: '\\ud800', pair: '😀' }),
    '{"pair":"😀","unpaired":"\\\\ud800"}');
});

test('canonical JSON matches Android exponent and boundary-number vectors', () => {
  const value = JSON.parse('{"huge":1e21,"small":1e-7,"safeMax":9007199254740991,"negativeZero":-0.0,"big":1e20,"tiny":1e-6}');
  assert.equal(canonicalJson(value),
    '{"big":100000000000000000000,"huge":1e+21,"negativeZero":0,"safeMax":9007199254740991,"small":1e-7,"tiny":0.000001}');
});

test('signs and verifies a schema-2 password-free .Xsave envelope', () => {
  const signed = signXsaveEnvelope(unsigned, { privateKey, keyId });
  assert.equal(signed.schema, 2);
  assert.deepEqual(signed.integrity.algorithm, 'Ed25519');
  assert.equal(verifyXsaveEnvelope(signed, keys), true);
  assert.match(xsaveKeyFingerprint(publicKey), /^[0-9a-f]{64}$/);
});

test('verifies the exact shared Ed25519 fixture intended for Android', () => {
  assert.equal(verifyXsaveEnvelope(signedCrossRuntimeFixture, { [keyId]: crossRuntimePublicKey }), true);
  const altered = structuredClone(signedCrossRuntimeFixture);
  altered.career.manager = 'Tampered Manager';
  assert.equal(verifyXsaveEnvelope(altered, { [keyId]: crossRuntimePublicKey }), false);
});

test('rejects any content mutation after signing', () => {
  const signed = signXsaveEnvelope(unsigned, { privateKey, keyId });
  const changedCareer = structuredClone(signed);
  changedCareer.career.manager = 'Modified Manager';
  assert.equal(verifyXsaveEnvelope(changedCareer, keys), false);

  const changedRow = structuredClone(signed);
  changedRow.career.sourceSave.tables.squads.rows[0][1] = 'Edited Club';
  assert.equal(verifyXsaveEnvelope(changedRow, keys), false);
});

test('rejects a recompressed or reserialized payload after its content changes', () => {
  const signed = signXsaveEnvelope(unsigned, { privateKey, keyId });
  const changed = { ...signed, career: { ...signed.career, extra: 'tampered' } };
  assert.equal(verifyXsaveEnvelope(changed, keys), false);
});

test('rejects wrong key, unknown key id, signature corruption, and schema downgrade', () => {
  const signed = signXsaveEnvelope(unsigned, { privateKey, keyId });
  assert.equal(verifyXsaveEnvelope(signed, { [keyId]: otherPublicKey }), false);
  assert.equal(verifyXsaveEnvelope(signed, {}), false);

  const badSignature = structuredClone(signed);
  badSignature.integrity.signature = Buffer.alloc(64, 7).toString('base64');
  assert.equal(verifyXsaveEnvelope(badSignature, keys), false);

  const downgraded = { ...signed, schema: 1 };
  assert.equal(verifyXsaveEnvelope(downgraded, keys), false);
});

test('signing refuses malformed envelopes and invalid key identifiers', () => {
  assert.throws(() => signXsaveEnvelope({}, { privateKey, keyId }), /envelope_invalid/);
  assert.throws(() => signXsaveEnvelope(unsigned, { privateKey, keyId: '../bad' }), /key_id_invalid/);
});
