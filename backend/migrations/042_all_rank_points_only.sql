-- Mark new All Rank matches as points-only. Legacy matches keep their historical settlement behavior.
ALTER TABLE online_matches
  ADD COLUMN IF NOT EXISTS all_rank_points_only BOOLEAN NOT NULL DEFAULT FALSE;
