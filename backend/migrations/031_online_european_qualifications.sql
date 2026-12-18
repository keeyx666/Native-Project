-- Server-owned European competition qualification records.
-- A Division 1 final table grants UCL places 1-4 and UEL places 5-8.
CREATE TABLE IF NOT EXISTS online_competition_qualifications (
  id BIGSERIAL PRIMARY KEY,
  season_id UUID NOT NULL REFERENCES online_league_seasons(id) ON DELETE CASCADE,
  account_id BIGINT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  competition VARCHAR(8) NOT NULL CHECK (competition IN ('UCL','UEL')),
  final_position SMALLINT NOT NULL CHECK (final_position BETWEEN 1 AND 20),
  club_name VARCHAR(40) NOT NULL,
  roster_snapshot JSONB NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE (season_id,account_id,competition),
  CHECK ((competition='UCL' AND final_position BETWEEN 1 AND 4)
      OR (competition='UEL' AND final_position BETWEEN 5 AND 8))
);
CREATE INDEX IF NOT EXISTS online_competition_qualifications_account_idx
  ON online_competition_qualifications(account_id,created_at DESC);
