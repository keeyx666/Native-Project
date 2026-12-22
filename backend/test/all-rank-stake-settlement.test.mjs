import test from 'node:test';
import assert from 'node:assert/strict';
import { MATCH_WIN_REWARD_GM, MATCH_DRAW_REWARD_GM, matchRewardsForScore } from '../src/gm-ledger.mjs';

test('All Rank does not expose stake tiers or GM stake settlement', async () => {
  const ledger = await import('../src/gm-ledger.mjs');
  assert.equal('ALL_RANK_STAKES_GM' in ledger, false);
});

test('Fixed online match rewards are independent of any stake or tier', () => {
  assert.equal(MATCH_WIN_REWARD_GM, 15_000_000);
  assert.equal(MATCH_DRAW_REWARD_GM, 10_000_000);
  assert.deepEqual(matchRewardsForScore(2, 1), { homeReward: 15_000_000, awayReward: 0 });
  assert.deepEqual(matchRewardsForScore(0, 1), { homeReward: 0, awayReward: 15_000_000 });
  assert.deepEqual(matchRewardsForScore(1, 1), { homeReward: 10_000_000, awayReward: 10_000_000 });
});

test('Fixed reward calculation rejects invalid scores and ignores obsolete tier inputs', () => {
  assert.throws(() => matchRewardsForScore(-1, 0), /invalid_match_score/);
  assert.throws(() => matchRewardsForScore(0, 1.5), /invalid_match_score/);
  assert.deepEqual(matchRewardsForScore(2, 0, 100_000_000, 10_000_000),
    { homeReward: 15_000_000, awayReward: 0 });
});
