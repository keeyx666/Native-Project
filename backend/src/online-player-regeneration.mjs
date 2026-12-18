const MIN_INTERVAL = 5;
const MAX_INTERVAL = 6;

function hashSeed(value) {
  const text = String(value);
  let hash = 0x811c9dc5;
  for (let i = 0; i < text.length; i++) { hash ^= text.charCodeAt(i); hash = Math.imul(hash, 0x01000193); }
  return hash >>> 0;
}

/** Stable five- or six-season gap shared by all server instances. */
export function regenerationIntervalForCycle(cycleNo) {
  if (!Number.isInteger(cycleNo) || cycleNo < 1) throw new TypeError('cycle number must be a positive integer');
  return MIN_INTERVAL + (hashSeed('keeyx-regeneration:' + cycleNo) % 2);
}

/** Returns true only after the full interval since the previous regeneration. */
export function isPlayerRegenerationDue(currentSeason, lastRegenerationSeason, cycleNo = 1) {
  if (!Number.isInteger(currentSeason) || currentSeason < 1) throw new TypeError('current season must be a positive integer');
  if (lastRegenerationSeason == null) return currentSeason >= regenerationIntervalForCycle(cycleNo);
  if (!Number.isInteger(lastRegenerationSeason) || lastRegenerationSeason < 1 || lastRegenerationSeason >= currentSeason) return false;
  return currentSeason - lastRegenerationSeason >= regenerationIntervalForCycle(cycleNo);
}

/**
 * Select a small deterministic batch from a verified source catalog.
 * The caller must assign new player/instance IDs and archive retired identities.
 */
export function selectRegenerationNames(candidates, { cycleNo, limit = 1, usedNames = [] } = {}) {
  if (!Array.isArray(candidates)) throw new TypeError('candidate catalog must be an array');
  if (!Number.isInteger(cycleNo) || cycleNo < 1) throw new TypeError('cycle number must be positive');
  if (!Number.isInteger(limit) || limit < 1 || limit > 20) throw new TypeError('limit must be between 1 and 20');
  const used = new Set(usedNames.map(normalizeName).filter(Boolean));
  const unique = new Map();
  for (const candidate of candidates) {
    if (!candidate || typeof candidate.name !== 'string' || !candidate.name.trim()) continue;
    const key = normalizeName(candidate.name);
    if (!key || used.has(key) || unique.has(key)) continue;
    unique.set(key, { ...candidate, name: candidate.name.trim() });
  }
  return [...unique.entries()]
    .sort(([a], [b]) => hashSeed(cycleNo + ':' + a) - hashSeed(cycleNo + ':' + b) || a.localeCompare(b))
    .slice(0, limit).map(([, candidate]) => structuredClone(candidate));
}

function normalizeName(value) { return String(value ?? '').normalize('NFKC').trim().toLocaleLowerCase('en'); }

export const PLAYER_REGENERATION_RULES = Object.freeze({
  minimumIntervalSeasons: MIN_INTERVAL, maximumIntervalSeasons: MAX_INTERVAL, defaultNamesPerCycle: 1,
  includeActivePlayers: true, includeLegends: true, sameDisplayNameAllowed: true,
  playerIdMustBeNew: true, retiredPlayerRemainsArchived: true
});
