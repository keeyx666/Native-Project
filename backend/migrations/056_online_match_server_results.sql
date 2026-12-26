-- Persist a verifiable server-generated result for deterministic live online matches.
CREATE TABLE IF NOT EXISTS online_match_results (
  match_id UUID PRIMARY KEY REFERENCES online_matches(id) ON DELETE CASCADE,
  protocol_version SMALLINT NOT NULL CHECK (protocol_version = 1),
  engine_version VARCHAR(64) NOT NULL,
  seed VARCHAR(32) NOT NULL,
  home_score SMALLINT NOT NULL CHECK (home_score BETWEEN 0 AND 30),
  away_score SMALLINT NOT NULL CHECK (away_score BETWEEN 0 AND 30),
  goals JSONB NOT NULL,
  team_snapshot_sha256 CHAR(64) NOT NULL CHECK (team_snapshot_sha256 ~ '^[0-9a-f]{64}$'),
  event_log_sha256 CHAR(64) NOT NULL CHECK (event_log_sha256 ~ '^[0-9a-f]{64}$'),
  payload_canonical TEXT NOT NULL,
  result_sha256 CHAR(64) NOT NULL CHECK (result_sha256 ~ '^[0-9a-f]{64}$'),
  signature_algorithm VARCHAR(24) NOT NULL CHECK (signature_algorithm = 'HMAC-SHA256'),
  signature_key_id VARCHAR(64) NOT NULL,
  signature_base64 VARCHAR(128) NOT NULL,
  verified_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
