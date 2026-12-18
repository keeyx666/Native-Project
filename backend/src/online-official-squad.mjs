const ID_RE = /^[A-Za-z0-9._:-]{1,160}$/;
const SERIAL_RE = /^\\d{1,20}$/;
const KEY_RE = /^[A-Za-z0-9._:-]{1,160}:\\d{1,20}$/;

/**
 * Resolve a first-login Online squad exclusively from server-owned official baselines.
 * The client sends identities only; player names, positions and attributes always come
 * from the signed catalog already imported by trusted release tooling.
 */
export function buildOfficialOnlineSquad({ squadPlayerKeys, matchdayPlayerKeys, baselineRows }) {
  if (!Array.isArray(squadPlayerKeys) || squadPlayerKeys.length !== 30 ||
      !Array.isArray(matchdayPlayerKeys) || matchdayPlayerKeys.length !== 24 ||
      !Array.isArray(baselineRows)) {
    return { eligible: false, reason: 'squad_must_have_30_and_matchday_24' };
  }

  const unique = (items) => items.every((key, i) =>
    typeof key === 'string' && KEY_RE.test(key) && items.indexOf(key) === i);
  if (!unique(squadPlayerKeys)) return { eligible: false, reason: 'invalid_or_duplicate_squad_player' };
  if (!unique(matchdayPlayerKeys)) return { eligible: false, reason: 'invalid_or_duplicate_matchday_player' };

  const squadSet = new Set(squadPlayerKeys);
  if (matchdayPlayerKeys.some(key => !squadSet.has(key))) {
    return { eligible: false, reason: 'matchday_player_not_in_squad' };
  }

  const baseline = new Map();
  for (const row of baselineRows) {
    if (!row || !ID_RE.test(String(row.card_id ?? '')) ||
        !SERIAL_RE.test(String(row.serial_id ?? '')) || row.active !== true ||
        !row.player_data || typeof row.player_data !== 'object' || Array.isArray(row.player_data)) continue;
    const key = `${row.card_id}:${row.serial_id}`;
    if (baseline.has(key)) return { eligible: false, reason: 'baseline_identity_ambiguous' };
    baseline.set(key, row.player_data);
  }

  const players = [];
  for (const key of squadPlayerKeys) {
    const split = key.lastIndexOf(':');
    const cardId = key.slice(0, split), serialId = key.slice(split + 1);
    const player = baseline.get(key);
    if (!player) return { eligible: false, reason: 'official_player_unavailable' };
    players.push({ card_id: cardId, serial_id: serialId, player: structuredClone(player) });
  }
  return {
    eligible: true,
    source: 'official_keeyx_catalog',
    player_count: 30,
    matchday_count: 24,
    starters: matchdayPlayerKeys.slice(0, 11),
    substitutes: matchdayPlayerKeys.slice(11),
    players,
    matchday_player_keys: [...matchdayPlayerKeys]
  };
}
