// Logika murni laga online: validasi paket tim, validasi laporan gol, rating, dan agregasi rank.
const KEY = /^[\w.:-]{1,220}$/;
const GROUPS = new Set(['GK', 'DF', 'MF', 'FW']);
const str = (v, n) => String(v ?? '').replace(/[\u0000-\u001f]/g, ' ').trim().slice(0, n);
const clamp = (v, lo, hi, d) => { const x = Number(v); return Number.isFinite(x) ? Math.min(hi, Math.max(lo, x)) : d; };

function cleanPlayer(p) {
  if (!p || typeof p !== 'object' || !KEY.test(String(p.k ?? ''))) return null;
  return { k: String(p.k), g: GROUPS.has(p.g) ? p.g : 'MF', ca: Math.round(clamp(p.ca, 1, 200, 100)), n: str(p.n, 40) || '?' };
}

/** Paket tim dari klien → bentuk aman, atau null bila tidak layak. */
export function sanitizeTeam(raw) {
  if (!raw || typeof raw !== 'object' || !Array.isArray(raw.xi)) return null;
  const xi = [], seen = new Set();
  for (const p of raw.xi.slice(0, 11)) { const c = cleanPlayer(p); if (c && !seen.has(c.k)) { seen.add(c.k); xi.push(c); } }
  if (xi.length < 7) return null;
  const bench = [], benchByKey = new Map();
  for (const p of (Array.isArray(raw.bench) ? raw.bench : []).slice(0, 13)) {
    const c = cleanPlayer(p);
    if (c && !seen.has(c.k) && !benchByKey.has(c.k)) { bench.push(c); benchByKey.set(c.k, c); }
  }
  const team = { v: Math.round(clamp(raw.v, 0, 99, 0)), model: str(raw.model, 40), club: str(raw.club, 40) || 'Klub',
    clubId: Math.round(clamp(raw.clubId, 0, 2 ** 31, 0)), coach: str(raw.coach, 40), xi, bench };
  const t = raw.t;
  if (t && typeof t === 'object') {
    // MatchEngine/LocalMatch only allows substitutions of players in the original XI.
    // Keep this set immutable so a substitute cannot be subbed out again.
    const subs = [], originalXi = new Set(xi.map(p => p.k)), usedIn = new Set(), usedOut = new Set();
    for (const s of (Array.isArray(t.subs) ? t.subs : []).slice(0, 5)) {
      const out = String(s?.out ?? ''), inKey = String(s?.in?.k ?? '');
      const inP = benchByKey.get(inKey), minute = Math.round(clamp(s?.m, 1, 89, 60));
      if (!inP || !originalXi.has(out) || usedOut.has(out) || usedIn.has(inKey) || !Number.isFinite(Number(s?.m)) || Number(s.m) < 1 || Number(s.m) > 89) continue;
      usedOut.add(out); usedIn.add(inKey);
      subs.push({ m: minute, out, in: inP });
    }
    // Online tidak menerima bonus manajer atau pengali kebugaran yang dikirim klien.
    team.t = { f: LIVE_FORMATIONS.includes(str(t.f, 16)) ? str(t.f, 16) : '4-3-3',
      s: LIVE_STYLES.includes(str(t.s, 16)) ? str(t.s, 16) : 'Seimbang', c: 0, fit: 1, subs };
  }
  return team;
}

export function newNonce(rand) { return Math.floor(rand() * 2 ** 48) + 1; }

const rosterOf = team => new Set([...team.xi.map(p => p.k), ...(team.bench ?? []).map(p => p.k), ...(team.t?.subs ?? []).map(s => s.in.k)]);

/** Laporan gol harus cocok dengan skuad kedua tim. Mengembalikan daftar gol baku atau null. */
export function normalizeGoals(match, goals) {
  if (!Array.isArray(goals) || goals.length > 30) return null;
  const rosters = [rosterOf(match.home_team), rosterOf(match.away_team)], out = [];
  for (const g of goals) {
    const side = g?.s, p = String(g?.p ?? ''), a = g?.a == null ? null : String(g.a);
    if ((side !== 0 && side !== 1) || !rosters[side].has(p) || (a !== null && (!rosters[side].has(a) || a === p))) return null;
    out.push({ s: side, m: Math.round(clamp(g.m, 0, 130, 0)), p, a });
  }
  return out;
}

/** Laporan lengkap: kompatibel dengan laporan lama berupa array gol. */
export function normalizeMatchReport(match, input) {
  const raw = Array.isArray(input) ? { goals: input } : input;
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) return null;
  const goals = normalizeGoals(match, raw.goals ?? []);
  if (!goals) return null;
  const teams = [match.home_team, match.away_team];
  const rosters = teams.map(team => new Map([
    ...team.xi, ...(team.bench ?? []), ...(team.t?.subs ?? []).map(s => s.in)
  ].map(p => [p.k, p])));
  const cards = [], saves = [];
  if (!Array.isArray(raw.cards ?? []) || (raw.cards ?? []).length > 30) return null;
  for (const card of raw.cards ?? []) {
    const side = card?.s, player = String(card?.p ?? ''), type = card?.type;
    if ((side !== 0 && side !== 1) || !rosters[side].has(player) || !['yellow','red'].includes(type)) return null;
    cards.push({ s: side, p: player, type, m: Math.round(clamp(card.m, 0, 130, 0)) });
  }
  if (!Array.isArray(raw.saves ?? []) || (raw.saves ?? []).length > 50) return null;
  for (const save of raw.saves ?? []) {
    const side = save?.s, player = String(save?.p ?? '');
    if ((side !== 0 && side !== 1) || rosters[side].get(player)?.g !== 'GK') return null;
    saves.push({ s: side, p: player, m: Math.round(clamp(save.m, 0, 130, 0)) });
  }
  return { goals, cards, saves };
}

