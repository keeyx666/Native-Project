export const LEAGUE_KICKOFF_HOURS_WIB = Object.freeze([9, 16, 19]);

const LEAGUE_CODE_ALPHABET = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';

export function makeLeagueCode(bytes) {
  if (!Buffer.isBuffer(bytes) || bytes.length < 8) {
    throw new TypeError('league code requires at least 8 random bytes');
  }
  let value = 0n;
  for (const byte of bytes) value = (value << 8n) | BigInt(byte);
  let code = '';
  for (let i = 0; i < 12; i++) {
    code = LEAGUE_CODE_ALPHABET[Number(value & 31n)] + code;
    value >>= 5n;
  }
  return code;
}

export function initialDivisionForNewEntrant() {
  // Every first-time club starts at the bottom; only season results move divisions.
  return 10;
}
export function systemLeagueName(division, poolNo) {
  if (!Number.isInteger(division) || division < 1 || division > 10 || !Number.isInteger(poolNo) || poolNo < 1)
    throw new TypeError('league coordinates invalid');
  return `KeeyX Division ${division} - League ${poolNo}`;
}
export function buildRoundRobinFixtures(accountIds) {
  if (!Array.isArray(accountIds) || accountIds.length !== 20 ||
      accountIds.some(id => typeof id !== 'string' || !/^(?:[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}|[1-9][0-9]*)$/i.test(id)) ||
      new Set(accountIds).size !== accountIds.length) throw new TypeError('league must contain 20 unique accounts');
  const ring=[...accountIds], firstLeg=[];
  for(let round=0;round<ring.length-1;round++) {
    const fixtures=[];
    for(let i=0;i<ring.length/2;i++) {
      let home=ring[i], away=ring[ring.length-1-i];
      if ((round+i)%2) [home,away]=[away,home];
      fixtures.push({home,away});
    }
    firstLeg.push(fixtures);
    const fixed=ring[0], tail=ring.slice(1);
    tail.unshift(tail.pop());
    ring.splice(0,ring.length,fixed,...tail);
  }
  const secondLeg=firstLeg.map(fixtures=>fixtures.map(({home,away})=>({home:away,away:home})));
  return [...firstLeg,...secondLeg];
}

export function classifyLeagueMovement(position, division) {
  if (!Number.isInteger(position) || position < 1 || position > 20 ||
      !Number.isInteger(division) || division < 1 || division > 10) throw new TypeError('position/division invalid');
  if (division > 1 && position <= 3) return 'promotion_candidate';
  if (division < 10 && position >= 18) return 'relegation_candidate';
  return 'stay';
}

export function nextDivisionForMovement(division, movement) {
  if (!Number.isInteger(division) || division < 1 || division > 10 ||
      !['promotion_candidate','relegation_candidate','stay'].includes(movement)) throw new TypeError('movement invalid');
  if (movement==='promotion_candidate') {
    if (division===1) throw new TypeError('top division cannot promote');
    return division-1;
  }
  if (movement==='relegation_candidate') {
    if (division===10) throw new TypeError('bottom division cannot relegate');
    return division+1;
  }
  return division;
}

export function seasonRewardPoints(position, movement) {
  if (!Number.isInteger(position) || position < 1 || position > 20 ||
      !['promotion_candidate','relegation_candidate','stay'].includes(movement)) throw new TypeError('season award invalid');
  const placement = position===1?100:position===2?75:position===3?50:10;
  return placement + (movement==='promotion_candidate'?30:0);
}

/**
 * Distributes the 38 league rounds across a 14-day season:
 * 3 rounds/day for days 1-10, then 2 rounds/day for days 11-14.
 * Returns zero-based day and slot within that day.
 */
export function scheduleLeagueRound(roundNo) {
  if (!Number.isInteger(roundNo) || roundNo < 1 || roundNo > 38) {
    throw new TypeError('round number must be between 1 and 38');
  }
  if (roundNo <= 30) return { day: Math.floor((roundNo - 1) / 3), slot: (roundNo - 1) % 3 };
  return { day: 10 + Math.floor((roundNo - 31) / 2), slot: (roundNo - 31) % 2 };
}


/** Map each of the 38 rounds to the fixed WIB kick-off slots. */
export function scheduleLeagueKickoffWib(roundNo, firstDate) {
  const slot = scheduleLeagueRound(roundNo);
  if (typeof firstDate !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(firstDate)) {
    throw new TypeError('first date must be YYYY-MM-DD');
  }
  const [year, month, day] = firstDate.split('-').map(Number);
  const base = new Date(Date.UTC(year, month - 1, day));
  if (base.getUTCFullYear() !== year || base.getUTCMonth() !== month - 1 || base.getUTCDate() !== day) {
    throw new TypeError('first date invalid');
  }
  const kickoffDate = new Date(Date.UTC(year, month - 1, day + slot.day));
  const date = kickoffDate.toISOString().slice(0, 10);
  const times = ['09:00', '16:00', '19:00'];
  const time = times[slot.slot];
  return Object.freeze({
    round: roundNo,
    date,
    time_wib: time,
    timezone: 'Asia/Jakarta',
    scheduled_at: new Date(Date.UTC(
      kickoffDate.getUTCFullYear(), kickoffDate.getUTCMonth(), kickoffDate.getUTCDate(),
      Number(time.slice(0, 2)) - 7, Number(time.slice(3, 5))
    )).toISOString()
  });
}
