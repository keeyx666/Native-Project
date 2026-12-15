CREATE TABLE IF NOT EXISTS wallet_accounts (
  account_id UUID PRIMARY KEY REFERENCES accounts(id) ON DELETE RESTRICT,
  balance BIGINT NOT NULL DEFAULT 0 CHECK (balance >= 0),
  currency CHAR(3) NOT NULL DEFAULT 'IDR' CHECK (currency = 'IDR'),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE IF NOT EXISTS wallet_topups (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  account_id UUID NOT NULL REFERENCES accounts(id) ON DELETE RESTRICT,
  amount BIGINT NOT NULL CHECK (amount BETWEEN 10000 AND 5000000),
  currency CHAR(3) NOT NULL CHECK (currency = 'IDR'),
  status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending','paid','failed')),
  provider TEXT NOT NULL CHECK (provider = 'midtrans'),
  provider_order_id TEXT UNIQUE,
  provider_reference TEXT,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  paid_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS wallet_topups_account_created_idx ON wallet_topups(account_id, created_at DESC);
CREATE INDEX IF NOT EXISTS wallet_topups_pending_idx ON wallet_topups(account_id, created_at) WHERE status='pending';
CREATE TABLE IF NOT EXISTS wallet_ledger (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  account_id UUID NOT NULL REFERENCES accounts(id) ON DELETE RESTRICT,
  topup_id UUID UNIQUE REFERENCES wallet_topups(id) ON DELETE RESTRICT,
  entry_type TEXT NOT NULL CHECK (entry_type IN ('credit','debit','refund','adjustment')),
  amount BIGINT NOT NULL CHECK (amount > 0),
  currency CHAR(3) NOT NULL CHECK (currency = 'IDR'),
  description TEXT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS wallet_ledger_account_created_idx ON wallet_ledger(account_id, created_at DESC);
