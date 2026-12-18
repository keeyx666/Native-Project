export function systemDivisionForPopulation(totalRegisteredPlayers) {
  if (!Number.isInteger(totalRegisteredPlayers) || totalRegisteredPlayers < 0) throw new TypeError('population invalid');
  return Math.max(1, 10 - Math.floor(totalRegisteredPlayers / 200));
}
export function systemLeagueName(division, poolNo) {
  if (!Number.isInteger(division) || division < 1 || division > 10 || !Number.isInteger(poolNo) || poolNo < 1)
    throw new TypeError('league coordinates invalid');
  return `KeeyX Division ${division} - League ${poolNo}`;
}
export function buildRoundRobinFixtures(accountIds) {
  if (!Array.isArray(accountIds) || accountIds.length !== 20 ||
      accountIds.some(id => typeof id !== 'string' || !/^[1-9][0-9]*$/.test(id)) ||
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

/** Select system-managed European qualifiers from a finalized 20-club Division 1 pool. */
export function europeanQualification(standings) {
  if (!Array.isArray(standings) || standings.length !== 20) throw new TypeError('complete standings required');
  const rows = [...standings].sort((a,b) => Number(a.position)-Number(b.position));
  if (rows.some((row,index) => Number(row.position)!==index+1 ||
      !/^[1-9][0-9]*$/.test(String(row.account_id)) || typeof row.club_name!=='string' ||
      !row.club_name.trim() || !row.roster_snapshot || typeof row.roster_snapshot!=='object' ||
      !/^[0-9a-f]{64}$/.test(String(row.roster_sha256)))) throw new TypeError('invalid finalized standings');
  return {
    ucl: rows.slice(0,4).map(row => ({...row, competition_code:'UCL'})),
    uel: rows.slice(4,8).map(row => ({...row, competition_code:'UEL'}))
  };
}
