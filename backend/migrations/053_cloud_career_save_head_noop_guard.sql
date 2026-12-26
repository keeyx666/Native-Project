-- Avoid rewriting the cloud-save revision head when the current API writer
-- has already advanced it before inserting the corresponding history row.
-- Legacy writers still advance the head when they insert a newer revision.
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
