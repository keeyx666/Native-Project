CREATE TABLE IF NOT EXISTS admin_security_events (
  id BIGSERIAL PRIMARY KEY,
  account_id UUID REFERENCES accounts(id) ON DELETE SET NULL,
  event TEXT NOT NULL,
  severity TEXT NOT NULL CHECK (severity IN ('info','warning','critical')),
  ip_hash CHAR(64),
  details JSONB NOT NULL DEFAULT '{}'::jsonb,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS admin_security_events_created_idx ON admin_security_events(created_at DESC);
CREATE INDEX IF NOT EXISTS admin_security_events_severity_idx ON admin_security_events(severity,created_at DESC);
CREATE TABLE IF NOT EXISTS admin_rate_limits (
  bucket_key CHAR(64) PRIMARY KEY,
  window_started TIMESTAMPTZ NOT NULL,
  count INTEGER NOT NULL CHECK (count >= 0)
);
