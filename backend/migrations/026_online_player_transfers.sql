-- Auditable, server-owned transfer history for system-managed online league rosters.
-- Transfer execution is deliberately separate; this ledger never accepts client-written events.
CREATE TABLE IF NOT EXISTS online_player_transfers (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  season_id UUID NOT NULL REFERENCES online_league_seasons(id) ON DELETE CASCADE,
  division SMALLINT NOT NULL CHECK (division BETWEEN 1 AND 10),
  player_key TEXT NOT NULL CHECK (length(player_key) BETWEEN 1 AND 180),
  player_name TEXT NOT NULL CHECK (length(player_name) BETWEEN 1 AND 100),
  from_account BIGINT NOT NULL REFERENCES accounts(id) ON DELETE RESTRICT,
  to_account BIGINT NOT NULL REFERENCES accounts(id) ON DELETE RESTRICT,
  from_club VARCHAR(40) NOT NULL,
  to_club VARCHAR(40) NOT NULL,
  transfer_type VARCHAR(16) NOT NULL DEFAULT 'club_move' CHECK (transfer_type IN ('club_move','free_agent')),
  recorded_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CHECK (from_account <> to_account)
);
CREATE INDEX IF NOT EXISTS online_player_transfers_season_time_idx
  ON online_player_transfers(season_id, recorded_at DESC);
CREATE INDEX IF NOT EXISTS online_player_transfers_player_idx
  ON online_player_transfers(player_key, recorded_at DESC);
