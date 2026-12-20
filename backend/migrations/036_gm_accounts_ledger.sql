-- PHASE58: isolated server-owned GM balance and immutable ledger.
-- Numbered 036 because 035_vip_tier_schema.sql is already present on main.
CREATE TABLE IF NOT EXISTS gm_accounts (
  account_id UUID PRIMARY KEY REFERENCES accounts(id) ON DELETE RESTRICT,
  balance BIGINT NOT NULL DEFAULT 0 CHECK (balance >= 0),
  currency TEXT NOT NULL DEFAULT 'GM' CHECK (currency = 'GM'),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE IF NOT EXISTS gm_ledger (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  account_id UUID NOT NULL REFERENCES gm_accounts(account_id) ON DELETE RESTRICT,
  idempotency_key TEXT NOT NULL CHECK (length(idempotency_key) BETWEEN 1 AND 160),
  entry_type TEXT NOT NULL CHECK (entry_type IN ('credit','debit','reward','refund','admin_adjustment')),
  amount BIGINT NOT NULL CHECK (amount > 0),
  balance_after BIGINT NOT NULL CHECK (balance_after >= 0),
  reference_type TEXT CHECK (reference_type IS NULL OR length(reference_type) <= 40),
  reference_id TEXT CHECK (reference_id IS NULL OR length(reference_id) <= 120),
  description TEXT NOT NULL CHECK (length(description) BETWEEN 1 AND 240),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE(account_id, idempotency_key)
);
CREATE INDEX IF NOT EXISTS gm_ledger_account_created_idx ON gm_ledger(account_id, created_at DESC, id DESC);
CREATE INDEX IF NOT EXISTS gm_ledger_reference_idx ON gm_ledger(reference_type, reference_id) WHERE reference_id IS NOT NULL;
