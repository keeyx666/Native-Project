import test from 'node:test';
import assert from 'node:assert/strict';
import { scheduleRoundInWib, scheduleSeasonRounds, ONLINE_KICKOFF_SLOTS_WIB, wibDateAfter, nextMondayWibDate } from '../src/online-match-scheduler.mjs';

test('20-club round is assigned across 09, 16, and 19 WIB', () => {
  const fixtures = Array.from({length:10}, (_,i) => ({home:String(i+1),away:String(i+11)}));
  const rows = scheduleRoundInWib(fixtures, '2026-12-20', 1);
  assert.equal(rows.length, 10);
  assert.deepEqual(ONLINE_KICKOFF_SLOTS_WIB, ['09:00','16:00','19:00']);
  assert.deepEqual(rows.map(x=>x.kickoff_wib), ['09:00','09:00','09:00','09:00','16:00','16:00','16:00','19:00','19:00','19:00']);
  assert.ok(rows.every(x=>x.timezone==='Asia/Jakarta'));
  assert.ok(rows.every(x=>x.kickoff_at.endsWith('Z')));
  assert.equal(new Date(rows[0].kickoff_at).toISOString(), '2026-12-20T02:00:00.000Z');
});

test('each club appears only once on a matchday', () => {
  const fixtures = Array.from({length:10}, (_,i) => ({home:String(i+1),away:String(i+11)}));
  const rows = scheduleRoundInWib(fixtures, '2026-12-20', 1);
  const clubs = rows.flatMap(x=>[x.home,x.away]);
  assert.equal(new Set(clubs).size, 20);
});

test('season rounds are assigned to consecutive WIB dates', () => {
  const rounds = [
    [{home:'1',away:'2'}],
    [{home:'2',away:'1'}]
  ];
  const rows = scheduleSeasonRounds(rounds, '2026-12-20');
  assert.equal(rows[0].kickoff_at, '2026-12-20T02:00:00.000Z');
  assert.equal(rows[1].kickoff_at, '2026-12-21T02:00:00.000Z');
});

test('rejects invalid dates and duplicate club fixtures', () => {
  assert.throws(()=>scheduleRoundInWib([{home:'1',away:'2'}], '2026-02-30', 1), TypeError);
  assert.throws(()=>scheduleRoundInWib([{home:'1',away:'2'},{home:'1',away:'3'}], '2026-12-20', 1), TypeError);
});

test('WIB date helper handles UTC date boundaries', () => {
  assert.equal(wibDateAfter(1, new Date('2026-12-19T18:00:00.000Z')), '2026-12-21');
  assert.equal(wibDateAfter(0, new Date('2026-12-19T18:00:00.000Z')), '2026-12-20');
});

test('season start is aligned to Monday in Jakarta time', () => {
  assert.equal(nextMondayWibDate(new Date('2026-12-18T02:00:00.000Z')), '2026-12-21');
  assert.equal(nextMondayWibDate(new Date('2026-12-21T02:00:00.000Z')), '2026-12-28');
  assert.equal(nextMondayWibDate(new Date('2026-12-21T02:00:00.000Z'), true), '2026-12-21');
});
