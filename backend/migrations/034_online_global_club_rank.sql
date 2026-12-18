-- One global club ladder shared by every authenticated Online user and match mode.
CREATE TABLE IF NOT EXISTS online_global_club_rank (
  account_id UUID PRIMARY KEY REFERENCES accounts(id) ON DELETE CASCADE,
  club_name VARCHAR(80) NOT NULL,
  matches INTEGER NOT NULL DEFAULT 0 CHECK (matches >= 0),
  wins INTEGER NOT NULL DEFAULT 0 CHECK (wins >= 0),
  draws INTEGER NOT NULL DEFAULT 0 CHECK (draws >= 0),
  losses INTEGER NOT NULL DEFAULT 0 CHECK (losses >= 0),
  goals_for INTEGER NOT NULL DEFAULT 0 CHECK (goals_for >= 0),
  goals_against INTEGER NOT NULL DEFAULT 0 CHECK (goals_against >= 0),
  points INTEGER NOT NULL DEFAULT 0 CHECK (points >= 0),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CHECK (wins + draws + losses = matches)
);
CREATE INDEX IF NOT EXISTS online_global_club_rank_order_idx
  ON online_global_club_rank(points DESC, (goals_for-goals_against) DESC, goals_for DESC, wins DESC);
