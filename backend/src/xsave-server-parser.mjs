import { extractStablePlayerRoster } from './xsave-player-roster.mjs';
import { createHash } from 'node:crypto';
import { gunzipSync } from 'node:zlib';

const MAX_FILE_BYTES = 70 * 1024 * 1024;
const MAX_PLAIN_BYTES = 64 * 1024 * 1024;

/**
 * Validates a password-free KeeyX .Xsave gzip envelope and its sourceSave
 * table contract. This is structural validation only, not competitive eligibility.
 */
export function inspectXsaveBytes(input) {
  const packed = Buffer.isBuffer(input) ? input : Buffer.from(input ?? []);
  if (packed.length < 3 || packed.length > MAX_FILE_BYTES) throw new Error('xsave_size_invalid');
  if (packed[0] !== 0x1f || packed[1] !== 0x8b) throw new Error('xsave_must_be_passwordless_gzip');
  let jsonBytes;
  try {
    jsonBytes = gunzipSync(packed, { maxOutputLength: MAX_PLAIN_BYTES });
  } catch {
    throw new Error('xsave_gzip_invalid');
  }
  let envelope;
  try {
    envelope = JSON.parse(jsonBytes.toString('utf8'));
  } catch {
    throw new Error('xsave_json_invalid');
  }
  if (!envelope || envelope.format !== 'keeyx-career-save' || envelope.schema !== 1
      || !envelope.career || typeof envelope.career !== 'object' || Array.isArray(envelope.career)) {
    throw new Error('xsave_envelope_invalid');
  }
  const source = envelope.career.sourceSave;
  if (!source || source.format !== '73ml-save' || !Number.isInteger(source.schema)
      || source.schema < 1 || !source.tables || typeof source.tables !== 'object'
      || Array.isArray(source.tables)) {
    throw new Error('xsave_source_save_invalid');
  }
  const tableNames = Object.keys(source.tables);
  if (!tableNames.length || tableNames.length > 500) throw new Error('xsave_table_count_invalid');
  let totalRows = 0;
  for (const [name, table] of Object.entries(source.tables)) {
    if (!name || !table || !Array.isArray(table.cols) || !Array.isArray(table.rows)
        || table.cols.length > 500) throw new Error('xsave_table_invalid');
    totalRows += table.rows.length;
    if (totalRows > 2_000_000) throw new Error('xsave_row_count_invalid');
    for (const row of table.rows) if (!Array.isArray(row) || row.length !== table.cols.length)
      throw new Error('xsave_row_shape_invalid');
  }
  const playerRoster = extractStablePlayerRoster(source);
  return Object.freeze({
    validContainer: true,
    passwordProtected: false,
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
