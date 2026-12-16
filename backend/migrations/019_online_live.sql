-- Laga online realtime: jam laga dari server dan log aksi pelatih (taktik / pergantian).
ALTER TABLE online_queue ADD COLUMN IF NOT EXISTS live BOOLEAN NOT NULL DEFAULT false;
ALTER TABLE online_matches ADD COLUMN IF NOT EXISTS live BOOLEAN NOT NULL DEFAULT false;
ALTER TABLE online_matches ADD COLUMN IF NOT EXISTS started_at TIMESTAMPTZ;
CREATE TABLE IF NOT EXISTS online_live_events (
  id BIGSERIAL PRIMARY KEY,
  match_id UUID NOT NULL REFERENCES online_matches(id) ON DELETE CASCADE,
  minute INTEGER NOT NULL CHECK (minute BETWEEN 1 AND 90),
  side SMALLINT NOT NULL CHECK (side IN (0,1)),
  kind CHAR(1) NOT NULL CHECK (kind IN ('T','S')),
  payload JSONB NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS online_live_events_match_idx ON online_live_events(match_id, id);
