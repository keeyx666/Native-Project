import test from 'node:test';
import assert from 'node:assert/strict';
import { ALL_RANK_STAKES_GM, matchRewardsForScore } from '../src/gm-ledger.mjs';

test('All Rank stake options are 10M through 100M in 10M steps', () => {
  assert.deepEqual(ALL_RANK_STAKES_GM, Array.from({ length: 10 }, (_, i) => (i + 1) * 10_000_000));
});

test('All Rank winner receives 1.5x their own stake, independent of opponent stake', () => {
  assert.deepEqual(matchRewardsForScore(2, 1, 100_000_000, 20_000_000), { homeReward: 150_000_000, awayReward: 0 });
  assert.deepEqual(matchRewardsForScore(0, 1, 30_000_000, 70_000_000), { homeReward: 0, awayReward: 105_000_000 });
});

test('All Rank draw returns 0.75x each player own stake', () => {
  assert.deepEqual(matchRewardsForScore(1, 1, 100_000_000, 20_000_000), { homeReward: 75_000_000, awayReward: 15_000_000 });
});

test('All Rank rejects stake values outside the configured options', () => {
  assert.throws(() => matchRewardsForScore(1, 0, 15_000_000, 10_000_000), /invalid_all_rank_stake/);
});
