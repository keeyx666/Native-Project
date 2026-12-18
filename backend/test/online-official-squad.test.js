import test from 'node:test';
import assert from 'node:assert/strict';
import { buildOfficialOnlineSquad } from '../src/online-official-squad.mjs';

const baselineRows = Array.from({length:30},(_,i)=>({
  card_id:`official.card.${i+1}`, serial_id:String(i+1), active:true,
  player_data:{name:`Official Player ${i+1}`,position:i===0?'GK':'CM',overall:70+i%20,age:22,potential:88,attributes:{speed:70}}
}));
const squad = baselineRows.map(p=>`${p.card_id}:${p.serial_id}`);
const matchday = squad.slice(0,24);

test('builds a 30-player official squad and 24-player matchday group',()=>{
  const result=buildOfficialOnlineSquad({squadPlayerKeys:squad,matchdayPlayerKeys:matchday,baselineRows});
  assert.equal(result.eligible,true);
  assert.equal(result.players.length,30);
  assert.equal(result.starters.length,11);
  assert.equal(result.substitutes.length,13);
  assert.equal(result.players[0].player.name,'Official Player 1');
});
test('rejects fewer or more than 30 squad players',()=>{
  assert.equal(buildOfficialOnlineSquad({squadPlayerKeys:squad.slice(0,29),matchdayPlayerKeys:matchday.slice(0,24),baselineRows}).reason,'squad_must_have_30_and_matchday_24');
});
test('rejects matchday players outside the selected squad',()=>{
  const outsider='not.in.squad:999';
  assert.equal(buildOfficialOnlineSquad({squadPlayerKeys:squad,matchdayPlayerKeys:[outsider,...matchday.slice(1)],baselineRows}).reason,'matchday_player_not_in_squad');
});
test('rejects duplicate identities and ignores client-supplied player data',()=>{
  const duplicate=[...squad]; duplicate[29]=duplicate[0];
  assert.equal(buildOfficialOnlineSquad({squadPlayerKeys:duplicate,matchdayPlayerKeys:matchday,baselineRows}).reason,'invalid_or_duplicate_squad_player');
  const result=buildOfficialOnlineSquad({squadPlayerKeys:squad,matchdayPlayerKeys:matchday,baselineRows});
  assert.equal(result.players[0].player.overall,70);
});
test('fails closed when an official catalog player is missing',()=>{
  assert.equal(buildOfficialOnlineSquad({squadPlayerKeys:squad,matchdayPlayerKeys:matchday,baselineRows:baselineRows.slice(1)}).reason,'official_player_unavailable');
});
