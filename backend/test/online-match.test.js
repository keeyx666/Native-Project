import test from 'node:test';
import assert from 'node:assert/strict';
import { sanitizeTeam, normalizeGoals, sameReport, statRows, matchRating } from '../src/online-match.mjs';

const mk = (club, id, n = 11) => sanitizeTeam({ v: 2, model: 'm', club, clubId: id, xi: Array.from({ length: n }, (_, i) => ({ k: `p${i}`, g: i ? 'MF' : 'GK', ca: 120, n: `${club}${i}` })) });
const match = () => ({ home_team: mk('A', 1), away_team: mk('B', 2) });

test('online tactics discard client coach and fitness bonuses and trust only selected bench players', () => {
  const xi = Array.from({ length: 11 }, (_, i) => ({ k: `p${i}`, g: i ? 'MF' : 'GK', ca: 120, n: `A${i}` }));
  const bench = [{ k: 'b0', g: 'MF', ca: 90, n: 'Bench 0' }, { k: 'b1', g: 'FW', ca: 95, n: 'Bench 1' }];
  const team = sanitizeTeam({ v: 2, model: 'm', club: 'A', clubId: 1, xi, bench,
    t: { f: '4-4-2', s: 'Menyerang', c: 90, fit: 1.05, subs: [
      { m: 65, out: 'p1', in: { k: 'b0', g: 'FW', ca: 200, n: 'Forged' } },
      { m: 70, out: 'p1', in: { k: 'b1', g: 'FW', ca: 200, n: 'Duplicate out' } },
      { m: 75, out: 'p2', in: { k: 'fake', g: 'FW', ca: 200, n: 'Not on bench' } }
    ] }
  });
  assert.equal(team.t.c, 0);
  assert.equal(team.t.fit, 1);
  assert.equal(team.t.subs.length, 1);
  assert.deepEqual(team.t.subs[0].in, bench[0]);
});
test('tim kurang dari 7 pemain ditolak', () => assert.equal(mk('A', 1, 6), null));
test('gol dengan pemain di luar skuad ditolak', () => assert.equal(normalizeGoals(match(), [{ s: 0, m: 10, p: 'zzz', a: null }]), null));
test('pencetak dan pengumpan tidak boleh orang yang sama', () => assert.equal(normalizeGoals(match(), [{ s: 0, m: 10, p: 'p1', a: 'p1' }]), null));
test('laporan identik dianggap cocok, berbeda tidak', () => {
  const m = match(), a = normalizeGoals(m, [{ s: 0, m: 5, p: 'p1', a: 'p2' }]), b = normalizeGoals(m, [{ s: 0, m: 5, p: 'p1', a: 'p3' }]);
  assert.ok(sameReport(a, normalizeGoals(m, [{ s: 0, m: 5, p: 'p1', a: 'p2' }])));
  assert.ok(!sameReport(a, b));
});
test('statistik gol, assist, rating dihitung per pemain', () => {
  const m = match(), goals = normalizeGoals(m, [{ s: 0, m: 5, p: 'p1', a: 'p2' }, { s: 0, m: 50, p: 'p1', a: null }, { s: 1, m: 70, p: 'p4', a: null }]);
  const rows = Object.fromEntries(statRows(m, goals).map(r => [r.key, r]));
  assert.equal(rows['1:p1'].goals, 2); assert.equal(rows['1:p2'].assists, 1); assert.equal(rows['2:p4'].goals, 1);
  assert.ok(rows['1:p1'].rating > rows['2:p4'].rating); assert.ok(matchRating(9, 9, 1) <= 10);
});

import { liveMinute, validateLiveAction, fieldOf } from '../src/online-match.mjs';
const liveTeam = () => sanitizeTeam({ v: 2, model: 'm', club: 'A', clubId: 1,
  xi: Array.from({ length: 11 }, (_, i) => ({ k: `p${i}`, g: 'MF', ca: 100, n: `x${i}` })),
  bench: Array.from({ length: 7 }, (_, i) => ({ k: `b${i}`, g: 'MF', ca: 90, n: `y${i}` })) });

test('jam laga: 0 sebelum kickoff, naik per menit, berhenti di 90', () => {
  assert.equal(liveMinute(10_000, 5_000, 1.5), 0);
  assert.equal(liveMinute(10_000, 10_000, 1.5), 1);
  assert.equal(liveMinute(10_000, 10_000 + 3_000, 1.5), 3);
  assert.equal(liveMinute(10_000, 10_000 + 999_999, 1.5), 90);
});
test('aksi taktik: formasi/gaya harus dikenal', () => {
  const t = liveTeam();
  assert.ok(validateLiveAction(t, [], { kind: 'T', formation: '4-4-2', style: 'Menyerang' }));
  assert.equal(validateLiveAction(t, [], { kind: 'T', formation: '9-9-9', style: 'Menyerang' }), null);
});
test('pergantian live: hanya dari bangku, tidak dobel, maksimal 5', () => {
  const t = liveTeam(), evs = [];
  assert.equal(validateLiveAction(t, evs, { kind: 'S', out: 'p1', in: 'zzz' }), null);
  assert.equal(validateLiveAction(t, evs, { kind: 'S', out: 'nope', in: 'b0' }), null);
  for (let i = 0; i < 5; i++) {
    const a = validateLiveAction(t, evs, { kind: 'S', out: `p${i + 1}`, in: `b${i}` });
    assert.ok(a, `sub ${i + 1}`); evs.push(a);
  }
  assert.equal(validateLiveAction(t, evs, { kind: 'S', out: 'p7', in: 'b5' }), null);
  assert.equal(validateLiveAction(t, evs.slice(0, 1), { kind: 'S', out: 'p1', in: 'b3' }), null); // p1 sudah keluar
  assert.equal(validateLiveAction(t, evs.slice(0, 1), { kind: 'S', out: 'p2', in: 'b0' }), null); // b0 sudah masuk
  assert.ok(fieldOf(t, evs).field.includes('b4'));
});
