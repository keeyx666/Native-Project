const ID_RE = /^[A-Za-z0-9._:-]{1,160}$/;
const SERIAL_RE = /^\d{1,20}$/;
const MAX_ROSTER = 10000;

/**
 * Build a competitive roster from a Master League roster using ONLY server-owned
 * baseline rows. Client attributes/names/positions are never copied into output.
 * Missing baseline identity fails closed; caller must not enqueue the roster.
 */
export function normalizeMasterLeagueRosterForOnline(masterRoster, baselineRows) {
  if (!Array.isArray(masterRoster) || masterRoster.length < 11 || masterRoster.length > MAX_ROSTER || !Array.isArray(baselineRows)) {
    return { eligible: false, reason: 'roster_or_baseline_invalid' };
  }
  const baseline = new Map();
  for (const row of baselineRows) {
    if (!row || !ID_RE.test(String(row.card_id ?? '')) || !SERIAL_RE.test(String(row.serial_id ?? '')) ||
        !row.active || !row.player_data || typeof row.player_data !== 'object' || Array.isArray(row.player_data)) continue;
    const key = `${row.card_id}:${row.serial_id}`;
    if (baseline.has(key)) return { eligible: false, reason: 'baseline_identity_ambiguous' };
    baseline.set(key, row.player_data);
  }
  const seen = new Set(), players = [];
  for (const p of masterRoster) {
    if (!p || !ID_RE.test(String(p.card_id ?? '')) || !SERIAL_RE.test(String(p.serial_id ?? ''))) {
      return { eligible: false, reason: 'player_identity_invalid' };
    }
    const key = `${p.card_id}:${p.serial_id}`;
    if (seen.has(key)) return { eligible: false, reason: 'duplicate_player_identity' };
    seen.add(key);
    const canonical = baseline.get(key);
    if (!canonical) return { eligible: false, reason: 'canonical_player_baseline_missing' };
    players.push({ card_id: p.card_id, serial_id: p.serial_id, player: structuredClone(canonical) });
  }
  return { eligible: true, source: 'master_league', normalized: true, player_count: players.length, players };
}
