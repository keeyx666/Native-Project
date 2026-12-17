-- Verified per-season and per-division player aggregates for scoped leaderboards.
CREATE TABLE IF NOT EXISTS online_player_season_stats (
  season_id UUID NOT NULL REFERENCES online_league_seasons(id) ON DELETE CASCADE,
  division SMALLINT NOT NULL CHECK (division BETWEEN 1 AND 10),
  player_key TEXT NOT NULL,
  name TEXT NOT NULL,
  club TEXT NOT NULL,
  goals INTEGER NOT NULL DEFAULT 0 CHECK (goals >= 0),
  assists INTEGER NOT NULL DEFAULT 0 CHECK (assists >= 0),
  matches INTEGER NOT NULL DEFAULT 0 CHECK (matches >= 0),
  rating_sum NUMERIC(10,2) NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (season_id, player_key)
);
CREATE INDEX IF NOT EXISTS online_player_season_division_idx
  ON online_player_season_stats(division, season_id, goals DESC, assists DESC);
CREATE INDEX IF NOT EXISTS online_player_season_assists_idx
  ON online_player_season_stats(division, season_id, assists DESC, goals DESC);
