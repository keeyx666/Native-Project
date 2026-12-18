const MAX_ATTRIBUTE = 99;
const MIN_ATTRIBUTE = 1;
const clamp = (value, min, max) => Math.max(min, Math.min(max, value));

/**
 * Apply one server-calculated Online career season to a canonical player.
 * Performance is supplied by trusted persisted match statistics, never by the client.
 * Expected player shape: { age, potential, attributes: { [name]: number } }.
 */
export function developOnlinePlayerSeason(player, performance = {}) {
  if (!player || typeof player !== 'object' || Array.isArray(player)) throw new TypeError('player invalid');
  const age = Number(player.age);
  const potential = Number(player.potential);
  const attributes = player.attributes;
  if (!Number.isInteger(age) || age < 15 || age > 55 ||
      !Number.isFinite(potential) || potential < 1 || potential > 99 ||
      !attributes || typeof attributes !== 'object' || Array.isArray(attributes)) {
    throw new TypeError('canonical player development data invalid');
  }
  const keys = Object.keys(attributes);
  if (!keys.length || keys.length > 100 || keys.some(key =>
      !key || key.length > 64 || !Number.isFinite(Number(attributes[key])) ||
      Number(attributes[key]) < MIN_ATTRIBUTE || Number(attributes[key]) > MAX_ATTRIBUTE)) {
    throw new TypeError('player attributes invalid');
  }
  const matches = Number(performance.matches ?? 0);
  const averageRating = Number(performance.average_rating ?? 0);
  if (!Number.isInteger(matches) || matches < 0 || matches > 100 ||
      !Number.isFinite(averageRating) || averageRating < 0 || averageRating > 10) {
    throw new TypeError('trusted season performance invalid');
  }

  const nextAge = Math.min(55, age + 1);
  const nextAttributes = {};
  let improved = 0, declined = 0;
  const eligible = matches >= 5 && averageRating >= 6.5 && age < 30 && potential > 1;
  const decline = age >= 34;
  for (const key of keys) {
    const current = Number(attributes[key]);
    let next = current;
    if (eligible && current < potential) {
      next = Math.min(potential, current + 1);
      if (next > current) improved++;
    } else if (decline && current > 1) {
      next = current - 1;
      declined++;
    }
    nextAttributes[key] = clamp(next, MIN_ATTRIBUTE, MAX_ATTRIBUTE);
  }
  return {
    player: { ...structuredClone(player), age: nextAge, attributes: nextAttributes },
    development: {
      age_before: age, age_after: nextAge, matches,
      average_rating: averageRating,
      improved_attributes: improved, declined_attributes: declined
    }
  };
}

/** Stable player identity for season snapshots; never use a mutable display name. */
export function onlinePlayerIdentity(player) {
  if (!player || typeof player.card_id !== 'string' || typeof player.serial_id !== 'string' ||
      !/^[A-Za-z0-9._:-]{1,160}$/.test(player.card_id) || !/^\\d{1,20}$/.test(player.serial_id)) {
    throw new TypeError('player identity invalid');
  }
  return `${player.card_id}:${player.serial_id}`;
}
