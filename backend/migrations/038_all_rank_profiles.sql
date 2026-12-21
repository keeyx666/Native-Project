-- All Rank club identity and official roster are independent from Online League membership.
CREATE TABLE IF NOT EXISTS all_rank_profiles (
  account_id UUID PRIMARY KEY REFERENCES accounts(id) ON DELETE CASCADE,
  club_id VARCHAR(80) NOT NULL,
  club_name VARCHAR(40) NOT NULL,
  roster_snapshot JSONB NOT NULL,
  roster_sha256 CHAR(64) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CHECK (jsonb_typeof(roster_snapshot)='array'),
  CHECK (jsonb_array_length(roster_snapshot)=30)
);
CREATE INDEX IF NOT EXISTS all_rank_profiles_club_idx ON all_rank_profiles(club_id);
