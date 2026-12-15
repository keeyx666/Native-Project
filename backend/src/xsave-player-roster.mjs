import { createHash } from 'node:crypto';

const MAX_PLAYERS = 10000;
const ID_RE = /^[A-Za-z0-9._:-]{1,160}$/;

/**
 * Extract stable player-card identities from the documented 73ml gameplayers table.
 * Mutable career fields (name, OVR, position, attributes, club, shirt number) are
 * intentionally excluded: legitimate career progression must not change identity.
 * This is structural extraction only, not proof that IDs belong to an official catalog.
 */
export function extractStablePlayerRoster(sourceSave) {
  if (!sourceSave || sourceSave.format !== '73ml-save' || !sourceSave.tables || typeof sourceSave.tables !== 'object') {
    return { verified: false, reason: 'source_save_unavailable' };
  }
  const table = sourceSave.tables.gameplayers;
  if (!table || !Array.isArray(table.cols) || !Array.isArray(table.rows)) {
    return { verified: false, reason: 'gameplayers_table_unavailable' };
  }
  // Save asli memakai kolom 'id'; 'card' tetap diterima.
  const cardIndex = table.cols.includes('card') ? table.cols.indexOf('card') : table.cols.indexOf('id');
  const serialIndex = table.cols.indexOf('serial');
  const jsonIndex = table.cols.indexOf('json');
  if (cardIndex < 0 || serialIndex < 0 || jsonIndex < 0) {
    return { verified: false, reason: 'gameplayers_identity_columns_unknown' };
  }
  if (table.rows.length < 1 || table.rows.length > MAX_PLAYERS) {
    return { verified: false, reason: 'player_count_invalid' };
  }
  const identities = [];
  const seen = new Set();
  for (const row of table.rows) {
    if (!Array.isArray(row) || row.length !== table.cols.length) return { verified: false, reason: 'player_row_invalid' };
    const card = String(row[cardIndex] ?? '');
    const serial = String(row[serialIndex] ?? '');
    if (!ID_RE.test(card) || !/^\d{1,20}$/.test(serial)) return { verified: false, reason: 'player_identity_invalid' };
    let player;
    try { player = JSON.parse(String(row[jsonIndex] ?? '')); } catch { return { verified: false, reason: 'player_json_invalid' }; }
    if (!player || typeof player !== 'object' || Array.isArray(player)) return { verified: false, reason: 'player_json_invalid' };
    const identity = `${card}:${serial}`;
    if (seen.has(identity)) return { verified: false, reason: 'duplicate_player_identity' };
    seen.add(identity);
    identities.push(identity);
  }
  identities.sort();
  const canonical = JSON.stringify(identities);
  return Object.freeze({
    verified: true,
    identityCount: identities.length,
    identities: Object.freeze(identities),
    identityDigest: createHash('sha256').update(canonical, 'utf8').digest('hex'),
    verificationScope: 'structural_identity_only',
    officialCatalogVerified: false,
  });
}
