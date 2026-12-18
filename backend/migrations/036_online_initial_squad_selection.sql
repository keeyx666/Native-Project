-- First-login Online squad: 30 owned players and a 24-player matchday selection.
ALTER TABLE online_league_members
  ADD COLUMN IF NOT EXISTS matchday_player_keys JSONB NOT NULL DEFAULT '[]'::jsonb;
