CREATE TABLE IF NOT EXISTS admin_security (
  account_id UUID PRIMARY KEY REFERENCES accounts(id) ON DELETE CASCADE,
  totp_secret_enc TEXT,
  totp_enabled BOOLEAN NOT NULL DEFAULT false,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CHECK (totp_enabled = false OR totp_secret_enc IS NOT NULL)
);
