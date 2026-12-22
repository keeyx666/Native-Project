import test from 'node:test';
import assert from 'node:assert/strict';
import { buildOfficialOnlineSquad } from '../src/online-official-squad.mjs';

const keys = () => Array.from({length:30},(_,i)=>`card${i}:${i+1}`);
const baseline = () => keys().map((key,i)=>({
  card_id:key.slice(0,key.lastIndexOf(':')), serial_id:key.slice(key.lastIndexOf(':')+1),
  active:true, player_data:{name:`Official ${i}`,overall:60+i,club_id:'club-a'}
}));

test('accepts 30 official players and 24 matchday players, split 11+13',()=>{
  const all=keys(), matchday=all.slice(0,24);
  const out=buildOfficialOnlineSquad({squadPlayerKeys:all,matchdayPlayerKeys:matchday,baselineRows:baseline(),clubId:'club-a',clubId:'club-a'});
  assert.equal(out.eligible,true);
  assert.equal(out.players.length,30);
  assert.equal(out.starters.length,11);
  assert.equal(out.substitutes.length,13);
  assert.equal(out.players[0].player.name,'Official 0');
});
test('rejects wrong squad and matchday sizes',()=>{
  const all=keys();
  assert.equal(buildOfficialOnlineSquad({squadPlayerKeys:all.slice(1),matchdayPlayerKeys:all.slice(0,24),baselineRows:baseline()}).reason,'squad_must_have_30_and_matchday_24');
  assert.equal(buildOfficialOnlineSquad({squadPlayerKeys:all,matchdayPlayerKeys:all.slice(0,23),baselineRows:baseline()}).reason,'squad_must_have_30_and_matchday_24');
});
test('rejects duplicates and matchday players outside squad',()=>{
  const all=keys(), duplicate=[...all]; duplicate[1]=duplicate[0];
  assert.equal(buildOfficialOnlineSquad({squadPlayerKeys:duplicate,matchdayPlayerKeys:all.slice(0,24),baselineRows:baseline()}).reason,'invalid_or_duplicate_squad_player');
  assert.equal(buildOfficialOnlineSquad({squadPlayerKeys:all,matchdayPlayerKeys:[...all.slice(0,23),'outsider:999'],baselineRows:baseline()}).reason,'matchday_player_not_in_squad');
});
test('rejects missing or ambiguous server catalog identities',()=>{
  const all=keys(), rows=baseline();
  assert.equal(buildOfficialOnlineSquad({squadPlayerKeys:all,matchdayPlayerKeys:all.slice(0,24),baselineRows:rows.slice(1),clubId:'club-a'}).reason,'official_player_unavailable');
  assert.equal(buildOfficialOnlineSquad({squadPlayerKeys:all,matchdayPlayerKeys:all.slice(0,24),baselineRows:[...rows,rows[0]],clubId:'club-a'}).reason,'baseline_identity_ambiguous');
});
test('client-supplied attributes never override server catalog values',()=>{
  const all=keys(), rows=baseline();
  const out=buildOfficialOnlineSquad({squadPlayerKeys:all,matchdayPlayerKeys:all.slice(0,24),baselineRows:rows});
  assert.equal(out.players[0].player.overall,60);
});

test('rejects official players belonging to a different selected club',()=>{
  const all=keys(), rows=baseline();
  rows[0].player_data.club_id='club-b';
  assert.equal(buildOfficialOnlineSquad({squadPlayerKeys:all,matchdayPlayerKeys:all.slice(0,24),baselineRows:rows,clubId:'club-a'}).reason,'player_not_in_selected_official_club');
});
