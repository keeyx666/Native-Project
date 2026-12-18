import { normalizeKeeyXPlayer } from './keeyx-player-model.mjs';

const CARD_ID_RE = /^[A-Za-z0-9._:-]{1,160}$/;
const SERIAL_ID_RE = /^\d{1,20}$/;
const SOURCE_TYPES = new Set(['official_roster', 'licensed_feed', 'approved_import']);

/**
 * Convert a semantically mapped and authorized source record into one canonical
 * KeeyX catalogue row. This is not a scraper or a parser for third-party files.
 */
export function toKeeyXCatalogRecord(record, { source, sourceRef } = {}) {
  if (!record || typeof record !== 'object' || Array.isArray(record)) {
    return { ok: false, reason: 'source_record_invalid' };
  }
  if (!SOURCE_TYPES.has(source)) return { ok: false, reason: 'catalog_source_not_approved' };
  if (typeof sourceRef !== 'string' || !sourceRef.trim() || sourceRef.length > 160) {
    return { ok: false, reason: 'catalog_source_ref_missing' };
  }
  if (typeof record.card_id !== 'string' || !CARD_ID_RE.test(record.card_id) ||
      typeof record.serial_id !== 'string' || !SERIAL_ID_RE.test(record.serial_id)) {
    return { ok: false, reason: 'catalog_identity_invalid' };
  }
  const normalized = normalizeKeeyXPlayer(record.player);
  if (!normalized.ok) return normalized;
  const playerId = normalized.player.player_id || record.card_id;
  return {
    ok: true,
    catalog_record: {
      card_id: record.card_id,
      serial_id: record.serial_id,
      source,
      source_ref: sourceRef.trim(),
      player_data: { ...normalized.player, player_id: playerId }
    }
  };
}
