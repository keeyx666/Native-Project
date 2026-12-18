-- Persisted server-owned kick-off times and competition calendar metadata.
ALTER TABLE online_league_fixtures
  ADD COLUMN IF NOT EXISTS kickoff_at TIMESTAMPTZ,
  ADD COLUMN IF NOT EXISTS competition_code VARCHAR(8) NOT NULL DEFAULT 'DOMESTIC';
CREATE INDEX IF NOT EXISTS online_league_fixtures_due_idx
  ON online_league_fixtures(kickoff_at, status) WHERE status IN ('scheduled','pending');

-- UEFA competitions are separate from domestic divisions and are system-managed.
CREATE TABLE IF NOT EXISTS online_european_seasons (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  competition_code VARCHAR(8) NOT NULL CHECK (competition_code IN ('UCL','UEL')),
  season_no INTEGER NOT NULL CHECK (season_no > 0),
  status VARCHAR(16) NOT NULL DEFAULT 'forming' CHECK (status IN ('forming','active','completed')),
  starts_at TIMESTAMPTZ,
  ends_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE (competition_code, season_no)
);
CREATE TABLE IF NOT EXISTS online_european_entries (
  season_id UUID NOT NULL REFERENCES online_european_seasons(id) ON DELETE CASCADE,
  account_id BIGINT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  source_season_id UUID NOT NULL REFERENCES online_league_seasons(id) ON DELETE RESTRICT,
  source_position SMALLINT NOT NULL CHECK (source_position BETWEEN 1 AND 8),
  club_name VARCHAR(40) NOT NULL,
  roster_snapshot JSONB NOT NULL,
  roster_sha256 CHAR(64) NOT NULL,
  qualified_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (season_id, account_id),
  UNIQUE (source_season_id, account_id)
);
CREATE TABLE IF NOT EXISTS online_european_fixtures (
  id BIGSERIAL PRIMARY KEY,
  season_id UUID NOT NULL REFERENCES online_european_seasons(id) ON DELETE CASCADE,
  stage VARCHAR(24) NOT NULL CHECK (stage IN ('league_phase','round_of_16','quarter_final','semi_final','final')),
  matchday SMALLINT NOT NULL CHECK (matchday > 0),
  leg SMALLINT NOT NULL DEFAULT 1 CHECK (leg IN (1,2)),
  home_account BIGINT NOT NULL REFERENCES accounts(id) ON DELETE RESTRICT,
  away_account BIGINT NOT NULL REFERENCES accounts(id) ON DELETE RESTRICT,
  kickoff_at TIMESTAMPTZ,
  status VARCHAR(16) NOT NULL DEFAULT 'scheduled' CHECK (status IN ('scheduled','pending','played','void')),
  home_score SMALLINT,
  away_score SMALLINT,
  played_at TIMESTAMPTZ,
  CHECK (home_account <> away_account),
  UNIQUE (season_id, stage, matchday, leg, home_account),
  UNIQUE (season_id, stage, matchday, leg, away_account)
);
CREATE INDEX IF NOT EXISTS online_european_fixtures_due_idx
  ON online_european_fixtures(kickoff_at,status) WHERE status IN ('scheduled','pending');
CREATE TABLE IF NOT EXISTS online_european_standings (
  season_id UUID NOT NULL REFERENCES online_european_seasons(id) ON DELETE CASCADE,
  account_id BIGINT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  played INTEGER NOT NULL DEFAULT 0 CHECK (played >= 0),
  won INTEGER NOT NULL DEFAULT 0 CHECK (won >= 0),
  drawn INTEGER NOT NULL DEFAULT 0 CHECK (drawn >= 0),
  lost INTEGER NOT NULL DEFAULT 0 CHECK (lost >= 0),
  goals_for INTEGER NOT NULL DEFAULT 0 CHECK (goals_for >= 0),
  goals_against INTEGER NOT NULL DEFAULT 0 CHECK (goals_against >= 0),
  points INTEGER NOT NULL DEFAULT 0 CHECK (points >= 0),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (season_id,account_id),
  CHECK (played = won + drawn + lost)
);
