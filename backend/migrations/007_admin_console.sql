CREATE TABLE IF NOT EXISTS vip_catalog (
  plan_id TEXT PRIMARY KEY CHECK (plan_id IN ('vip-7d','vip-14d','vip-30d','vip-90d','vip-120d','vip-180d','vip-365d')),
  days INTEGER NOT NULL CHECK (days > 0),
  amount BIGINT NOT NULL CHECK (amount BETWEEN 1000 AND 100000000),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
INSERT INTO vip_catalog(plan_id,days,amount) VALUES
 ('vip-7d',7,50000),('vip-14d',14,100000),('vip-30d',30,200000),
 ('vip-90d',90,500000),('vip-120d',120,650000),('vip-180d',180,900000),('vip-365d',365,1500000)
ON CONFLICT(plan_id) DO NOTHING;
CREATE TABLE IF NOT EXISTS vip_promotions (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  plan_id TEXT NOT NULL UNIQUE REFERENCES vip_catalog(plan_id) ON DELETE CASCADE,
  discount_percent INTEGER NOT NULL CHECK (discount_percent BETWEEN 0 AND 80),
  enabled BOOLEAN NOT NULL DEFAULT false,
  starts_at TIMESTAMPTZ NOT NULL,
  ends_at TIMESTAMPTZ NOT NULL,
  updated_by UUID REFERENCES accounts(id) ON DELETE SET NULL,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CHECK (ends_at > starts_at)
);
CREATE TABLE IF NOT EXISTS admin_audit_log (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  admin_account_id UUID NOT NULL REFERENCES accounts(id) ON DELETE RESTRICT,
  action TEXT NOT NULL,
  target_type TEXT NOT NULL,
  target_id TEXT,
  details JSONB NOT NULL DEFAULT '{}'::jsonb,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS admin_audit_created_idx ON admin_audit_log(created_at DESC);
CREATE INDEX IF NOT EXISTS admin_audit_actor_idx ON admin_audit_log(admin_account_id,created_at DESC);
