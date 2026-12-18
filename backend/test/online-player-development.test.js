import test from 'node:test';
import assert from 'node:assert/strict';
import { developOnlinePlayerSeason, onlinePlayerIdentity } from '../src/online-player-development.mjs';

test('young players develop from persisted season performance and age advances', () => {
  const result = developOnlinePlayerSeason({age:20,potential:90,attributes:{pace:70,shooting:80}}, {matches:12,average_rating:7.2});
  assert.equal(result.player.age,21);
  assert.deepEqual(result.player.attributes,{pace:71,shooting:81});
  assert.equal(result.development.improved_attributes,2);
});

test('development is bounded by potential and does not reward low participation', () => {
  const high = developOnlinePlayerSeason({age:28,potential:75,attributes:{pace:75,shooting:74}}, {matches:20,average_rating:8});
  assert.deepEqual(high.player.attributes,{pace:75,shooting:75});
  const low = developOnlinePlayerSeason({age:20,potential:90,attributes:{pace:70}}, {matches:2,average_rating:9});
  assert.deepEqual(low.player.attributes,{pace:70});
});

test('older players gradually decline and all players age one year', () => {
  const result = developOnlinePlayerSeason({age:34,potential:90,attributes:{pace:80,shooting:60}}, {matches:10,average_rating:7});
  assert.equal(result.player.age,35);
  assert.deepEqual(result.player.attributes,{pace:79,shooting:59});
});

test('rejects client-shaped invalid development input and stable identity errors', () => {
  assert.throws(()=>developOnlinePlayerSeason({age:20,potential:100,attributes:{pace:70}}),TypeError);
  assert.throws(()=>onlinePlayerIdentity({card_id:'abc',serial_id:'x'}),TypeError);
  assert.equal(onlinePlayerIdentity({card_id:'abc',serial_id:'123'}),'abc:123');
});
