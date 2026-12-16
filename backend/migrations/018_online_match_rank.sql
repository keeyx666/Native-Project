-- Laga simulasi online: antrean lawan, laga terverifikasi dua sisi, dan rank pemain (top skor, assist, pemain terbaik).
CREATE TABLE IF NOT EXISTS online_queue (
  account_id UUID PRIMARY KEY REFERENCES accounts(id) ON DELETE CASCADE,
  team JSONB NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE IF NOT EXISTS online_matches (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  home_account UUID NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  away_account UUID NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  home_team JSONB NOT NULL,
  away_team JSONB NOT NULL,
  home_seen BOOLEAN NOT NULL DEFAULT false,
  away_seen BOOLEAN NOT NULL DEFAULT false,
  home_report JSONB,
  away_report JSONB,
  status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending','done','void')),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CHECK (home_account <> away_account)
);
CREATE INDEX IF NOT EXISTS online_matches_home_idx ON online_matches(home_account, created_at DESC);
CREATE INDEX IF NOT EXISTS online_matches_away_idx ON online_matches(away_account, created_at DESC);
CREATE TABLE IF NOT EXISTS online_player_stats (
  player_key TEXT PRIMARY KEY,
  name TEXT NOT NULL,
  club TEXT NOT NULL,
  goals INTEGER NOT NULL DEFAULT 0,
  assists INTEGER NOT NULL DEFAULT 0,
  matches INTEGER NOT NULL DEFAULT 0,
  rating_sum NUMERIC(10,2) NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS online_stats_goals_idx ON online_player_stats(goals DESC, assists DESC);
CREATE INDEX IF NOT EXISTS online_stats_assists_idx ON online_player_stats(assists DESC, goals DESC);
