-- Device-token registry for authenticated KeeyX push delivery.
CREATE TABLE IF NOT EXISTS push_device_tokens (
  id BIGSERIAL PRIMARY KEY,
  account_id BIGINT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  token_hash CHAR(64) NOT NULL UNIQUE,
  token TEXT NOT NULL CHECK (length(token) BETWEEN 40 AND 4096),
  platform TEXT NOT NULL CHECK (platform IN ('android')),
  active BOOLEAN NOT NULL DEFAULT true,
  last_seen_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS push_device_tokens_account_active_idx
  ON push_device_tokens(account_id,active) WHERE active=true;
