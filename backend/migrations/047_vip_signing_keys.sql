-- Persist a server-generated VIP signing key encrypted with an independent Railway secret.
CREATE TABLE IF NOT EXISTS keeyx_vip_signing_keys (
  key_id SMALLINT PRIMARY KEY CHECK (key_id = 1),
  algorithm VARCHAR(32) NOT NULL CHECK (algorithm = 'RSA-SHA256'),
  private_key_ciphertext BYTEA NOT NULL,
  private_key_iv BYTEA NOT NULL CHECK (octet_length(private_key_iv) = 12),
  private_key_auth_tag BYTEA NOT NULL CHECK (octet_length(private_key_auth_tag) = 16),
  public_key_spki_base64 TEXT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
