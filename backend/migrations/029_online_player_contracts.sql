-- Online-only player contracts and weekly wage ceilings. Offline Master League finances are untouched.
CREATE TABLE IF NOT EXISTS online_league_wage_budgets (
  season_id UUID NOT NULL REFERENCES online_league_seasons(id) ON DELETE CASCADE,
  account_id BIGINT NOT NULL REFERENCES accounts(id) ON DELETE RESTRICT,
  weekly_cap BIGINT NOT NULL DEFAULT 1000000 CHECK (weekly_cap >= 0 AND weekly_cap <= 1000000000000),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (season_id, account_id)
);
INSERT INTO online_league_wage_budgets(season_id,account_id,weekly_cap)
SELECT season_id,account_id,1000000 FROM online_league_members
ON CONFLICT (season_id,account_id) DO NOTHING;
CREATE TABLE IF NOT EXISTS online_player_contracts (
  season_id UUID NOT NULL REFERENCES online_league_seasons(id) ON DELETE CASCADE,
  account_id BIGINT NOT NULL REFERENCES accounts(id) ON DELETE RESTRICT,
  player_key TEXT NOT NULL CHECK (length(player_key) BETWEEN 1 AND 180),
  weekly_wage BIGINT NOT NULL CHECK (weekly_wage >= 0 AND weekly_wage <= 1000000000),
  weeks_remaining SMALLINT NOT NULL CHECK (weeks_remaining BETWEEN 1 AND 260),
  signed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (season_id,account_id,player_key),
  FOREIGN KEY (season_id,account_id) REFERENCES online_league_members(season_id,account_id) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS online_player_contracts_payroll_idx ON online_player_contracts(season_id,account_id);
