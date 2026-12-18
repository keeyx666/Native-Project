-- Schedule each 38-round system league season across a fixed 14-day window.
ALTER TABLE online_league_fixtures
  ADD COLUMN IF NOT EXISTS scheduled_at TIMESTAMPTZ;
CREATE INDEX IF NOT EXISTS online_league_fixtures_schedule_idx
  ON online_league_fixtures(season_id, scheduled_at);
