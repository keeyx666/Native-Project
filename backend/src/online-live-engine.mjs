import { createHash, createHmac, timingSafeEqual } from 'node:crypto';
import { canonicalJson } from './xsave-signature.mjs';

const U64_GAMMA = 0x9E3779B97F4A7C15n;
const U64_M1 = 0xBF58476D1CE4E5B9n;
const U64_M2 = 0x94D049BB133111EBn;
const DOMAIN = Buffer.from('KeeyX.OnlineMatchResult.v1|', 'utf8');
const FORMATIONS = new Set(['4-3-3', '4-4-2', '4-2-3-1', '3-5-2', '5-3-2', '4-5-1']);
const STYLES = new Set(['Seimbang', 'Menyerang', 'Bertahan', 'Serang balik', 'Penguasaan bola']);
const GROUPS = new Set(['GK', 'DF', 'MF', 'FW']);
export const ONLINE_LIVE_ENGINE_VERSION = 'keeyx-live-poisson-v1';

const u64 = value => BigInt.asUintN(64, value);
function mix64(value) {
  let z = u64(BigInt(value) + U64_GAMMA);
  z = u64((z ^ (z >> 30n)) * U64_M1);
  z = u64((z ^ (z >> 27n)) * U64_M2);
  return u64(z ^ (z >> 31n));
}
function seedOf(homeNonce, awayNonce) {
  return mix64(BigInt(homeNonce) ^ mix64(BigInt(awayNonce)));
}
class SplitMix64 {
  constructor(seed) { this.state = u64(seed); }
  next() {
    this.state = u64(this.state + U64_GAMMA);
    let z = this.state;
    z = u64((z ^ (z >> 30n)) * U64_M1);
    z = u64((z ^ (z >> 27n)) * U64_M2);
    z = u64(z ^ (z >> 31n));
    return Number(z >> 11n) / 9007199254740992;
  }
}
const clamp = (value, min, max) => Math.max(min, Math.min(max, value));
function canonicalPlayer(player, prefix) {
  if (!player || typeof player !== 'object' || typeof player.k !== 'string' ||
      !player.k || player.k.length > 220 || !GROUPS.has(player.g)) {
    throw new Error('invalid_match_roster');
  }
  const ca = Number(player.ca);
  if (!Number.isFinite(ca) || ca < 1 || ca > 200) throw new Error('invalid_match_roster');
  return {
    key: prefix + player.k,
    rosterKey: player.k,
    group: player.g,
    ca,
    name: String(player.n ?? '?').replace(/[\x00-\x1f]/g, ' ').trim().slice(0, 40) || '?'
  };
}
function canonicalTeam(raw, prefix) {
  if (!raw || !Array.isArray(raw.xi) || raw.xi.length !== 11 ||
      !Array.isArray(raw.bench) || raw.bench.length !== 13) {
    throw new Error('invalid_match_roster');
  }
  const xi = raw.xi.map(player => canonicalPlayer(player, prefix));
  const bench = raw.bench.map(player => canonicalPlayer(player, prefix));
  const keys = new Set();
  for (const player of [...xi, ...bench]) {
    if (keys.has(player.rosterKey)) throw new Error('duplicate_match_roster_player');
    keys.add(player.rosterKey);
  }
  const tactic = raw.t && typeof raw.t === 'object' ? raw.t : {};
  return {
    xi,
    bench,
    formation: FORMATIONS.has(tactic.f) ? tactic.f : '4-3-3',
    style: STYLES.has(tactic.s) ? tactic.s : 'Seimbang'
  };
}
function fatigue(group, minutes, drain) {
  const rate = group === 'GK' ? 0.0003 : group === 'DF' ? 0.0019 : group === 'FW' ? 0.0023 : 0.0028;
  return Math.min(0.25, rate * drain * Math.max(0, minutes));
}
function drainFor(style) {
  return style === 'Menyerang' ? 1.10 :
    style === 'Penguasaan bola' ? 1.05 :
      style === 'Bertahan' ? 0.92 : 1.0;
}
function formationMods(formation) {
  switch (formation) {
    case '4-4-2': return [1.02, 1.00];
    case '4-2-3-1': return [1.00, 1.03];
    case '3-5-2': return [1.04, 0.98];
    case '5-3-2': return [0.95, 1.07];
    case '4-5-1': return [0.96, 1.04];
    default: return [1.05, 0.97];
  }
}
function styleMods(style, own, opponent) {
  const underdog = own < opponent;
  switch (style) {
    case 'Menyerang': return [1.08, 0.94];
    case 'Bertahan': return [0.92, 1.08];
    case 'Serang balik': return underdog ? [1.07, 1.03] : [0.98, 0.99];
    case 'Penguasaan bola': return underdog ? [0.97, 0.97] : [1.04, 1.04];
    default: return [1, 1];
  }
}
function tacticFactors(team, own, opponent) {
  const formation = formationMods(team.formation);
  const style = styleMods(team.style, own, opponent);
  return {
    atk: clamp(formation[0] * style[0], 0.85, 1.25),
    def: clamp(formation[1] * style[1], 0.85, 1.25),
    drain: drainFor(team.style)
  };
}
function expectedGoals(attack, defence, home) {
  return clamp(1.35 * Math.exp(0.5 * (attack - defence) / 35.0) + (home ? 0.18 : 0), 0.15, 4.8);
}
function roleWeight(group, assist) {
  if (assist) return group === 'MF' ? 1.0 : group === 'FW' ? 0.7 : group === 'DF' ? 0.35 : 0.02;
  return group === 'FW' ? 1.0 : group === 'MF' ? 0.55 : group === 'DF' ? 0.18 : 0.01;
}
function playerWeight(player, assist) {
  const ca = clamp(player.ca, 40, 400);
  const quality = assist
    ? 0.58 + (65 + 65) / 260.0 + 65 / 520.0
    : 0.52 + 65 / 145.0 + 65 / 360.0;
  return roleWeight(player.group, assist) * ca * ca * clamp(quality, 0.45, 1.55);
}
function pick(players, rng, assist, exclude) {
  const weights = players.map(player => player.key === exclude ? 0 : playerWeight(player, assist));
  const total = weights.reduce((sum, weight) => sum + weight, 0);
  if (total <= 0) return null;
  let selected = rng.next() * total;
  for (let i = 0; i < weights.length; i++) {
    selected -= weights[i];
    if (selected <= 0 && weights[i] > 0) return players[i];
  }
  for (let i = weights.length - 1; i >= 0; i--) if (weights[i] > 0) return players[i];
  return null;
}
function parsePayload(value) {
  if (value && typeof value === 'object' && !Array.isArray(value)) return value;
  if (typeof value === 'string') {
    try {
      const parsed = JSON.parse(value);
      if (parsed && typeof parsed === 'object' && !Array.isArray(parsed)) return parsed;
    } catch { /* Rejected below. */ }
  }
  throw new Error('invalid_live_event_payload');
}
function normalizeEvents(teams, rows) {
  if (!Array.isArray(rows) || rows.length > 60) throw new Error('invalid_live_event_stream');
  const states = teams.map(team => ({
    field: team.xi.map(player => player.key),
    bench: new Map(team.bench.map(player => [player.rosterKey, player])),
    used: new Set(team.xi.map(player => player.rosterKey)),
    substitutions: 0
  }));
  let previousId = 0;
  const events = [];
  for (const row of rows) {
    const id = Number(row.id), minute = Number(row.minute), side = Number(row.side), kind = String(row.kind || '');
    if (!Number.isSafeInteger(id) || id <= previousId || !Number.isInteger(minute) ||
        minute < 1 || minute > 90 || (side !== 0 && side !== 1)) {
      throw new Error('invalid_live_event_sequence');
    }
    previousId = id;
    const payload = parsePayload(row.payload);
    if (kind === 'T') {
      if (!FORMATIONS.has(payload.formation) || !STYLES.has(payload.style)) throw new Error('invalid_live_tactic_event');
      events.push({ id, minute, side, kind: 'T', formation: payload.formation, style: payload.style, payload });
      continue;
    }
    if (kind !== 'S') throw new Error('invalid_live_event_kind');
    const state = states[side];
    const outKey = String(payload.out ?? '');
    const inKey = String(payload.in ?? '');
    const incoming = state.bench.get(inKey);
    const fullOutKey = (side === 0 ? 'h:' : 'a:') + outKey;
    const fullInKey = (side === 0 ? 'h:' : 'a:') + inKey;
    if (state.substitutions >= 5 || !state.field.includes(fullOutKey) ||
        !incoming || state.used.has(inKey)) {
      throw new Error('invalid_live_substitution_event');
    }
    if (payload.g !== incoming.group || Number(payload.ca) !== incoming.ca ||
        String(payload.n ?? '?') !== incoming.name) {
      throw new Error('non_canonical_live_substitution');
    }
    state.field[state.field.indexOf(fullOutKey)] = fullInKey;
    state.used.add(inKey);
    state.substitutions++;
    events.push({ id, minute, side, kind: 'S', out: fullOutKey, incoming, payload });
  }
  return events;
}

