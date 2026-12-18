/**
 * KeeyX-owned player vocabulary and canonical model.
 *
 * This module accepts already-authorized, semantically normalized player data.
 * It deliberately does not parse proprietary save/database formats or scrape
 * third-party catalogues. Source-specific adapters require an authorized feed.
 */

export const PLAYER_ATTRIBUTE_KEYS = Object.freeze([
  'pace', 'control', 'vision', 'precision', 'finishing',
  'defence', 'strength', 'stamina', 'agility', 'awareness'
]);

export const PLAYER_SKILLS = Object.freeze({
  quick_release: Object.freeze({ name: 'Quick Release', category: 'technique' }),
  close_control: Object.freeze({ name: 'Close Control', category: 'technique' }),
  long_ranger: Object.freeze({ name: 'Long Ranger', category: 'shooting' }),
  aerial_command: Object.freeze({ name: 'Aerial Command', category: 'physical' }),
  intercept_master: Object.freeze({ name: 'Intercept Master', category: 'defending' }),
  creative_pass: Object.freeze({ name: 'Creative Pass', category: 'passing' }),
  pressure_resistant: Object.freeze({ name: 'Pressure Resistant', category: 'mentality' }),
  clinical_touch: Object.freeze({ name: 'Clinical Touch', category: 'shooting' })
});

const clampRating = value => {
  const number = Number(value);
  if (!Number.isFinite(number)) return null;
  return Math.max(1, Math.min(99, Math.round(number)));
};

function cleanText(value, max = 80) {
  if (typeof value !== 'string') return '';
  return value.normalize('NFKC').trim().slice(0, max);
}

/**
 * Convert a neutral, authorized player record to the KeeyX domain model.
 * Expected input fields are semantic names, never source-specific array offsets.
 */
export function normalizeKeeyXPlayer(input) {
  if (!input || typeof input !== 'object' || Array.isArray(input)) {
    return { ok: false, reason: 'player_record_invalid' };
  }

  const name = cleanText(input.name, 100);
  if (!name) return { ok: false, reason: 'player_name_missing' };

  const attributes = {};
  for (const key of PLAYER_ATTRIBUTE_KEYS) {
    const value = clampRating(input.attributes?.[key]);
    if (value === null) return { ok: false, reason: 'player_attribute_invalid', field: key };
    attributes[key] = value;
  }

  const skills = [...new Set(
    (Array.isArray(input.skills) ? input.skills : [])
      .filter(skill => typeof skill === 'string' && Object.hasOwn(PLAYER_SKILLS, skill))
  )].sort();

  const age = Number(input.age);
  if (!Number.isInteger(age) || age < 15 || age > 60) {
    return { ok: false, reason: 'player_age_invalid' };
  }

  return {
    ok: true,
    player: {
      player_id: cleanText(input.player_id, 160),
      name,
      nationality: cleanText(input.nationality, 60),
      age,
      height_cm: Number.isInteger(input.height_cm) && input.height_cm >= 130 && input.height_cm <= 230
        ? input.height_cm : null,
      preferred_foot: ['left', 'right', 'both'].includes(input.preferred_foot)
        ? input.preferred_foot : 'right',
      positions: [...new Set((Array.isArray(input.positions) ? input.positions : [])
        .filter(position => typeof position === 'string')
        .map(position => cleanText(position, 4).toUpperCase())
        .filter(position => /^[A-Z]{2,4}$/.test(position)))].slice(0, 5),
      attributes,
      skills,
      statistics: {
        appearances: 0,
        goals: 0,
        assists: 0,
        yellow_cards: 0,
        red_cards: 0,
        average_rating: null
      }
    }
  };
}

export function isKeeyXSkill(skillId) {
  return typeof skillId === 'string' && Object.hasOwn(PLAYER_SKILLS, skillId);
}
