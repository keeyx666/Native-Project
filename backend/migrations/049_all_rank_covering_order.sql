-- Cover the complete deterministic All Rank ordering, including the final account_id tie-break.
-- This supports the top-100 ordered read and the rank-before-current-account count.
CREATE INDEX IF NOT EXISTS all_rank_monthly_standings_rank_idx
  ON all_rank_monthly_standings(
    period_start,
    points DESC,
    (goals_for-goals_against) DESC,
    goals_for DESC,
    won DESC,
    club_name ASC,
    account_id ASC
  );
