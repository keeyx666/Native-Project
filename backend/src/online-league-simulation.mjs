/**
 * Deterministic server-side result generator for scheduled league fixtures.
 * Strength is calculated only from canonical player attributes in roster snapshots.
 * The fixture ID seeds the random stream, so retries always produce the same score.
 */
function playerStrength(entry) {
  const player = entry?.player;
  if (!player || typeof player !== 'object') return null;
  if (Number.isFinite(player._overall) && player._overall > 0) {
    return Math.max(1, Math.min(120, player._overall));
  }
  const values = Array.isArray(player.parameters) ? player.parameters.slice(14, 41).filter(Number.isFinite) : [];
  if (values.length < 10) return null;
  return values.reduce((sum, value) => sum + Math.max(0, Math.min(120, value)), 0) / values.length;
}

function rosterStrength(roster) {
  if (!Array.isArray(roster) || roster.length < 11) throw new TypeError('invalid_official_roster');
  const strengths = roster.map(playerStrength).filter(Number.isFinite).sort((a, b) => b - a).slice(0, 18);
  if (strengths.length < 11) throw new TypeError('canonical_player_strength_missing');
  return strengths.reduce((sum, value) => sum + value, 0) / strengths.length;
}

function seededRandom(seed) {
  let state = hashSeed(seed) || 1;
  return () => {
    state = (state + 0x6D2B79F5) | 0;
    let t = state;
    t = Math.imul(t ^ (t >>> 15), t | 1);
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}
function hashSeed(value) {
  const s = String(value);
  let h = 0x811c9dc5;
  for (let i = 0; i < s.length; i++) { h ^= s.charCodeAt(i); h = Math.imul(h, 0x01000193); }
  return h >>> 0;
}
function poisson(lambda, random) {
  const limit = Math.exp(-Math.max(0.05, Math.min(4.5, lambda)));
  let product = 1, count = 0;
  do { count++; product *= random(); } while (product > limit && count < 8);
  return count - 1;
}

/** Return a stable score for the same fixture ID and server-owned roster snapshots. */
export function simulateScheduledFixture(fixture) {
  if (!fixture || !fixture.id) throw new TypeError('fixture_id_required');
  const home = rosterStrength(fixture.home_roster);
  const away = rosterStrength(fixture.away_roster);
  const random = seededRandom(fixture.id);
  const relative = Math.max(-0.8, Math.min(0.8, (home - away) / 35));
  const homeExpected = 1.35 + relative * 0.85 + 0.18;
  const awayExpected = 1.25 - relative * 0.85;
  return {
    home_score: poisson(homeExpected, random),
    away_score: poisson(awayExpected, random),
    home_strength: Number(home.toFixed(2)),
    away_strength: Number(away.toFixed(2)),
    source: 'server_simulation'
  };
}
