import { extractStablePlayerRoster } from './xsave-player-roster.mjs';
import { createDecipheriv, pbkdf2Sync, createHash } from 'node:crypto';
import { gunzipSync } from 'node:zlib';

const MAGIC = Buffer.from('KXSV2', 'ascii');
const SALT_BYTES = 16;
const NONCE_BYTES = 12;
const TAG_BYTES = 16;
const ITERATIONS = 210_000;
const KEY_BYTES = 32;
const MAX_FILE_BYTES = 70 * 1024 * 1024;
const MAX_PLAIN_BYTES = 64 * 1024 * 1024;

/** Decrypts the existing Android SaveFileCodec KXSV2 envelope without storing its password. */
export function decryptXsaveBytes(input, password) {
  const packed = Buffer.isBuffer(input) ? input : Buffer.from(input ?? []);
  if (packed.length < MAGIC.length + SALT_BYTES + NONCE_BYTES + TAG_BYTES || packed.length > MAX_FILE_BYTES) {
    throw new Error('xsave_size_invalid');
  }
  if (!packed.subarray(0, MAGIC.length).equals(MAGIC)) throw new Error('xsave_magic_invalid');
  if (typeof password !== 'string' || password.length < 8 || password.length > 1024) throw new Error('xsave_password_invalid');
  const offset = MAGIC.length;
  const salt = packed.subarray(offset, offset + SALT_BYTES);
  const nonce = packed.subarray(offset + SALT_BYTES, offset + SALT_BYTES + NONCE_BYTES);
  const ciphertextAndTag = packed.subarray(offset + SALT_BYTES + NONCE_BYTES);
  const key = pbkdf2Sync(password, salt, ITERATIONS, KEY_BYTES, 'sha256');
  try {
    const decipher = createDecipheriv('aes-256-gcm', key, nonce, { authTagLength: TAG_BYTES });
    decipher.setAAD(MAGIC);
    decipher.setAuthTag(ciphertextAndTag.subarray(ciphertextAndTag.length - TAG_BYTES));
    const ciphertext = ciphertextAndTag.subarray(0, ciphertextAndTag.length - TAG_BYTES);
    return Buffer.concat([decipher.update(ciphertext), decipher.final()]);
  } catch {
    throw new Error('xsave_password_or_integrity_invalid');
  } finally {
    key.fill(0);
  }
}

/**
 * Validates the encrypted .Xsave container and legacy sourceSave table contract.
 * It deliberately does NOT declare competitive eligibility: the game-specific
 * ownership/player identity mapping has not yet been proven against an official catalog.
 */
export function inspectEncryptedXsave(input, password) {
  const decrypted = decryptXsaveBytes(input, password);
  let jsonBytes;
  try {
    jsonBytes = gunzipSync(decrypted, { maxOutputLength: MAX_PLAIN_BYTES });
  } catch {
    throw new Error('xsave_gzip_invalid');
  }
  let envelope;
  try {
    envelope = JSON.parse(jsonBytes.toString('utf8'));
  } catch {
    throw new Error('xsave_json_invalid');
  }
  if (!envelope || envelope.format !== 'keeyx-career-save' || envelope.schema !== 1 || !envelope.career || typeof envelope.career !== 'object') {
    throw new Error('xsave_envelope_invalid');
  }
  const source = envelope.career.sourceSave;
  if (!source || source.format !== '73ml-save' || !Number.isInteger(source.schema) || source.schema < 1 || !source.tables || typeof source.tables !== 'object' || Array.isArray(source.tables)) {
    throw new Error('xsave_source_save_invalid');
  }
  const tableNames = Object.keys(source.tables);
  if (tableNames.length > 500) throw new Error('xsave_table_count_invalid');
  let totalRows = 0;
  for (const [name, table] of Object.entries(source.tables)) {
    if (!name || !table || !Array.isArray(table.cols) || !Array.isArray(table.rows) || table.cols.length > 500) throw new Error('xsave_table_invalid');
    totalRows += table.rows.length;
    if (totalRows > 2_000_000) throw new Error('xsave_row_count_invalid');
    for (const row of table.rows) if (!Array.isArray(row) || row.length !== table.cols.length) throw new Error('xsave_row_shape_invalid');
  }
  const playerRoster = extractStablePlayerRoster(source);
  return Object.freeze({
    validContainer: true,
    competitiveEligible: false,
    eligibilityReason: 'official_catalog_and_career_rules_not_implemented',
    playerRoster,
    saveSchema: source.schema,
    careerName: typeof envelope.name === 'string' ? envelope.name.slice(0, 160) : null,
    careerClub: Number.isSafeInteger(envelope.career.club) ? envelope.career.club : null,
    tableCount: tableNames.length,
    totalRows,
    sourceSaveSha256: createHash('sha256').update(JSON.stringify(source)).digest('hex'),
  });
}
