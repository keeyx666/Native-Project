import test from 'node:test';
import assert from 'node:assert/strict';
import {
  MATCH_ENTRY_FEE_GM,
  MATCH_WIN_REWARD_GM,
  MATCH_DRAW_REWARD_GM,
  ALL_RANK_REWARD_TIERS_GM,
  matchRewardsForScore
} from '../src/gm-ledger.mjs';

test('All Rank reward tiers scale from the original 10m match economy', () => {
  assert.deepEqual(ALL_RANK_REWARD_TIERS_GM, Array.from({length:10},(_,i)=>(i+1)*10_000_000));
  assert.equal(MATCH_ENTRY_FEE_GM, 10_000_000);
  assert.equal(MATCH_WIN_REWARD_GM, 15_000_000);
  assert.equal(MATCH_DRAW_REWARD_GM, 7_500_000);
  assert.deepEqual(matchRewardsForScore(2,1,10_000_000,20_000_000), {homeReward:15_000_000,awayReward:0});
  assert.deepEqual(matchRewardsForScore(0,3,10_000_000,30_000_000), {homeReward:0,awayReward:45_000_000});
  assert.deepEqual(matchRewardsForScore(1,1,20_000_000,50_000_000), {homeReward:15_000_000,awayReward:37_500_000});
  assert.deepEqual(matchRewardsForScore(3,0,100_000_000,10_000_000), {homeReward:150_000_000,awayReward:0});
  assert.deepEqual(matchRewardsForScore(0,2), {homeReward:0,awayReward:15_000_000});
});

test('All Rank reward calculation rejects invalid scores and tiers', () => {
  assert.throws(() => matchRewardsForScore(-1,0), /invalid_match_score/);
  assert.throws(() => matchRewardsForScore(0,1.5), /invalid_match_score/);
  assert.throws(() => matchRewardsForScore(0,0,15_000_000,10_000_000), /invalid_all_rank_reward_tier/);
  assert.throws(() => matchRewardsForScore(0,0,10_000_000,110_000_000), /invalid_all_rank_reward_tier/);
});
