import test from 'node:test';
import assert from 'node:assert/strict';
import { normalizeMasterLeagueRosterForOnline } from '../src/online-league-roster.mjs';
const roster = () => Array.from({length:11},(_,i)=>({card_id:`p${i}`,serial_id:String(i+1),name:`Edited ${i}`,overall:199,attributes:{pace:999}}));
const baseline = () => Array.from({length:11},(_,i)=>({card_id:`p${i}`,serial_id:String(i+1),active:true,player_data:{name:`Canonical ${i}`,overall:70+i,attributes:{pace:50+i}}}));
test('online roster restores canonical values and ignores edited ML values',()=>{
 const result=normalizeMasterLeagueRosterForOnline(roster(),baseline());
 assert.equal(result.eligible,true); assert.equal(result.source,'master_league'); assert.equal(result.normalized,true);
 assert.equal(result.players[0].player.name,'Canonical 0'); assert.equal(result.players[0].player.overall,70);
});
test('missing canonical player baseline fails closed',()=>{
 const rows=baseline().slice(1); assert.equal(normalizeMasterLeagueRosterForOnline(roster(),rows).reason,'canonical_player_baseline_missing');
});
test('duplicate or invalid identities fail closed',()=>{
 const r=roster(); r[1].card_id=r[0].card_id; r[1].serial_id=r[0].serial_id;
 assert.equal(normalizeMasterLeagueRosterForOnline(r,baseline()).reason,'duplicate_player_identity');
});
test('client cannot provide canonical baseline',()=>{
 const r=roster(); const out=normalizeMasterLeagueRosterForOnline(r,[]);
 assert.equal(out.eligible,false); assert.equal(out.reason,'canonical_player_baseline_missing');
});
