-- Per-season online club transfer budgets and negotiated fees. Offline ML finances are untouched.
ALTER TABLE online_player_transfer_offers ADD COLUMN IF NOT EXISTS transfer_fee BIGINT NOT NULL DEFAULT 0 CHECK (transfer_fee >= 0 AND transfer_fee <= 1000000000);
CREATE TABLE IF NOT EXISTS online_league_club_budgets (
  season_id UUID NOT NULL REFERENCES online_league_seasons(id) ON DELETE CASCADE,
  account_id BIGINT NOT NULL REFERENCES accounts(id) ON DELETE RESTRICT,
  balance BIGINT NOT NULL DEFAULT 100000000 CHECK (balance >= 0 AND balance <= 1000000000000),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (season_id, account_id)
);
INSERT INTO online_league_club_budgets(season_id,account_id,balance)
SELECT season_id,account_id,100000000 FROM online_league_members
ON CONFLICT (season_id,account_id) DO NOTHING;
CREATE INDEX IF NOT EXISTS online_league_club_budgets_account_idx ON online_league_club_budgets(account_id,season_id);
