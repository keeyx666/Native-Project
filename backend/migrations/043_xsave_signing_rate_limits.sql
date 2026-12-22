-- Persistent per-account quota for expensive password-free Xsave signing requests.
CREATE TABLE IF NOT EXISTS xsave_signing_rate_limits (
  account_id UUID PRIMARY KEY REFERENCES accounts(id) ON DELETE CASCADE,
  minute_window TIMESTAMPTZ NOT NULL DEFAULT date_trunc('minute', now()),
  minute_count INTEGER NOT NULL DEFAULT 0 CHECK (minute_count >= 0),
  day_window TIMESTAMPTZ NOT NULL DEFAULT date_trunc('day', now()),
  day_count INTEGER NOT NULL DEFAULT 0 CHECK (day_count >= 0),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
