-- Keep the revision-head table synchronized with legacy and current API writers.
-- Install the trigger before the final backfill so concurrent legacy inserts cannot be missed.
CREATE OR REPLACE FUNCTION sync_cloud_career_save_head()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
  INSERT INTO cloud_career_save_heads(account_id, slot_id, revision, updated_at)
  VALUES(NEW.account_id, NEW.slot_id, NEW.revision, NEW.created_at)
  ON CONFLICT (account_id, slot_id) DO UPDATE
  SET revision = GREATEST(cloud_career_save_heads.revision, EXCLUDED.revision),
      updated_at = GREATEST(cloud_career_save_heads.updated_at, EXCLUDED.updated_at)
  WHERE cloud_career_save_heads.revision < EXCLUDED.revision;
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS cloud_career_save_head_sync ON cloud_career_saves;
CREATE TRIGGER cloud_career_save_head_sync
AFTER INSERT ON cloud_career_saves
FOR EACH ROW EXECUTE FUNCTION sync_cloud_career_save_head();

-- Catch writes that may have committed between migration 051's initial backfill
-- and installation of this trigger. The GREATEST upsert is safe with concurrent inserts.
INSERT INTO cloud_career_save_heads(account_id, slot_id, revision, updated_at)
SELECT account_id, slot_id, MAX(revision), MAX(created_at)
FROM cloud_career_saves
GROUP BY account_id, slot_id
ON CONFLICT (account_id, slot_id) DO UPDATE
SET revision = GREATEST(cloud_career_save_heads.revision, EXCLUDED.revision),
    updated_at = GREATEST(cloud_career_save_heads.updated_at, EXCLUDED.updated_at);
