-- Keep one current revision per cloud-save slot so uploads do not scan the history table.
CREATE TABLE IF NOT EXISTS cloud_career_save_heads (
  account_id UUID NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  slot_id VARCHAR(48) NOT NULL CHECK (slot_id ~ '^[a-zA-Z0-9_-]{1,48}$'),
  revision BIGINT NOT NULL CHECK (revision > 0),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (account_id, slot_id)
);

-- Backfill existing saves before the API starts using compare-and-swap on the head row.
INSERT INTO cloud_career_save_heads(account_id, slot_id, revision, updated_at)
SELECT account_id, slot_id, MAX(revision), MAX(created_at)
FROM cloud_career_saves
GROUP BY account_id, slot_id
ON CONFLICT (account_id, slot_id) DO UPDATE
SET revision = GREATEST(cloud_career_save_heads.revision, EXCLUDED.revision),
    updated_at = GREATEST(cloud_career_save_heads.updated_at, EXCLUDED.updated_at);
