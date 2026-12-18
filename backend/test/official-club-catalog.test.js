import test from 'node:test';
import assert from 'node:assert/strict';
import { officialClub, officialClubCount } from '../src/official-club-catalog.mjs';
test('official club catalog resolves stable save IDs and canonical names',()=>{
  assert.deepEqual(officialClub(109,''),{club_id:109,club_name:'Real Madrid'});
  assert.deepEqual(officialClub(null,'  real madrid  '),{club_id:109,club_name:'Real Madrid'});
  assert.equal(officialClub(999999,'Unknown FC'),null);
  assert.ok(officialClubCount()>=100);
});
test('duplicate club identity is allowed: catalog resolution has no account uniqueness rule',()=>{
  const a=officialClub(109,'Real Madrid'), b=officialClub(109,'Real Madrid');
  assert.deepEqual(a,b);
});
