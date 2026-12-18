-- Extend existing player stat tables without creating a parallel statistics system.
ALTER TABLE online_player_stats
  ADD COLUMN IF NOT EXISTS appearances INTEGER NOT NULL DEFAULT 0 CHECK (appearances >= 0),
  ADD COLUMN IF NOT EXISTS clean_sheets INTEGER NOT NULL DEFAULT 0 CHECK (clean_sheets >= 0),
  ADD COLUMN IF NOT EXISTS yellow_cards INTEGER NOT NULL DEFAULT 0 CHECK (yellow_cards >= 0),
  ADD COLUMN IF NOT EXISTS red_cards INTEGER NOT NULL DEFAULT 0 CHECK (red_cards >= 0),
  ADD COLUMN IF NOT EXISTS saves INTEGER NOT NULL DEFAULT 0 CHECK (saves >= 0);

ALTER TABLE online_player_season_stats
  ADD COLUMN IF NOT EXISTS appearances INTEGER NOT NULL DEFAULT 0 CHECK (appearances >= 0),
  ADD COLUMN IF NOT EXISTS clean_sheets INTEGER NOT NULL DEFAULT 0 CHECK (clean_sheets >= 0),
  ADD COLUMN IF NOT EXISTS yellow_cards INTEGER NOT NULL DEFAULT 0 CHECK (yellow_cards >= 0),
  ADD COLUMN IF NOT EXISTS red_cards INTEGER NOT NULL DEFAULT 0 CHECK (red_cards >= 0),
  ADD COLUMN IF NOT EXISTS saves INTEGER NOT NULL DEFAULT 0 CHECK (saves >= 0);

CREATE INDEX IF NOT EXISTS online_player_season_clean_sheets_idx
  ON online_player_season_stats(division, season_id, clean_sheets DESC, appearances DESC);
CREATE INDEX IF NOT EXISTS online_player_season_appearances_idx
  ON online_player_season_stats(division, season_id, appearances DESC, goals DESC);
