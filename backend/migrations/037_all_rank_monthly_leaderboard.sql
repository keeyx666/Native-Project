-- All Rank global club leaderboard. Monthly periods are keyed by WIB calendar month.
CREATE TABLE IF NOT EXISTS all_rank_monthly_matches (
  match_id UUID PRIMARY KEY REFERENCES online_matches(id) ON DELETE RESTRICT,
  period_start DATE NOT NULL,
  home_account UUID NOT NULL REFERENCES accounts(id) ON DELETE RESTRICT,
  away_account UUID NOT NULL REFERENCES accounts(id) ON DELETE RESTRICT,
  home_score SMALLINT NOT NULL CHECK (home_score >= 0),
  away_score SMALLINT NOT NULL CHECK (away_score >= 0),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CHECK (home_account <> away_account)
);
CREATE INDEX IF NOT EXISTS all_rank_monthly_matches_period_idx
  ON all_rank_monthly_matches(period_start,created_at DESC);
CREATE TABLE IF NOT EXISTS all_rank_monthly_standings (
  period_start DATE NOT NULL,
  account_id UUID NOT NULL REFERENCES accounts(id) ON DELETE RESTRICT,
  club_name VARCHAR(80) NOT NULL,
  played INTEGER NOT NULL DEFAULT 0 CHECK (played >= 0),
  won INTEGER NOT NULL DEFAULT 0 CHECK (won >= 0),
  drawn INTEGER NOT NULL DEFAULT 0 CHECK (drawn >= 0),
  lost INTEGER NOT NULL DEFAULT 0 CHECK (lost >= 0),
  goals_for INTEGER NOT NULL DEFAULT 0 CHECK (goals_for >= 0),
  goals_against INTEGER NOT NULL DEFAULT 0 CHECK (goals_against >= 0),
  points INTEGER NOT NULL DEFAULT 0 CHECK (points >= 0),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY(period_start,account_id),
  CHECK (played=won+drawn+lost)
);
CREATE INDEX IF NOT EXISTS all_rank_monthly_standings_order_idx
  ON all_rank_monthly_standings(period_start,points DESC,(goals_for-goals_against) DESC,goals_for DESC,won DESC,club_name ASC);
