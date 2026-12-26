import { ONLINE_LIVE_ENGINE_VERSION } from './online-live-engine.mjs';

const U64_GAMMA = 0x9E3779B97F4A7C15n;
const U64_M1 = 0xBF58476D1CE4E5B9n;
const U64_M2 = 0x94D049BB133111EBn;
const GROUPS = new Set(['GK', 'DF', 'MF', 'FW']);
const FORMATIONS = new Set(['4-3-3', '4-4-2', '4-2-3-1', '3-5-2', '5-3-2', '4-5-1']);
const STYLES = new Set(['Seimbang', 'Menyerang', 'Bertahan', 'Serang balik', 'Penguasaan bola']);
export const ONLINE_MATCH_ENGINE_VERSION = 'keeyx-poisson-v1';

const u64 = value => BigInt.asUintN(64, value);
function mix64(value) {
  let z = u64(BigInt(value) + U64_GAMMA);
  z = u64((z ^ (z >> 30n)) * U64_M1);
  z = u64((z ^ (z >> 27n)) * U64_M2);
  return u64(z ^ (z >> 31n));
}
function seedOf(homeNonce, awayNonce) {
  return BigInt.asIntN(64, mix64(u64(homeNonce) ^ mix64(u64(awayNonce))));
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
const clamp = (v, min, max) => Math.max(min, Math.min(max, v));
const safeCa = v => Number.isFinite(v) ? clamp(v, 40, 400) : 120;
function canonicalPlayer(player, prefix) {
  if (!player || typeof player !== 'object' || typeof player.k !== 'string' ||
      !/^[\w.:-]{1,220}$/.test(player.k) || !GROUPS.has(player.g)) {
    throw new Error('invalid_match_roster');
  }
  const ca = Number(player.ca);
  if (!Number.isFinite(ca) || ca < 1 || ca > 200) throw new Error('invalid_match_roster');
  return {
    key: prefix + player.k,
    rosterKey: player.k,
    group: player.g,
    ca: Math.round(ca),
    name: String(player.n ?? '?').replace(/[\x00-\x1f]/g, ' ').trim().slice(0, 40) || '?'
  };
}
function canonicalTeam(raw, prefix) {
  if (!raw || !Array.isArray(raw.xi) || raw.xi.length !== 11 ||
      !Array.isArray(raw.bench) || raw.bench.length !== 13) throw new Error('invalid_match_roster');
  const xi = raw.xi.map(p => canonicalPlayer(p, prefix));
  const bench = raw.bench.map(p => canonicalPlayer(p, prefix));
  const keys = new Set();
  for (const p of [...xi, ...bench]) {
    if (keys.has(p.rosterKey)) throw new Error('duplicate_match_roster_player');
    keys.add(p.rosterKey);
  }
  let tactics = null;
  if (raw.t && typeof raw.t === 'object') {
    const formation = FORMATIONS.has(raw.t.f) ? raw.t.f : '4-3-3';
    const style = STYLES.has(raw.t.s) ? raw.t.s : 'Seimbang';
    const benchByKey = new Map(bench.map(p => [p.rosterKey, p]));
    const field = new Set(xi.map(p => p.rosterKey));
    const usedIn = new Set();
    const usedOut = new Set();
    const subs = [];
    const rows = Array.isArray(raw.t.subs) ? raw.t.subs.slice(0, 5) : [];
    for (const row of rows) {
      const out = String(row?.out ?? '');
      const incomingKey = String(row?.in?.k ?? '');
      const incoming = benchByKey.get(incomingKey);
      const minute = Number(row?.m);
      if (!Number.isInteger(minute) || minute < 1 || minute > 89 ||
          !field.has(out) || !incoming || usedOut.has(out) || usedIn.has(incomingKey)) {
        throw new Error('invalid_match_substitution_plan');
      }
      // Stored team.t.subs is already server-canonicalized by sanitizeTeam.
      if (row.in.g !== incoming.group || Math.round(Number(row.in.ca)) !== incoming.ca ||
          String(row.in.n ?? '?') !== incoming.name) {
        throw new Error('non_canonical_match_substitution');
      }
      field.delete(out);
      field.add(incomingKey);
      usedOut.add(out);
      usedIn.add(incomingKey);
      subs.push({ minute, outKey: prefix + out, incoming });
    }
    tactics = { formation, style, subs, fitness: 1.0 };
    tactics.fitness = staminaFitness(xi, bench, subs, drainFor(style));
  }
  return { xi, bench, tactics };
}
function perMinute(group) {
  if (group === 'GK') return 0.0003;
  if (group === 'DF') return 0.0019;
  if (group === 'FW') return 0.0023;
  return 0.0028;
}
function fatigue(group, minutes, drain) {
  return Math.min(0.25, perMinute(group) * drain * Math.max(0, minutes));
}
function drainFor(style) {
  if (style === 'Menyerang') return 1.10;
  if (style === 'Penguasaan bola') return 1.05;
  if (style === 'Bertahan') return 0.92;
  return 1.0;
}
function autoPlan(xi, bench) {
  const candidates = xi.filter(p => p.group !== 'GK').slice();
  const pool = bench.slice();
  candidates.sort((a, b) => {
    const difference = perMinute(b.group) - perMinute(a.group);
    return difference !== 0 ? difference : a.ca - b.ca;
  });
  const minutes = [65, 75, 85];
  const out = [];
  for (let i = 0; i < minutes.length && i < candidates.length; i++) {
    const outgoing = candidates[i];
    let best = null;
    for (const player of pool) {
      if (player.group === 'GK') continue;
      const same = player.group === outgoing.group;
      const bestSame = best !== null && best.group === outgoing.group;
      if (best === null || (same && !bestSame) || (same === bestSame && player.ca > best.ca)) best = player;
    }
    if (!best) break;
    pool.splice(pool.indexOf(best), 1);
    out.push({ minute: minutes[i], outKey: outgoing.key, incoming: best });
  }
  return out;
}
function staminaRatio(xi, subs, drain) {
  const mean = xi.reduce((sum, p) => sum + safeCa(p.ca), 0) / xi.length;
  let total = 0;
  for (const player of xi) {
    let sub = null;
    for (const candidate of subs) {
      if (candidate.outKey === player.key && (!sub || candidate.minute < sub.minute)) sub = candidate;
    }
    for (let minute = 0; minute < 90; minute++) {
      if (sub && minute >= sub.minute) {
        total += safeCa(sub.incoming.ca) *
          (1 - fatigue(sub.incoming.group, minute - sub.minute, drain));
      } else {
        total += safeCa(player.ca) * (1 - fatigue(player.group, minute, drain));
      }
    }
  }
  return total / (90.0 * xi.length * mean);
}
function staminaFitness(xi, bench, plan, drain) {
  if (!xi.length) return 1.0;
  const automatic = autoPlan(xi, bench);
  const baseline = staminaRatio(xi, automatic, 1.0);
  const ownPlan = staminaRatio(xi, plan.length ? plan : automatic, drain);
  return clamp(1 + 3.0 * (ownPlan / baseline - 1), 0.95, 1.05);
}
function teamStrength(players) {
  const values = players.map(p => safeCa(p.ca)).sort((a, b) => b - a).slice(0, 11);
  return values.reduce((sum, value) => sum + value, 0) / values.length;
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
function tacticsAtk(tactics, own, opponent) {
  const f = formationMods(tactics.formation), s = styleMods(tactics.style, own, opponent);
  return clamp(f[0] * s[0], 0.85, 1.25); // Online manager coach bonus is always zero.
}
function tacticsDef(tactics, own, opponent) {
  const f = formationMods(tactics.formation), s = styleMods(tactics.style, own, opponent);
  return clamp(f[1] * s[1], 0.85, 1.25);
}
function expectedGoals(attack, defence, home) {
  return clamp(1.35 * Math.exp(0.5 * (attack - defence) / 35.0) + (home ? 0.18 : 0), 0.15, 4.8);
}
function poisson(lambda, rng) {
  const limit = Math.exp(-lambda);
  let product = 1, count = 0;
  do {
    count++;
    product *= rng.next();
  } while (product > limit && count < 15);
  return count - 1;
}
function scoreWeight(group) {
  if (group === 'FW') return 1.0;
  if (group === 'MF') return 0.55;
  if (group === 'DF') return 0.18;
  return 0.01;
}
function assistWeight(group) {
  if (group === 'MF') return 1.0;
  if (group === 'FW') return 0.7;
  if (group === 'DF') return 0.35;
  return 0.02;
}
function playerWeight(player, assist) {
  // sanitizeTeam() strips client profiles, so MatchPlayerProfile.EMPTY is used on both peers:
  // ability fallback values are all 65, skills and play styles are empty/zero.
  const quality = assist
    ? 0.58 + (65 + 65) / 260.0 + 65 / 520.0
    : 0.52 + 65 / 145.0 + 65 / 360.0;
  return (assist ? assistWeight(player.group) : scoreWeight(player.group)) *
    safeCa(player.ca) * safeCa(player.ca) * clamp(quality, 0.45, 1.55);
}
function pick(players, rng, assist, exclude) {
  const weights = players.map(p => p.key === exclude ? 0 : playerWeight(p, assist));
  const total = weights.reduce((sum, value) => sum + value, 0);
  if (total <= 0) return null;
  let selected = rng.next() * total;
  for (let i = 0; i < weights.length; i++) {
    selected -= weights[i];
    if (selected <= 0 && weights[i] > 0) return players[i];
  }
  for (let i = weights.length - 1; i >= 0; i--) if (weights[i] > 0) return players[i];
  return null;
}
function lineupAt(xi, subs, minute) {
  if (!subs.length) return xi;
  const out = xi.slice();
  const ordered = subs.slice().sort((a, b) => a.minute - b.minute);
  for (const sub of ordered) {
    if (sub.minute > minute) break;
    const index = out.findIndex(p => p.key === sub.outKey);
    if (index >= 0) out[index] = sub.incoming;
  }
  return out;
}
export function simulateOnlineMatch(match) {
  const home = canonicalTeam(match?.home_team, 'h:');
  const away = canonicalTeam(match?.away_team, 'a:');
  const homeNonce = Number(match?.home_team?.nonce), awayNonce = Number(match?.away_team?.nonce);
  if (!Number.isSafeInteger(homeNonce) || homeNonce < 1 ||
      !Number.isSafeInteger(awayNonce) || awayNonce < 1 ||
      homeNonce > 2 ** 48 || awayNonce > 2 ** 48) {
    throw new Error('invalid_match_seed');
  }
  let homeStrength = teamStrength(home.xi); // Server-canonicalized profile is neutral (factor 1.0).
  let awayStrength = teamStrength(away.xi);
  let homeXg = expectedGoals(homeStrength, awayStrength, true);
  let awayXg = expectedGoals(awayStrength, homeStrength, false);
  if (home.tactics) homeStrength *= clamp(home.tactics.fitness, 0.70, 1.15);
  if (away.tactics) awayStrength *= clamp(away.tactics.fitness, 0.70, 1.15);
  if (home.tactics || away.tactics) {
    homeXg = expectedGoals(homeStrength, awayStrength, true);
    awayXg = expectedGoals(awayStrength, homeStrength, false);
  }
  if (home.tactics) {
    homeXg *= tacticsAtk(home.tactics, homeStrength, awayStrength);
    awayXg /= tacticsDef(home.tactics, homeStrength, awayStrength);
  }
  if (away.tactics) {
    awayXg *= tacticsAtk(away.tactics, awayStrength, homeStrength);
    homeXg /= tacticsDef(away.tactics, awayStrength, homeStrength);
  }
  if (home.tactics || away.tactics) {
    homeXg = clamp(homeXg, 0.15, 4.8);
    awayXg = clamp(awayXg, 0.15, 4.8);
  }

  const seed = seedOf(BigInt(homeNonce), BigInt(awayNonce));
  const rng = new SplitMix64(seed);
  const homeGoals = poisson(homeXg, rng);
  const awayGoals = poisson(awayXg, rng);
  const goals = [];
  for (let side = 0; side < 2; side++) {
    const team = side === 0 ? home : away;
    const tactics = team.tactics;
    const count = side === 0 ? homeGoals : awayGoals;
    for (let i = 0; i < count; i++) {
      const minute = 1 + Math.floor(rng.next() * 90);
      const pool = tactics && tactics.subs.length
        ? lineupAt(team.xi, tactics.subs, minute)
        : team.xi;
      const scorer = pick(pool, rng, false, null);
      let assist = null;
      if (scorer && rng.next() < 0.72) assist = pick(pool, rng, true, scorer.key);
      goals.push({
        s: side,
        m: minute,
        p: scorer?.rosterKey ?? null,
        a: assist?.rosterKey ?? null
      });
    }
  }
  goals.sort((a, b) => a.m - b.m);
  return {
    engine_version: ONLINE_MATCH_ENGINE_VERSION,
    seed: seed.toString(),
    home_score: homeGoals,
    away_score: awayGoals,
    home_xg: homeXg,
    away_xg: awayXg,
    goals
  };
}
