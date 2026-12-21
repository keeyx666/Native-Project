import test from 'node:test';
import assert from 'node:assert/strict';
import {
  MATCH_ENTRY_FEE_GM,
  MATCH_WIN_REWARD_GM,
  MATCH_DRAW_REWARD_GM,
  matchRewardsForScore
} from '../src/gm-ledger.mjs';

test('matchmaking economy uses the configured entry fee and result rewards', () => {
  assert.equal(MATCH_ENTRY_FEE_GM, 10_000_000);
  assert.equal(MATCH_DRAW_REWARD_GM, 10_000_000);
  assert.deepEqual(matchRewardsForScore(2, 1), {
    homeReward: MATCH_WIN_REWARD_GM,
    awayReward: 0
  });
  assert.deepEqual(matchRewardsForScore(0, 3), {
    homeReward: 0,
    awayReward: MATCH_WIN_REWARD_GM
  });
  assert.deepEqual(matchRewardsForScore(1, 1), {
    homeReward: 10_000_000,
    awayReward: 10_000_000
  });
  assert.deepEqual(matchRewardsForScore(0, 2), { homeReward: 0, awayReward: MATCH_WIN_REWARD_GM });
});

test('matchmaking reward calculation rejects invalid scores', () => {
  assert.throws(() => matchRewardsForScore(-1, 0), /invalid_match_score/);
  assert.throws(() => matchRewardsForScore(0, 1.5), /invalid_match_score/);
});
