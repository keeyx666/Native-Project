CREATE TABLE IF NOT EXISTS competitive_save_validation_events (
  id BIGSERIAL PRIMARY KEY,
  account_id UUID NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  roster_version TEXT NOT NULL CHECK (length(roster_version) BETWEEN 1 AND 64),
  submitted_sha256 CHAR(64) NOT NULL CHECK (submitted_sha256 ~ '^[0-9a-f]{64}$'),
  eligible BOOLEAN NOT NULL,
  reason TEXT NOT NULL CHECK (reason IN ('player_editor_used','invalid_roster_version','invalid_roster_digest','baseline_unavailable','roster_mismatch','verified_roster_match','server_verification_unavailable')),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS competitive_save_validation_events_account_created_idx
  ON competitive_save_validation_events(account_id, created_at DESC);
