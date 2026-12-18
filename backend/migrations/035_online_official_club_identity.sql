-- Preserve real club identity independently from account ownership.
-- Multiple accounts may select the same official club; do not add a uniqueness constraint.
ALTER TABLE online_league_members ADD COLUMN IF NOT EXISTS club_id BIGINT;
ALTER TABLE online_global_club_rank ADD COLUMN IF NOT EXISTS club_id BIGINT;
CREATE INDEX IF NOT EXISTS online_league_members_club_id_idx ON online_league_members(club_id);
CREATE INDEX IF NOT EXISTS online_global_club_rank_club_id_idx ON online_global_club_rank(club_id);
