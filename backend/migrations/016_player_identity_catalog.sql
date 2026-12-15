-- Trusted catalog entries are populated only by release/admin tooling, never by clients.
CREATE TABLE IF NOT EXISTS player_identity_catalog (
  catalog_version VARCHAR(64) NOT NULL,
  card_id VARCHAR(160) NOT NULL,
  serial_id VARCHAR(20) NOT NULL,
  source VARCHAR(32) NOT NULL CHECK (source IN ('official_roster','licensed_feed','approved_import')),
  source_ref VARCHAR(160),
  active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  PRIMARY KEY (catalog_version, card_id, serial_id)
);
CREATE INDEX IF NOT EXISTS player_identity_catalog_active_idx
  ON player_identity_catalog (catalog_version, active);

-- Career-generated players require a server-recorded lineage event; clients cannot self-register.
CREATE TABLE IF NOT EXISTS player_identity_lineage (
  id BIGSERIAL PRIMARY KEY,
  account_id BIGINT NOT NULL,
  career_id VARCHAR(128) NOT NULL,
  card_id VARCHAR(160) NOT NULL,
  serial_id VARCHAR(20) NOT NULL,
  origin VARCHAR(24) NOT NULL CHECK (origin IN ('newgen','youth_academy','regenerated')),
  event_ref VARCHAR(160) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  UNIQUE (account_id, career_id, card_id, serial_id),
  UNIQUE (event_ref)
);
CREATE INDEX IF NOT EXISTS player_identity_lineage_career_idx
  ON player_identity_lineage (account_id, career_id);
