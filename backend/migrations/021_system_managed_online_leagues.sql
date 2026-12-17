-- KeeyX owns the online league catalogue; players cannot create or invite into leagues.
ALTER TABLE online_leagues ALTER COLUMN created_by DROP NOT NULL;
ALTER TABLE online_leagues ADD COLUMN IF NOT EXISTS is_system BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE online_leagues ADD COLUMN IF NOT EXISTS pool_no INTEGER;
CREATE UNIQUE INDEX IF NOT EXISTS online_leagues_system_pool_uq
  ON online_leagues(division,pool_no) WHERE is_system=true;
CREATE INDEX IF NOT EXISTS online_leagues_system_open_idx
  ON online_leagues(division,status,created_at) WHERE is_system=true;
