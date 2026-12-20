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


const POSITION_GROUP = Object.freeze({
  GK: 'GK', CB: 'DF', LB: 'DF', RB: 'DF', LWB: 'DF', RWB: 'DF',
  DM: 'MF', CDM: 'MF', CM: 'MF', CAM: 'MF', AM: 'MF', LM: 'MF', RM: 'MF',
  CF: 'FW', SS: 'FW', ST: 'FW', WF: 'FW', LWF: 'FW', RWF: 'FW', LW: 'FW', RW: 'FW'
});

function onlineMatchPlayer(row) {
  const p = row?.player;
  if (!p || typeof p !== 'object' || typeof p.name !== 'string' || !p.name.trim() ||
      !Array.isArray(p.positions) || !p.positions.length ||
      !p.attributes || typeof p.attributes !== 'object') return null;
  const position = p.positions.map(x => String(x).toUpperCase()).find(x => POSITION_GROUP[x]);
  const values = Object.values(p.attributes);
  if (!position || values.length !== 10 || values.some(x => !Number.isInteger(Number(x)) || Number(x) < 1 || Number(x) > 99)) return null;
  const overall = Number.isInteger(Number(p.overall)) && Number(p.overall) >= 1 && Number(p.overall) <= 99
    ? Number(p.overall) : Math.round(values.reduce((sum, x) => sum + Number(x), 0) / values.length);
  const key = `${row.card_id}:${row.serial_id}`;
  if (key.length > 220) return null;
  return { k: key, g: POSITION_GROUP[position], ca: overall, n: p.name.trim().slice(0, 40) };
}

/**
 * Build the match payload exclusively from a member's server-owned 30-player
 * snapshot. The client may select identities and tactics, never player values.
 */
export function buildCanonicalOnlineMatchTeam(selection, member) {
  const snapshot = Array.isArray(member?.roster_snapshot) ? member.roster_snapshot : [];
  if (!selection || typeof selection !== 'object' || !Array.isArray(selection.xi) ||
      !Array.isArray(selection.bench) || selection.xi.length !== 11 || selection.bench.length !== 13 ||
      snapshot.length !== 30 || typeof member.club_name !== 'string' || !member.club_name.trim()) {
    return { eligible: false, reason: 'official_roster_or_selection_invalid' };
  }
  const official = new Map();
  for (const row of snapshot) {
    if (!row || typeof row.card_id !== 'string' || typeof row.serial_id !== 'string') continue;
    const key = `${row.card_id}:${row.serial_id}`;
    if (official.has(key)) return { eligible: false, reason: 'official_roster_identity_ambiguous' };
    const player = onlineMatchPlayer(row);
    if (!player) return { eligible: false, reason: 'official_player_data_invalid' };
    official.set(key, player);
  }
  const used = new Set();
  const pick = (items) => {
    const out = [];
    for (const item of items) {
      const key = typeof item === 'string' ? item : item?.k;
      if (typeof key !== 'string' || used.has(key) || !official.has(key)) return null;
      used.add(key);
      out.push(official.get(key));
    }
    return out;
  };
  const xi = pick(selection.xi), bench = pick(selection.bench);
  if (!xi || !bench || used.size !== 24) return { eligible: false, reason: 'selected_player_not_in_official_roster' };
  const tactics = selection.t && typeof selection.t === 'object' ? selection.t : {};
  return {
    eligible: true,
    team: {
      v: 2, model: 'keeyx-official', club: member.club_name.trim().slice(0, 40),
      clubId: Number(member.account_id) || 0, coach: '',
      xi, bench,
      t: { f: String(tactics.f ?? '').slice(0, 16), s: String(tactics.s ?? '').slice(0, 16),
        c: tactics.c, fit: tactics.fit, subs: [] }
    }
  };
}
