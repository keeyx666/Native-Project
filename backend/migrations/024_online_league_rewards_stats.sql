-- Non-cash competitive reward points and durable season history.
CREATE TABLE IF NOT EXISTS online_league_season_awards (
  season_id UUID NOT NULL REFERENCES online_league_seasons(id) ON DELETE CASCADE,
  account_id BIGINT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  final_position SMALLINT NOT NULL CHECK (final_position BETWEEN 1 AND 20),
  movement VARCHAR(32) NOT NULL CHECK (movement IN ('promotion_candidate','relegation_candidate','stay')),
  reward_points INTEGER NOT NULL CHECK (reward_points >= 0),
  awarded_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (season_id,account_id)
);
CREATE TABLE IF NOT EXISTS online_league_account_totals (
  account_id BIGINT PRIMARY KEY REFERENCES accounts(id) ON DELETE CASCADE,
  seasons_played INTEGER NOT NULL DEFAULT 0 CHECK (seasons_played >= 0),
  titles INTEGER NOT NULL DEFAULT 0 CHECK (titles >= 0),
  podiums INTEGER NOT NULL DEFAULT 0 CHECK (podiums >= 0),
  promotions INTEGER NOT NULL DEFAULT 0 CHECK (promotions >= 0),
  relegations INTEGER NOT NULL DEFAULT 0 CHECK (relegations >= 0),
  reward_points BIGINT NOT NULL DEFAULT 0 CHECK (reward_points >= 0),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS online_league_awards_account_idx
  ON online_league_season_awards(account_id,awarded_at DESC);
