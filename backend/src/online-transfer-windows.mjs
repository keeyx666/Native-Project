const DAY=86400000;
function validDate(value){const d=value instanceof Date?value:new Date(value);return Number.isFinite(d.getTime())?d:null;}
/** Pre-season: five days before round 1. Mid-season: three-day window around round 19/20. */
export function transferWindowStatus(seasonStartsAt, midSeasonKickoffAt, now=new Date()) {
  const start=validDate(seasonStartsAt), mid=validDate(midSeasonKickoffAt), current=validDate(now);
  if(!start || !current) return {is_open:false,window:'unavailable',next_window_at:null,closes_at:null};
  const windows=[
    {name:'pre_season',from:new Date(start.getTime()-5*DAY),to:start},
    ...(mid?[{name:'mid_season',from:new Date(mid.getTime()-DAY),to:new Date(mid.getTime()+2*DAY)}]:[])
  ];
  const active=windows.find(w=>current>=w.from&&current<w.to);
  const next=windows.find(w=>w.from>current);
  return {is_open:!!active,window:active?.name||'closed',opens_at:active?.from.toISOString()||null,closes_at:active?.to.toISOString()||null,next_window_at:next?.from.toISOString()||null,timezone:'Asia/Jakarta'};
}