export function simulateOnlineLiveMatch(match, eventRows) {
  const home = canonicalTeam(match?.home_team, 'h:');
  const away = canonicalTeam(match?.away_team, 'a:');
  const homeNonce = Number(match.home_team.nonce), awayNonce = Number(match.away_team.nonce);
  if (!Number.isSafeInteger(homeNonce) || homeNonce < 1 ||
      !Number.isSafeInteger(awayNonce) || awayNonce < 1) {
    throw new Error('invalid_live_match_seed');
  }
  const teams = [home, away];
  const events = normalizeEvents(teams, eventRows);
  const sides = teams.map(team => ({
    field: team.xi.map(player => player),
    since: team.xi.map(() => 0),
    used: new Set(team.xi.map(player => player.rosterKey)),
    formation: team.formation,
    style: team.style,
    substitutions: 0
  }));
  const seed = seedOf(homeNonce, awayNonce);
  const score = [0, 0];
  const goals = [];
  for (let minute = 1; minute <= 90; minute++) {
    for (const event of events) {
      if (event.minute !== minute) continue;
      const state = sides[event.side];
      if (event.kind === 'T') {
        state.formation = event.formation;
        state.style = event.style;
      } else {
        const index = state.field.findIndex(player => player.key === event.out);
        if (index < 0 || state.substitutions >= 5 || state.used.has(event.incoming.rosterKey)) {
          throw new Error('invalid_live_event_replay');
        }
        state.field[index] = event.incoming;
        state.since[index] = minute - 1;
        state.used.add(event.incoming.rosterKey);
        state.substitutions++;
      }
    }
    const strength = (state, drain) => state.field.reduce((sum, player, index) =>
      sum + clamp(player.ca, 40, 400) * (1 - fatigue(player.group, minute - 1 - state.since[index], drain)), 0
    ) / state.field.length;
    const homeDrain = drainFor(sides[0].style), awayDrain = drainFor(sides[1].style);
    const homeStrength = strength(sides[0], homeDrain);
    const awayStrength = strength(sides[1], awayDrain);
    const homeTactics = tacticFactors(sides[0], homeStrength, awayStrength);
    const awayTactics = tacticFactors(sides[1], awayStrength, homeStrength);
    const homeXg = clamp(expectedGoals(homeStrength, awayStrength, true) * homeTactics.atk / awayTactics.def, 0.15, 4.8);
    const awayXg = clamp(expectedGoals(awayStrength, homeStrength, false) * awayTactics.atk / homeTactics.def, 0.15, 4.8);
    for (let side = 0; side < 2; side++) {
      const rng = new SplitMix64(mix64(seed ^ mix64(BigInt(minute * 2 + side))));
      const xg = side === 0 ? homeXg : awayXg;
      if (rng.next() >= 1 - Math.exp(-xg / 90)) continue;
      const players = sides[side].field;
      const scorer = pick(players, rng, false, null);
      let assist = null;
      if (scorer && rng.next() < 0.72) assist = pick(players, rng, true, scorer.key);
      goals.push({
        s: side,
        m: minute,
        p: scorer?.rosterKey ?? null,
        a: assist?.rosterKey ?? null
      });
      score[side]++;
    }
  }
  return {
    engine_version: ONLINE_LIVE_ENGINE_VERSION,
    seed: seed.toString(),
    home_score: score[0],
    away_score: score[1],
    goals
  };
}

