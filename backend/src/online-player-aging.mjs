const AGE_INDEX = 46;
const ABILITY_START = 14;
const ABILITY_END = 40;

function declineForAge(age) {
  if (age >= 36) return 3;
  if (age >= 33) return 2;
  if (age >= 30) return 1;
  return 0;
}

/**
 * Advances one server-owned roster snapshot by exactly one completed season.
 * The save's parameters[46] is age; parameters[14..40] are player abilities.
 * Returns a fresh object and never mutates the input snapshot.
 */
export function ageRosterForNextSeason(roster) {
  if (!Array.isArray(roster)) throw new TypeError('roster must be an array');
  return roster.map((entry) => {
    if (!entry || typeof entry !== 'object' || !entry.player || typeof entry.player !== 'object') {
      throw new TypeError('invalid roster player');
    }
    const player = structuredClone(entry.player);
    const parameters = player.parameters;
    if (!Array.isArray(parameters) || parameters.length <= AGE_INDEX ||
        !Number.isInteger(parameters[AGE_INDEX]) || parameters[AGE_INDEX] < 15 ||
        parameters[AGE_INDEX] > 100) {
      throw new TypeError('player age missing or invalid in parameters[46]');
    }
    const currentAge = parameters[AGE_INDEX];
    const decline = declineForAge(currentAge);
    parameters[AGE_INDEX] = currentAge + 1;
    if (decline) {
      if (Number.isFinite(player._overall) && player._overall > 0) player._overall = Math.max(1, player._overall - decline);
      for (let i = ABILITY_START; i <= ABILITY_END; i++) {
        if (Number.isFinite(parameters[i])) parameters[i] = Math.max(0, parameters[i] - decline);
      }
    }
    return { ...entry, player };
  });
}

export const PLAYER_AGING_RULES = Object.freeze({
  ageIndex: AGE_INDEX,
  abilityRange: Object.freeze([ABILITY_START, ABILITY_END]),
  declineByAge: Object.freeze({ under30: 0, age30to32: 1, age33to35: 2, age36plus: 3 }),
});