export const sameReport = (x, y) => JSON.stringify(x) === JSON.stringify(y);

/** Rating pemain per laga (3,0–10,0), dihitung server dari laporan yang cocok di kedua sisi. */
export function matchRating(goals, assists, result) {
  return Math.min(10, Math.max(3, 6 + goals + 0.6 * assists + (result > 0 ? 0.3 : result < 0 ? -0.2 : 0)));
}

/** Baris statistik per pemain dari satu laga terverifikasi. */
export function statRows(match, report) {
  const normalized = Array.isArray(report) ? { goals: report, cards: [], saves: [] } : report;
  const goals = normalized.goals;
  const rows = new Map();
  const teams = [match.home_team, match.away_team];
  const score = [0, 0];
  for (const g of goals) score[g.s]++;
  teams.forEach((team, side) => {
    const played = new Map(team.xi.map(p => [p.k, p]));
    for (const sub of team.t?.subs ?? []) played.set(sub.in.k, sub.in);
    for (const p of played.values()) {
      const key = `${team.clubId}:${p.k}`;
      rows.set(key, { key, name: p.n, club: team.club, goals: 0, assists: 0, appearances: 1, clean_sheets: 0, yellow_cards: 0, red_cards: 0, saves: 0, side, k: p.k });
    }
  });
  const find = (side, k) => {
    const team = teams[side], key = `${team.clubId}:${k}`;
    if (!rows.has(key)) {
      const sub = (team.t?.subs ?? []).find(s => s.in.k === k)?.in ?? (team.bench ?? []).find(p => p.k === k);
      rows.set(key, { key, name: sub?.n ?? '?', club: team.club, goals: 0, assists: 0, appearances: 1, clean_sheets: 0, yellow_cards: 0, red_cards: 0, saves: 0, side, k });
    }
    return rows.get(key);
  };
  for (const g of goals) { find(g.s, g.p).goals++; if (g.a) find(g.s, g.a).assists++; }
  for (const card of normalized.cards ?? []) { const row = find(card.s, card.p); if (card.type === 'yellow') row.yellow_cards++; else row.red_cards++; }
  for (const save of normalized.saves ?? []) find(save.s, save.p).saves++;
  for (const row of rows.values()) if (teams[row.side].xi.concat((teams[row.side].t?.subs ?? []).map(s => s.in)).some(p => p.k === row.k && p.g === 'GK') && score[1-row.side] === 0) row.clean_sheets = 1;
  return [...rows.values()].map(r => {
    const diff = score[r.side] - score[1 - r.side];
    return { ...r, rating: matchRating(r.goals, r.assists, diff) };
  });
}

export const RANK_SORTS = {
  goals: 'goals DESC, assists DESC, matches ASC',
  assists: 'assists DESC, goals DESC, matches ASC',
  rating: '(rating_sum / NULLIF(matches,0)) DESC, matches DESC, goals DESC',
  appearances: 'appearances DESC, matches DESC, goals DESC',
  clean_sheets: 'clean_sheets DESC, appearances DESC, matches DESC',
  saves: 'saves DESC, matches DESC, appearances DESC',
  yellow_cards: 'yellow_cards DESC, red_cards DESC, matches DESC',
  red_cards: 'red_cards DESC, yellow_cards DESC, matches DESC'
};

// ---------------------------------------------------------------- laga realtime
export const LIVE_FORMATIONS = ['4-3-3', '4-4-2', '4-2-3-1', '3-5-2', '5-3-2', '4-5-1'];
export const LIVE_STYLES = ['Seimbang', 'Menyerang', 'Bertahan', 'Serang balik', 'Penguasaan bola'];
export const LIVE_DELAY_MINUTES = 4, LIVE_MAX_SUBS = 5, LIVE_MAX_EVENTS_PER_SIDE = 30;

/** Menit laga (0 sebelum kickoff, 90 saat selesai) dari jam server. */
export function liveMinute(startedMs, nowMs, secPerMin) {
  if (nowMs < startedMs) return 0;
  return Math.min(90, Math.floor((nowMs - startedMs) / (secPerMin * 1000)) + 1);
}

/** Pemain yang sedang di lapangan untuk satu sisi menurut log pergantian (sudah tervalidasi). */
export function fieldOf(team, events) {
  const field = team.xi.map(p => p.k), used = new Set(field);
  let subs = 0;
  for (const e of events) if (e.kind === 'S') { const i = field.indexOf(e.payload.out); if (i >= 0) { field[i] = e.payload.in; used.add(e.payload.in); subs++; } }
  return { field, used, subs };
}

/** Validasi aksi pelatih. Mengembalikan payload baku atau null. */
export function validateLiveAction(team, sideEvents, input) {
  if (sideEvents.length >= LIVE_MAX_EVENTS_PER_SIDE || !input || typeof input !== 'object') return null;
  if (input.kind === 'T') {
    const formation = String(input.formation ?? ''), style = String(input.style ?? '');
    return LIVE_FORMATIONS.includes(formation) && LIVE_STYLES.includes(style) ? { kind: 'T', payload: { formation, style } } : null;
  }
  if (input.kind === 'S') {
    const { field, used, subs } = fieldOf(team, sideEvents);
    const out = String(input.out ?? ''), inn = String(input.in ?? '');
    const benchP = (team.bench ?? []).find(p => p.k === inn);
    if (subs >= LIVE_MAX_SUBS || !field.includes(out) || !benchP || used.has(inn)) return null;
    return { kind: 'S', payload: { out, in: inn, g: benchP.g, ca: benchP.ca, n: benchP.n } };
  }
  return null;
}
