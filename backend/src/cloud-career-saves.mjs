import { createHash, timingSafeEqual } from 'node:crypto';
import { verifyXsaveEnvelope, validateXsaveJsonNumbers } from './xsave-signature.mjs';
import { gunzipSync } from 'node:zlib';

export const MAX_CLOUD_SAVE_BYTES = 70 * 1024 * 1024;
const MAX_PLAIN_BYTES = 64 * 1024 * 1024;
const SLOT_ID = /^[a-zA-Z0-9_-]{1,48}$/;

/** Validate the password-free gzip .Xsave container and return its immutable digest. */
export function inspectCloudSave(input, options = {}) {
  const bytes = Buffer.isBuffer(input) ? input : Buffer.from(input ?? []);
  if (bytes.length < 3 || bytes.length > MAX_CLOUD_SAVE_BYTES) throw new Error('cloud_save_size_invalid');
  if (bytes[0] !== 0x1f || bytes[1] !== 0x8b) throw new Error('cloud_save_must_be_unencrypted_gzip');

  const onTiming = typeof options.onTiming === 'function' ? options.onTiming : null;
  const measure = (name, operation) => {
    if (!onTiming) return operation();
    const started = performance.now();
    try { return operation(); }
    finally { onTiming(name, performance.now() - started); }
  };

  let json;
  try { json = measure('gzip', () => gunzipSync(bytes, { maxOutputLength: MAX_PLAIN_BYTES })); }
  catch { throw new Error('cloud_save_gzip_invalid'); }
  const jsonText = measure('utf8_decode', () => json.toString('utf8'));
  try { measure('json_number_validation', () => validateXsaveJsonNumbers(jsonText)); }
  catch (error) {
    if (error?.message === 'xsave_json_integer_unsafe') throw error;
    throw new Error('cloud_save_json_invalid');
  }
  let root;
  try { root = measure('json_parse', () => JSON.parse(jsonText)); }
  catch { throw new Error('cloud_save_json_invalid'); }
  if (!root || root.format !== 'keeyx-career-save' || ![1, 2].includes(root.schema)
      || !root.career || typeof root.career !== 'object' || Array.isArray(root.career)) {
    throw new Error('cloud_save_envelope_invalid');
  }
  if (options.requireSignature === true || root.schema === 2) {
    const signatureValid = measure('signature_verify', () =>
      verifyXsaveEnvelope(root, options.publicKeys || {}));
    if (!signatureValid) throw new Error('cloud_save_signature_invalid');
  }
  const source = root.career.sourceSave;
  if (!source || source.format !== '73ml-save' || !Number.isInteger(source.schema)
      || source.schema < 1 || !source.tables || typeof source.tables !== 'object'
      || Array.isArray(source.tables)) throw new Error('cloud_save_schema_invalid');
  measure('table_row_validation', () => {
    const names = Object.keys(source.tables);
    if (!names.length || names.length > 500) throw new Error('cloud_save_table_count_invalid');
    let rows = 0;
    for (const [name, table] of Object.entries(source.tables)) {
      if (!name || !table || !Array.isArray(table.cols) || !Array.isArray(table.rows)
          || table.cols.length > 500) throw new Error('cloud_save_table_invalid');
      rows += table.rows.length;
      if (rows > 2_000_000) throw new Error('cloud_save_row_count_invalid');
      for (const row of table.rows) if (!Array.isArray(row) || row.length !== table.cols.length)
        throw new Error('cloud_save_row_shape_invalid');
    }
  });
  const sha256 = measure('sha256', () => createHash('sha256').update(bytes).digest('hex'));
  return Object.freeze({ bytes: bytes.length, sha256, schema: source.schema });
}

export function validCloudSaveSlot(slot) {
  return typeof slot === 'string' && SLOT_ID.test(slot);
}

export function cloudSaveRevisionMatches(expected, current) {
  return Number.isSafeInteger(expected) && expected >= 0
    && Number.isSafeInteger(current) && current >= 0 && expected === current;
}

export function equalCloudSaveDigest(a, b) {
  if (typeof a !== 'string' || typeof b !== 'string' || !/^[0-9a-f]{64}$/.test(a) || !/^[0-9a-f]{64}$/.test(b)) return false;
  return timingSafeEqual(Buffer.from(a, 'hex'), Buffer.from(b, 'hex'));
}

/** Convert a LIMIT 51 query into a stable, bounded page without dropping older revisions. */
export function cloudSaveRevisionPage(rows) {
  const source = Array.isArray(rows) ? rows : [];
  const hasMore = source.length > 50;
  const pageRows = source.slice(0, 50);
  const lastRevision = pageRows.length ? Number(pageRows[pageRows.length - 1].revision) : null;
  return Object.freeze({
    rows: pageRows,
    hasMore,
    nextBeforeRevision: hasMore && Number.isSafeInteger(lastRevision) && lastRevision > 0
      ? lastRevision : null,
  });
}
