const ID_RE = /^[A-Za-z0-9._:-]{1,160}$/;
const SERIAL_RE = /^\d{1,20}$/;

/**
 * Validate extracted save identities against trusted catalog rows and server-recorded
 * career lineage. Catalog/lineage must be loaded by the server from its database.
 * Never pass client-supplied catalog rows or lineage as trusted arguments.
 */
export function evaluatePlayerIdentityCatalog({ identities, catalogVersion, catalogRows, lineageRows = [] }) {
  if (!Array.isArray(identities) || identities.length === 0 || identities.length > 10000) {
    return { verified: false, reason: 'identity_roster_invalid' };
  }
  if (typeof catalogVersion !== 'string' || !catalogVersion || catalogVersion.length > 64) {
    return { verified: false, reason: 'catalog_version_invalid' };
  }
  if (!Array.isArray(catalogRows)) return { verified: false, reason: 'catalog_unavailable' };
  const official = new Set();
  for (const row of catalogRows) {
    if (!row || row.active !== true || row.catalog_version !== catalogVersion || !ID_RE.test(String(row.card_id ?? '')) || !SERIAL_RE.test(String(row.serial_id ?? ''))) continue;
    official.add(`${row.card_id}:${row.serial_id}`);
  }
  const generated = new Set();
  for (const row of lineageRows) {
    if (!row || !['newgen', 'youth_academy', 'regenerated'].includes(row.origin)) continue;
    if (!ID_RE.test(String(row.card_id ?? '')) || !SERIAL_RE.test(String(row.serial_id ?? ''))) continue;
    generated.add(`${row.card_id}:${row.serial_id}`);
  }
  const seen = new Set();
  const unknown = [];
  for (const identity of identities) {
    if (typeof identity !== 'string' || identity.length > 182 || !/^([A-Za-z0-9._:-]{1,160}):(\d{1,20})$/.test(identity) || seen.has(identity)) {
      return { verified: false, reason: 'identity_roster_invalid' };
    }
    seen.add(identity);
    if (!official.has(identity) && !generated.has(identity)) unknown.push(identity);
  }
  if (unknown.length) return { verified: false, reason: 'unknown_player_identity', unknownCount: unknown.length };
  return {
    verified: true,
    catalogVersion,
    playerCount: seen.size,
    officialCount: [...seen].filter((id) => official.has(id)).length,
    careerGeneratedCount: [...seen].filter((id) => !official.has(id) && generated.has(id)).length,
    verificationScope: 'identity_catalog_and_server_lineage',
  };
}
