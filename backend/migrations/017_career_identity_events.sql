-- Server-authored career identity events. No client route may insert these rows.
CREATE TABLE IF NOT EXISTS career_identity_events (
  id BIGSERIAL PRIMARY KEY,
  account_id BIGINT NOT NULL,
  career_id VARCHAR(128) NOT NULL,
  card_id VARCHAR(160) NOT NULL,
  serial_id VARCHAR(20) NOT NULL,
  origin VARCHAR(24) NOT NULL CHECK (origin IN ('newgen','youth_academy','regenerated')),
  event_ref VARCHAR(160) NOT NULL UNIQUE,
  evidence_sha256 CHAR(64) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  UNIQUE(account_id, career_id, card_id, serial_id)
);
CREATE INDEX IF NOT EXISTS career_identity_events_lookup_idx
  ON career_identity_events(account_id, career_id, card_id, serial_id);
