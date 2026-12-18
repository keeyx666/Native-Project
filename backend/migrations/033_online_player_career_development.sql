-- Server-owned Online career progression snapshots and audit history.
-- Account IDs intentionally match accounts(id), which is BIGINT in migration 001.
CREATE TABLE IF NOT EXISTS online_player_career_state (
  account_id BIGINT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  player_key VARCHAR(180) NOT NULL,
  player_snapshot JSONB NOT NULL,
  player_sha256 CHAR(64) NOT NULL,
  last_developed_season_id UUID REFERENCES online_league_seasons(id) ON DELETE SET NULL,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (account_id, player_key)
);

CREATE TABLE IF NOT EXISTS online_player_development_events (
  id BIGSERIAL PRIMARY KEY,
  account_id BIGINT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  season_id UUID NOT NULL REFERENCES online_league_seasons(id) ON DELETE RESTRICT,
  player_key VARCHAR(180) NOT NULL,
  age_before SMALLINT NOT NULL,
  age_after SMALLINT NOT NULL,
  matches INTEGER NOT NULL CHECK (matches >= 0),
  average_rating NUMERIC(4,2) NOT NULL CHECK (average_rating BETWEEN 0 AND 10),
  attributes_before JSONB NOT NULL,
  attributes_after JSONB NOT NULL,
  improved_attributes SMALLINT NOT NULL DEFAULT 0,
  declined_attributes SMALLINT NOT NULL DEFAULT 0,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE (season_id, account_id, player_key)
);
CREATE INDEX IF NOT EXISTS online_player_development_history_idx
  ON online_player_development_events(account_id, player_key, created_at DESC);
