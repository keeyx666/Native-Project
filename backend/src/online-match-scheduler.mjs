const SLOTS = Object.freeze([
  { label: '09:00', hourUtc: 2 },
  { label: '16:00', hourUtc: 9 },
  { label: '19:00', hourUtc: 12 }
]);

/**
 * Assign one round (10 fixtures for a 20-club pool) to one WIB calendar day.
 * Four/three/three fixtures use the three published kick-off slots. Each club
 * appears exactly once in a round, so no club is scheduled twice that day.
 */
export function scheduleRoundInWib(roundFixtures, date, roundNo) {
  if (!Array.isArray(roundFixtures) || roundFixtures.length < 1 || roundFixtures.length > 10 ||
      !Number.isInteger(roundNo) || roundNo < 1 || !/^[0-9]{4}-[0-9]{2}-[0-9]{2}$/.test(date)) {
    throw new TypeError('round schedule invalid');
  }
  const [year, month, day] = date.split('-').map(Number);
  const calendar = new Date(Date.UTC(year, month - 1, day));
  if (calendar.getUTCFullYear() !== year || calendar.getUTCMonth() !== month - 1 || calendar.getUTCDate() !== day) {
    throw new TypeError('calendar date invalid');
  }
  const seen = new Set();
  return roundFixtures.map((fixture, index) => {
    if (!fixture || !/^[1-9][0-9]*$/.test(String(fixture.home)) ||
        !/^[1-9][0-9]*$/.test(String(fixture.away)) || String(fixture.home) === String(fixture.away)) {
      throw new TypeError('fixture invalid');
    }
    if (seen.has(String(fixture.home)) || seen.has(String(fixture.away))) throw new TypeError('club scheduled more than once in round');
    seen.add(String(fixture.home)); seen.add(String(fixture.away));
    const slotIndex = Math.min(2, Math.floor(index * 3 / roundFixtures.length));
    const slot = SLOTS[slotIndex];
    const kickoff = new Date(Date.UTC(year, month - 1, day, slot.hourUtc));
    return {
      round_no: roundNo,
      home: String(fixture.home),
      away: String(fixture.away),
      kickoff_at: kickoff.toISOString(),
      kickoff_wib: slot.label,
      timezone: 'Asia/Jakarta'
    };
  });
}

export function scheduleSeasonRounds(rounds, firstDate) {
  if (!Array.isArray(rounds) || rounds.length < 1) throw new TypeError('rounds invalid');
  const [year, month, day] = String(firstDate).split('-').map(Number);
  const start = new Date(Date.UTC(year, month - 1, day));
  if (!Number.isFinite(start.getTime()) || start.toISOString().slice(0, 10) !== firstDate) throw new TypeError('start date invalid');
  return rounds.flatMap((fixtures, index) => {
    const date = new Date(start.getTime() + index * 86400000).toISOString().slice(0, 10);
    return scheduleRoundInWib(fixtures, date, index + 1);
  });
}

export const ONLINE_KICKOFF_SLOTS_WIB = Object.freeze(['09:00', '16:00', '19:00']);

export function wibDateAfter(days = 1, now = new Date()) {
  if (!Number.isInteger(days) || days < 0 || !(now instanceof Date) || !Number.isFinite(now.getTime())) {
    throw new TypeError('date offset invalid');
  }
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Jakarta', year: 'numeric', month: '2-digit', day: '2-digit'
  }).formatToParts(now);
  const values = Object.fromEntries(parts.map(part => [part.type, part.value]));
  const base = new Date(Date.UTC(Number(values.year), Number(values.month)-1, Number(values.day) + days));
  return base.toISOString().slice(0,10);
}

/** Return the next Monday in Asia/Jakarta; an existing Monday is retained only when explicitly requested. */
export function nextMondayWibDate(now = new Date(), includeToday = false) {
  if (!(now instanceof Date) || !Number.isFinite(now.getTime())) throw new TypeError('current date invalid');
  const today = wibDateAfter(0, now);
  const [year, month, day] = today.split('-').map(Number);
  const weekday = new Date(Date.UTC(year, month - 1, day)).getUTCDay();
  const daysUntilMonday = (8 - weekday) % 7;
  const offset = daysUntilMonday === 0 && !includeToday ? 7 : daysUntilMonday;
  return new Date(Date.UTC(year, month - 1, day + offset)).toISOString().slice(0, 10);
}
