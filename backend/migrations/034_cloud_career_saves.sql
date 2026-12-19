CREATE TABLE IF NOT EXISTS cloud_career_saves (
  account_id UUID NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  slot_id VARCHAR(48) NOT NULL CHECK (slot_id ~ '^[a-zA-Z0-9_-]{1,48}$'),
  revision BIGINT NOT NULL CHECK (revision > 0),
  payload BYTEA NOT NULL,
  payload_sha256 CHAR(64) NOT NULL CHECK (payload_sha256 ~ '^[0-9a-f]{64}$'),
  payload_bytes INTEGER NOT NULL CHECK (payload_bytes > 0 AND payload_bytes <= 73400320),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (account_id, slot_id, revision)
);
CREATE INDEX IF NOT EXISTS cloud_career_saves_latest_idx
  ON cloud_career_saves(account_id, slot_id, revision DESC);
