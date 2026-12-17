-- Persistent online league seasons. All ownership and standings are server-side.
CREATE TABLE IF NOT EXISTS online_leagues (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  code VARCHAR(12) NOT NULL UNIQUE,
  name VARCHAR(80) NOT NULL,
  division SMALLINT NOT NULL DEFAULT 10 CHECK (division BETWEEN 1 AND 10),
  status VARCHAR(16) NOT NULL DEFAULT 'forming' CHECK (status IN ('forming','active','completed','archived')),
  created_by BIGINT NOT NULL REFERENCES accounts(id) ON DELETE RESTRICT,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE IF NOT EXISTS online_league_seasons (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  league_id UUID NOT NULL REFERENCES online_leagues(id) ON DELETE CASCADE,
  season_no INTEGER NOT NULL CHECK (season_no > 0),
  status VARCHAR(16) NOT NULL DEFAULT 'forming' CHECK (status IN ('forming','active','completed')),
  starts_at TIMESTAMPTZ,
  ends_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE (league_id, season_no)
);
CREATE TABLE IF NOT EXISTS online_league_members (
  season_id UUID NOT NULL REFERENCES online_league_seasons(id) ON DELETE CASCADE,
  account_id BIGINT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  club_name VARCHAR(40) NOT NULL,
  roster_snapshot JSONB NOT NULL,
  roster_sha256 CHAR(64) NOT NULL,
  joined_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (season_id, account_id)
);
CREATE TABLE IF NOT EXISTS online_league_fixtures (
  id BIGSERIAL PRIMARY KEY,
  season_id UUID NOT NULL REFERENCES online_league_seasons(id) ON DELETE CASCADE,
  round_no INTEGER NOT NULL CHECK (round_no > 0),
  home_account BIGINT NOT NULL REFERENCES accounts(id) ON DELETE RESTRICT,
  away_account BIGINT NOT NULL REFERENCES accounts(id) ON DELETE RESTRICT,
  match_id UUID REFERENCES online_matches(id) ON DELETE SET NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'scheduled' CHECK (status IN ('scheduled','pending','played','void')),
  home_score SMALLINT,
  away_score SMALLINT,
  played_at TIMESTAMPTZ,
  CHECK (home_account <> away_account),
  UNIQUE (season_id, round_no, home_account),
  UNIQUE (season_id, round_no, away_account)
);
CREATE TABLE IF NOT EXISTS online_league_standings (
  season_id UUID NOT NULL REFERENCES online_league_seasons(id) ON DELETE CASCADE,
  account_id BIGINT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  played INTEGER NOT NULL DEFAULT 0 CHECK (played >= 0),
  won INTEGER NOT NULL DEFAULT 0 CHECK (won >= 0),
  drawn INTEGER NOT NULL DEFAULT 0 CHECK (drawn >= 0),
  lost INTEGER NOT NULL DEFAULT 0 CHECK (lost >= 0),
  goals_for INTEGER NOT NULL DEFAULT 0 CHECK (goals_for >= 0),
  goals_against INTEGER NOT NULL DEFAULT 0 CHECK (goals_against >= 0),
  points INTEGER NOT NULL DEFAULT 0 CHECK (points >= 0),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (season_id, account_id),
  CHECK (played = won + drawn + lost)
);
CREATE INDEX IF NOT EXISTS online_league_seasons_status_idx ON online_league_seasons(status, created_at);
CREATE INDEX IF NOT EXISTS online_league_fixtures_round_idx ON online_league_fixtures(season_id, round_no, status);
CREATE INDEX IF NOT EXISTS online_league_standings_order_idx ON online_league_standings(season_id, points DESC, (goals_for-goals_against) DESC, goals_for DESC);
-- Canonical player values are populated only by trusted release/import tooling.
CREATE TABLE IF NOT EXISTS competitive_player_baselines (
  catalog_version VARCHAR(64) NOT NULL,
  card_id VARCHAR(160) NOT NULL,
  serial_id VARCHAR(20) NOT NULL,
  player_data JSONB NOT NULL,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  source_ref VARCHAR(160) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (catalog_version, card_id, serial_id)
);
CREATE INDEX IF NOT EXISTS competitive_player_baselines_active_idx ON competitive_player_baselines(catalog_version, active);
