-- Server-owned roster fingerprints. Only trusted release tooling should write this table.
CREATE TABLE IF NOT EXISTS competitive_roster_baselines (
  roster_version TEXT PRIMARY KEY,
  roster_sha256 CHAR(64) NOT NULL CHECK (roster_sha256 ~ '^[0-9a-f]{64}$'),
  active BOOLEAN NOT NULL DEFAULT false,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_by TEXT NOT NULL DEFAULT 'release-tool'
);
CREATE INDEX IF NOT EXISTS competitive_roster_baselines_active_idx
  ON competitive_roster_baselines(active) WHERE active = true;
