-- VIP tiers and KXP wallet are additive. Existing IDR wallet and historical payments remain unchanged.
ALTER TABLE accounts
  ADD COLUMN IF NOT EXISTS vip_tier TEXT;

ALTER TABLE accounts
  DROP CONSTRAINT IF EXISTS accounts_vip_tier_check;
ALTER TABLE accounts
  ADD CONSTRAINT accounts_vip_tier_check
  CHECK (vip_tier IS NULL OR vip_tier IN ('silver','gold','ultimate'));

-- Preserve access for legacy active VIP accounts by mapping them to the base tier.
UPDATE accounts SET vip_tier='silver' WHERE vip_active=true AND vip_expires_at>extract(epoch from now())::bigint AND vip_tier IS NULL;

ALTER TABLE payment_orders
  DROP CONSTRAINT IF EXISTS payment_orders_plan_id_check;
ALTER TABLE payment_orders
  ADD CONSTRAINT payment_orders_plan_id_check
  CHECK (plan_id IN (
    'vip-7d','vip-14d','vip-30d','vip-90d','vip-120d','vip-180d','vip-365d',
    'silver-30d','gold-30d','ultimate-30d','gold-90d','ultimate-365d'
  ));

ALTER TABLE payment_orders
  ADD COLUMN IF NOT EXISTS vip_tier TEXT;
ALTER TABLE payment_orders
  DROP CONSTRAINT IF EXISTS payment_orders_vip_tier_check;
ALTER TABLE payment_orders
  ADD CONSTRAINT payment_orders_vip_tier_check
  CHECK (vip_tier IS NULL OR vip_tier IN ('silver','gold','ultimate'));

CREATE TABLE IF NOT EXISTS vip_tier_catalog (
  plan_id TEXT PRIMARY KEY,
  tier TEXT NOT NULL CHECK (tier IN ('silver','gold','ultimate')),
  days INTEGER NOT NULL CHECK (days IN (30,90,365)),
  amount BIGINT NOT NULL CHECK (amount BETWEEN 1000 AND 100000000),
  currency CHAR(3) NOT NULL DEFAULT 'IDR' CHECK (currency = 'IDR'),
  enabled BOOLEAN NOT NULL DEFAULT true,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE(tier, days)
);

-- Initial proposed packages based on the earlier product discussion.
-- Prices remain editable through a future audited admin workflow.
INSERT INTO vip_tier_catalog(plan_id,tier,days,amount,currency) VALUES
  ('silver-30d','silver',30,15000,'IDR'),
  ('gold-30d','gold',30,25000,'IDR'),
  ('ultimate-30d','ultimate',30,40000,'IDR'),
  ('gold-90d','gold',90,65000,'IDR'),
  ('ultimate-365d','ultimate',365,299000,'IDR')
ON CONFLICT(plan_id) DO NOTHING;

-- Dedicated KXP ledger: never reinterpret legacy IDR wallet balances as KXP.
CREATE TABLE IF NOT EXISTS kxp_wallet_accounts (
  account_id UUID PRIMARY KEY REFERENCES accounts(id) ON DELETE RESTRICT,
  balance BIGINT NOT NULL DEFAULT 0 CHECK (balance >= 0),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS kxp_wallet_ledger (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  account_id UUID NOT NULL REFERENCES accounts(id) ON DELETE RESTRICT,
  entry_type TEXT NOT NULL CHECK (entry_type IN ('credit','debit','refund','adjustment')),
  amount BIGINT NOT NULL CHECK (amount > 0),
  balance_after BIGINT NOT NULL CHECK (balance_after >= 0),
  reference_type TEXT NOT NULL CHECK (reference_type IN ('topup','cosmetic_purchase','refund','admin_adjustment')),
  reference_id TEXT NOT NULL,
  idempotency_key TEXT NOT NULL,
  description TEXT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE(account_id,idempotency_key)
);
CREATE INDEX IF NOT EXISTS kxp_wallet_ledger_account_created_idx
  ON kxp_wallet_ledger(account_id,created_at DESC);
