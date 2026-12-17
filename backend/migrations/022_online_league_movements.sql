-- End-of-season promotion/relegation qualification records; idempotent per club and season.
CREATE TABLE IF NOT EXISTS online_league_movements (
  season_id UUID NOT NULL REFERENCES online_league_seasons(id) ON DELETE CASCADE,
  account_id BIGINT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  final_position SMALLINT NOT NULL CHECK (final_position BETWEEN 1 AND 20),
  movement VARCHAR(32) NOT NULL CHECK (movement IN ('promotion_candidate','relegation_candidate','stay')),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (season_id,account_id)
);
CREATE INDEX IF NOT EXISTS online_league_movements_order_idx
  ON online_league_movements(season_id,final_position);
