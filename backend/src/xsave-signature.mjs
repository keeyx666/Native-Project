import { sign, verify, createHash } from 'node:crypto';

const DOMAIN = Buffer.from('KeeyX.Xsave.Ed25519.v2\0', 'utf8');
const KEY_ID = /^[A-Za-z0-9._-]{1,48}$/;

const MAX_SAFE_INTEGER_BIGINT = BigInt(Number.MAX_SAFE_INTEGER);

/** Reject integer JSON tokens that JavaScript cannot represent exactly before JSON.parse rounds them. */
export function validateXsaveJsonNumbers(jsonText) {
  if (typeof jsonText !== 'string') throw new TypeError('xsave_json_text_invalid');
  for (let i = 0; i < jsonText.length;) {
    const ch = jsonText[i];
    if (ch === '"') {
      i++;
      while (i < jsonText.length) {
        if (jsonText.charCodeAt(i) === 92) { i += 2; continue; }
        if (jsonText[i++] === '"') break;
      }
      continue;
    }
    if (ch === '-' || (ch >= '0' && ch <= '9')) {
      const start = i++;
      while (i < jsonText.length && jsonText.charCodeAt(i) > 32 && !',]}'.includes(jsonText[i])) i++;
      const token = jsonText.slice(start, i);
      if (!/[.eE]/.test(token)) {
        let integer;
        try { integer = BigInt(token); } catch { continue; }
        if (integer > MAX_SAFE_INTEGER_BIGINT || integer < -MAX_SAFE_INTEGER_BIGINT)
          throw new TypeError('xsave_json_integer_unsafe');
      }
      continue;
    }
    i++;
  }
  return true;
}

/**
 * Deterministic JSON encoding shared with Android's XsaveSignatureVerifier.
 * Input must be JSON data (no undefined, BigInt, cycles, or non-finite numbers).
 */
export function canonicalJson(value) {
  if (value === null || typeof value === 'boolean' || typeof value === 'string') return JSON.stringify(value);
  if (typeof value === 'number') {
    if (!Number.isFinite(value)) throw new TypeError('xsave_json_number_invalid');
    return JSON.stringify(Object.is(value, -0) ? 0 : value);
  }
  if (Array.isArray(value)) return '[' + value.map((item) => canonicalJson(item)).join(',') + ']';
  if (value && typeof value === 'object') {
    const keys = Object.keys(value).sort();
    return '{' + keys.map((key) => JSON.stringify(key) + ':' + canonicalJson(value[key])).join(',') + '}';
  }
  throw new TypeError('xsave_json_value_invalid');
}

function unsignedEnvelope(envelope) {
  if (!envelope || typeof envelope !== 'object' || Array.isArray(envelope)
      || envelope.format !== 'keeyx-career-save' || ![1, 2].includes(envelope.schema)
      || !envelope.career || typeof envelope.career !== 'object' || Array.isArray(envelope.career)
      || !envelope.career.sourceSave || typeof envelope.career.sourceSave !== 'object') {
    throw new TypeError('xsave_envelope_invalid');
  }
  const copy = { ...envelope, schema: 2 };
  delete copy.integrity;
  return copy;
}

function signingBytes(envelope) {
  return Buffer.concat([DOMAIN, Buffer.from(canonicalJson(unsignedEnvelope(envelope)), 'utf8')]);
}

/** Signs a structurally validated career envelope. Call only after authoritative game-rule validation. */
export function signXsaveEnvelope(envelope, { privateKey, keyId }) {
  if (typeof keyId !== 'string' || !KEY_ID.test(keyId)) throw new TypeError('xsave_key_id_invalid');
  if (!privateKey) throw new TypeError('xsave_private_key_missing');
  const payload = unsignedEnvelope(envelope);
  const signature = sign(null, signingBytes(payload), privateKey).toString('base64');
  return Object.freeze({
    ...payload,
    integrity: Object.freeze({ algorithm: 'Ed25519', keyId, signature }),
  });
}

/** Verify a schema-2 .Xsave against a key selected by its pinned keyId. */
export function verifyXsaveEnvelope(envelope, publicKeys) {
  if (!envelope || envelope.schema !== 2 || !envelope.integrity
      || envelope.integrity.algorithm !== 'Ed25519'
      || typeof envelope.integrity.keyId !== 'string' || !KEY_ID.test(envelope.integrity.keyId)
      || typeof envelope.integrity.signature !== 'string'
      || envelope.integrity.signature.length > 256) return false;
  const publicKey = publicKeys instanceof Map
    ? publicKeys.get(envelope.integrity.keyId)
    : publicKeys?.[envelope.integrity.keyId];
  if (!publicKey) return false;
  let signature;
  try { signature = Buffer.from(envelope.integrity.signature, 'base64'); }
  catch { return false; }
  if (signature.length !== 64 || signature.toString('base64') !== envelope.integrity.signature) return false;
  try { return verify(null, signingBytes(envelope), publicKey, signature); }
  catch { return false; }
}

export function xsaveKeyFingerprint(publicKey) {
  return createHash('sha256').update(publicKey.export({ type: 'spki', format: 'der' })).digest('hex');
}
