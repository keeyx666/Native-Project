-- Tracks the destination season for each club after a completed system league.
ALTER TABLE online_league_movements
  ADD COLUMN IF NOT EXISTS next_division SMALLINT CHECK (next_division BETWEEN 1 AND 10),
  ADD COLUMN IF NOT EXISTS next_season_id UUID REFERENCES online_league_seasons(id) ON DELETE SET NULL,
  ADD COLUMN IF NOT EXISTS applied_at TIMESTAMPTZ;
CREATE INDEX IF NOT EXISTS online_league_movements_next_season_idx
  ON online_league_movements(next_season_id) WHERE next_season_id IS NOT NULL;
