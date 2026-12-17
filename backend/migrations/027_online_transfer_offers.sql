-- Server-mediated player transfer proposals; only recipient acceptance mutates rosters.
CREATE TABLE IF NOT EXISTS online_player_transfer_offers (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  season_id UUID NOT NULL REFERENCES online_league_seasons(id) ON DELETE CASCADE,
  from_account BIGINT NOT NULL REFERENCES accounts(id) ON DELETE RESTRICT,
  to_account BIGINT NOT NULL REFERENCES accounts(id) ON DELETE RESTRICT,
  player_key TEXT NOT NULL CHECK (length(player_key) BETWEEN 1 AND 180),
  status VARCHAR(12) NOT NULL DEFAULT 'pending' CHECK (status IN ('pending','accepted','rejected','expired')),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  expires_at TIMESTAMPTZ NOT NULL DEFAULT now() + interval '7 days',
  resolved_at TIMESTAMPTZ,
  CHECK (from_account <> to_account)
);
CREATE INDEX IF NOT EXISTS online_transfer_offers_recipient_idx ON online_player_transfer_offers(to_account,status,created_at DESC);
CREATE UNIQUE INDEX IF NOT EXISTS online_transfer_one_pending_player_idx ON online_player_transfer_offers(season_id,player_key) WHERE status='pending';
