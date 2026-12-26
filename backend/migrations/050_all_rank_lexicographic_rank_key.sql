-- Store the All Rank display ordering as a single ascending lexicographic key.
-- That lets the current-account rank query count rows ahead with one bounded index range.
CREATE INDEX IF NOT EXISTS all_rank_monthly_standings_rank_key_idx
  ON all_rank_monthly_standings(
    period_start,
    ((-points)),
    ((goals_against-goals_for)),
    ((-goals_for)),
    ((-won)),
    club_name ASC,
    account_id ASC
  );