function sha256(value) {
  return createHash('sha256').update(value, 'utf8').digest('hex');
}
export function createOnlineMatchAttestation({ matchId, match, eventRows, result, signingKey, signingKeyId = 'online-result-hmac-v1' }) {
  if (typeof matchId !== 'string' || !/^[0-9a-f-]{36}$/i.test(matchId)) throw new TypeError('invalid_match_id');
  if (!Buffer.isBuffer(signingKey) || signingKey.length < 32) throw new TypeError('online_result_signing_key_invalid');
  if (typeof signingKeyId !== 'string' || !/^[a-zA-Z0-9._-]{1,64}$/.test(signingKeyId)) throw new TypeError('online_result_signing_key_id_invalid');
  const teamSnapshotSha256 = sha256(canonicalJson({
    home_team: match.home_team,
    away_team: match.away_team
  }));
  const eventLog = eventRows.map(row => ({
    id: String(row.id),
    minute: Number(row.minute),
    side: Number(row.side),
    kind: String(row.kind),
    payload: parsePayload(row.payload)
  }));
  const eventLogSha256 = sha256(canonicalJson(eventLog));
  const payload = {
    format: 'keeyx-online-match-result',
    protocol_version: 1,
    signature_key_id: signingKeyId,
    match_id: matchId,
    engine_version: result.engine_version,
    seed: result.seed,
    team_snapshot_sha256: teamSnapshotSha256,
    event_log_sha256: eventLogSha256,
    home_score: result.home_score,
    away_score: result.away_score,
    goals: result.goals
  };
  const payloadCanonical = canonicalJson(payload);
  const resultSha256 = sha256(payloadCanonical);
  const signature = createHmac('sha256', signingKey).update(DOMAIN).update(payloadCanonical, 'utf8').digest('base64');
  return {
    protocolVersion: 1,
    engineVersion: result.engine_version,
    seed: result.seed,
    homeScore: result.home_score,
    awayScore: result.away_score,
    goals: result.goals,
    teamSnapshotSha256,
    eventLogSha256,
    payloadCanonical,
    resultSha256,
    signatureAlgorithm: 'HMAC-SHA256',
    signatureKeyId: signingKeyId,
    signatureBase64: signature
  };
}
export function verifyOnlineMatchAttestation(attestation, signingKey, expectedKeyId = null) {
  if (!attestation || typeof attestation.payloadCanonical !== 'string' ||
      typeof attestation.signatureBase64 !== 'string' ||
      !Buffer.isBuffer(signingKey) || signingKey.length < 32) return false;
  let payload;
  try {
    payload = JSON.parse(attestation.payloadCanonical);
  } catch {
    return false;
  }
  if (!payload || typeof payload !== 'object' || Array.isArray(payload)) return false;
  if (expectedKeyId !== null && payload.signature_key_id !== expectedKeyId) return false;
  const expected = createHmac('sha256', signingKey).update(DOMAIN).update(attestation.payloadCanonical, 'utf8').digest();
  const supplied = Buffer.from(attestation.signatureBase64, 'base64');
  return supplied.length === expected.length && timingSafeEqual(supplied, expected) &&
    sha256(attestation.payloadCanonical) === attestation.resultSha256;
}
