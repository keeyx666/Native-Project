-- Individual awards earned from verified online league player statistics.
CREATE TABLE IF NOT EXISTS online_player_season_awards (
  season_id UUID NOT NULL REFERENCES online_league_seasons(id) ON DELETE CASCADE,
  category TEXT NOT NULL CHECK (category IN ('top_scorer','top_assist','player_of_season')),
  player_key TEXT NOT NULL,
  player_name TEXT NOT NULL,
  club TEXT NOT NULL,
  metric_value NUMERIC(12,3) NOT NULL,
  prize_gm BIGINT NOT NULL CHECK (prize_gm > 0),
  awarded_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (season_id, category, player_key)
);
CREATE INDEX IF NOT EXISTS online_player_season_awards_club_idx
  ON online_player_season_awards(season_id, club);
