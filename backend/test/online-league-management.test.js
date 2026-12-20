import test from 'node:test';
import assert from 'node:assert/strict';
import { systemDivisionForPopulation, systemLeagueName, buildRoundRobinFixtures, classifyLeagueMovement, nextDivisionForMovement, seasonRewardPoints, scheduleLeagueKickoffWib } from '../src/online-league-management.mjs';
test('system assigns division from population',()=> {
 assert.equal(systemDivisionForPopulation(0),10);
 assert.equal(systemDivisionForPopulation(199),10);
 assert.equal(systemDivisionForPopulation(200),9);
 assert.equal(systemDivisionForPopulation(1800),1);
 assert.equal(systemDivisionForPopulation(10000),1);
});
test('system names leagues and pool numbers',()=> {
 assert.equal(systemLeagueName(10,1),'KeeyX Division 10 - League 1');
 assert.throws(()=>systemLeagueName(11,1),TypeError);
});
test('20 clubs receive a complete double round robin schedule',()=> {
 const ids=Array.from({length:20},(_,i)=>String(i+1));
 const rounds=buildRoundRobinFixtures(ids);
 assert.equal(rounds.length,38);
 for(const round of rounds) {
   assert.equal(round.length,10);
   const seen=new Set();
   for(const f of round) { assert.notEqual(f.home,f.away); assert.ok(!seen.has(f.home)); assert.ok(!seen.has(f.away)); seen.add(f.home); seen.add(f.away); }
   assert.equal(seen.size,20);
 }
 const pairs=new Map();
 for(const round of rounds) for(const f of round) {
   const key=[f.home,f.away].sort().join(':');
   pairs.set(key,(pairs.get(key)||0)+1);
 }
 assert.equal(pairs.size,190);
 for(const count of pairs.values()) assert.equal(count,2);
});
test('rejects incomplete or duplicate league rosters',()=> {
 assert.throws(()=>buildRoundRobinFixtures(['1','2']),TypeError);
 assert.throws(()=>buildRoundRobinFixtures(Array(20).fill('1')),TypeError);
});

test('top three and bottom three qualify for movement where a neighboring division exists',()=> {
 assert.equal(classifyLeagueMovement(1,5),'promotion_candidate');
 assert.equal(classifyLeagueMovement(3,2),'promotion_candidate');
 assert.equal(classifyLeagueMovement(18,5),'relegation_candidate');
 assert.equal(classifyLeagueMovement(20,9),'relegation_candidate');
 assert.equal(classifyLeagueMovement(1,1),'stay');
 assert.equal(classifyLeagueMovement(20,10),'stay');
 assert.equal(classifyLeagueMovement(10,5),'stay');
});

test('promotion and relegation map clubs to adjacent system divisions',()=> {
 assert.equal(nextDivisionForMovement(5,'promotion_candidate'),4);
 assert.equal(nextDivisionForMovement(5,'relegation_candidate'),6);
 assert.equal(nextDivisionForMovement(5,'stay'),5);
 assert.throws(()=>nextDivisionForMovement(1,'promotion_candidate'),TypeError);
 assert.throws(()=>nextDivisionForMovement(10,'relegation_candidate'),TypeError);
});

test('season reward points are deterministic and include promotion bonus',()=> {
 assert.equal(seasonRewardPoints(1,'stay'),100);
 assert.equal(seasonRewardPoints(2,'stay'),75);
 assert.equal(seasonRewardPoints(3,'stay'),50);
 assert.equal(seasonRewardPoints(8,'promotion_candidate'),40);
 assert.equal(seasonRewardPoints(8,'relegation_candidate'),10);
 assert.throws(()=>seasonRewardPoints(21,'stay'),TypeError);
});

test('round robin accepts canonical UUID account identifiers',()=> {
 const ids=Array.from({length:20},(_,i)=>`00000000-0000-4000-8000-${String(i+1).padStart(12,'0')}`);
 assert.equal(buildRoundRobinFixtures(ids).length,38);
});
test('38 rounds use the three fixed daily WIB kick-off slots across 14 days',()=> {
 const first='2026-12-21';
 assert.deepEqual(scheduleLeagueKickoffWib(1,first),{
  round:1,date:first,time_wib:'09:00',timezone:'Asia/Jakarta',
  scheduled_at:'2026-12-21T02:00:00.000Z'
 });
 assert.equal(scheduleLeagueKickoffWib(2,first).time_wib,'16:00');
 assert.equal(scheduleLeagueKickoffWib(3,first).time_wib,'19:00');
 assert.equal(scheduleLeagueKickoffWib(31,first).date,'2026-12-31');
 assert.equal(scheduleLeagueKickoffWib(38,first).date,'2027-01-03');
 assert.throws(()=>scheduleLeagueKickoffWib(39,first),TypeError);
 assert.throws(()=>scheduleLeagueKickoffWib(1,'2026-02-30'),TypeError);
});
