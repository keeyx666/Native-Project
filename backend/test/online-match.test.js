import test from 'node:test';
import assert from 'node:assert/strict';
import { sanitizeTeam, normalizeGoals, sameReport, statRows, matchRating } from '../src/online-match.mjs';

const mk = (club, id, n = 11) => sanitizeTeam({ v: 2, model: 'm', club, clubId: id, xi: Array.from({ length: n }, (_, i) => ({ k: `p${i}`, g: i ? 'MF' : 'GK', ca: 120, n: `${club}${i}` })) });
const match = () => ({ home_team: mk('A', 1), away_team: mk('B', 2) });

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

test('menit gol harus bilangan bulat 1–90; nilai di luar rentang ditolak', () => {
  const m = match();
  assert.ok(normalizeGoals(m, [{ s: 0, m: 1, p: 'p1', a: null }]));
  assert.ok(normalizeGoals(m, [{ s: 1, m: 90, p: 'p2', a: null }]));
  for (const minute of [0, -1, 91, 130, 1.5, '45', null]) {
    assert.equal(normalizeGoals(m, [{ s: 0, m: minute, p: 'p1', a: null }]), null, String(minute));
  }
});
