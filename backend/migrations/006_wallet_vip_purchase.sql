CREATE TABLE IF NOT EXISTS wallet_vip_purchases (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  account_id UUID NOT NULL REFERENCES accounts(id) ON DELETE RESTRICT,
  idempotency_key UUID NOT NULL,
  plan_id TEXT NOT NULL CHECK (plan_id IN ('vip-7d','vip-14d','vip-30d','vip-90d','vip-120d','vip-180d','vip-365d')),
  amount BIGINT NOT NULL CHECK (amount > 0),
  currency CHAR(3) NOT NULL DEFAULT 'IDR' CHECK (currency = 'IDR'),
  status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending','paid','failed')),
  vip_expires_at BIGINT,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  paid_at TIMESTAMPTZ,
  UNIQUE(account_id, idempotency_key)
);
ALTER TABLE wallet_ledger ADD COLUMN IF NOT EXISTS vip_purchase_id UUID UNIQUE REFERENCES wallet_vip_purchases(id) ON DELETE RESTRICT;
CREATE INDEX IF NOT EXISTS wallet_vip_purchases_account_created_idx ON wallet_vip_purchases(account_id, created_at DESC);
