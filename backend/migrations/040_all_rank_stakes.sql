-- All Rank 10–100M selections are per-player stakes, not reward tiers.
-- Preserve any pending queue/match selections written by migration 039.
ALTER TABLE online_queue
  ADD COLUMN IF NOT EXISTS stake_gm BIGINT NOT NULL DEFAULT 10000000
  CHECK (stake_gm IN (10000000,20000000,30000000,40000000,50000000,60000000,70000000,80000000,90000000,100000000));

ALTER TABLE online_matches
  ADD COLUMN IF NOT EXISTS home_stake_gm BIGINT NOT NULL DEFAULT 10000000
  CHECK (home_stake_gm IN (10000000,20000000,30000000,40000000,50000000,60000000,70000000,80000000,90000000,100000000)),
  ADD COLUMN IF NOT EXISTS away_stake_gm BIGINT NOT NULL DEFAULT 10000000
  CHECK (away_stake_gm IN (10000000,20000000,30000000,40000000,50000000,60000000,70000000,80000000,90000000,100000000));

UPDATE online_queue
SET stake_gm = reward_tier_gm
WHERE reward_tier_gm IS NOT NULL;

UPDATE online_matches
SET home_stake_gm = home_reward_tier_gm,
    away_stake_gm = away_reward_tier_gm
WHERE home_reward_tier_gm IS NOT NULL
  AND away_reward_tier_gm IS NOT NULL;
