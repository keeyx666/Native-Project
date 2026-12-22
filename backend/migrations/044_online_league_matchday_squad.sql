-- Persist the selected 24-player matchday group (11 starters + 13 substitutes).
ALTER TABLE online_league_members
  ADD COLUMN IF NOT EXISTS matchday_player_keys JSONB NOT NULL DEFAULT '[]'::jsonb;
