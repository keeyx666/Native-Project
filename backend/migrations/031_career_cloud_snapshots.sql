CREATE TABLE IF NOT EXISTS career_cloud_snapshots (
  account_id UUID PRIMARY KEY REFERENCES accounts(id) ON DELETE CASCADE,
  revision BIGINT NOT NULL DEFAULT 1 CHECK (revision > 0),
  snapshot JSONB NOT NULL,
  checksum_sha256 TEXT NOT NULL CHECK (length(checksum_sha256) = 64),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CHECK (pg_column_size(snapshot) <= 67108864)
);
CREATE INDEX IF NOT EXISTS career_cloud_snapshots_updated_idx ON career_cloud_snapshots(updated_at);
