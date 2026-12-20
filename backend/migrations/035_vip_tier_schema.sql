-- PHASE59: additive schema preparation. The legacy catalog remains active until
-- the backend, signed entitlement and Android client are upgraded together.
ALTER TABLE accounts
  ADD COLUMN IF NOT EXISTS vip_tier TEXT;
ALTER TABLE accounts
  DROP CONSTRAINT IF EXISTS accounts_vip_tier_check;
ALTER TABLE accounts
  ADD CONSTRAINT accounts_vip_tier_check
  CHECK (vip_tier IS NULL OR vip_tier IN ('legacy','silver','gold','ultimate'));
UPDATE accounts
SET vip_tier='legacy'
WHERE vip_active=true AND vip_expires_at>EXTRACT(EPOCH FROM now())::bigint
  AND vip_tier IS NULL;

ALTER TABLE vip_catalog
  ADD COLUMN IF NOT EXISTS tier TEXT,
  ADD COLUMN IF NOT EXISTS term_months INTEGER,
  ADD COLUMN IF NOT EXISTS display_name TEXT;
ALTER TABLE vip_catalog
  DROP CONSTRAINT IF EXISTS vip_catalog_tier_check;
ALTER TABLE vip_catalog
  ADD CONSTRAINT vip_catalog_tier_check
  CHECK (tier IS NULL OR tier IN ('silver','gold','ultimate','legacy'));
ALTER TABLE vip_catalog
  DROP CONSTRAINT IF EXISTS vip_catalog_term_months_check;
ALTER TABLE vip_catalog
  ADD CONSTRAINT vip_catalog_term_months_check
  CHECK (term_months IS NULL OR term_months BETWEEN 1 AND 12);
ALTER TABLE vip_catalog
  DROP CONSTRAINT IF EXISTS vip_catalog_plan_id_check;
ALTER TABLE vip_catalog
  ADD CONSTRAINT vip_catalog_plan_id_check CHECK (
    plan_id IN (
      'vip-7d','vip-14d','vip-30d','vip-90d','vip-120d','vip-180d','vip-365d',
      'vip-silver-7d','vip-silver-14d','vip-silver-30d','vip-silver-90d','vip-silver-180d','vip-silver-365d',
      'vip-gold-7d','vip-gold-14d','vip-gold-30d','vip-gold-90d','vip-gold-180d','vip-gold-365d',
      'vip-ultimate-7d','vip-ultimate-14d','vip-ultimate-30d','vip-ultimate-90d','vip-ultimate-180d','vip-ultimate-365d'
    )
  );

ALTER TABLE payment_orders
  ADD COLUMN IF NOT EXISTS vip_tier TEXT,
  ADD COLUMN IF NOT EXISTS term_days INTEGER,
  ADD COLUMN IF NOT EXISTS term_months INTEGER,
  ADD COLUMN IF NOT EXISTS display_name TEXT;
ALTER TABLE payment_orders
  DROP CONSTRAINT IF EXISTS payment_orders_plan_id_check;
ALTER TABLE payment_orders
  ADD CONSTRAINT payment_orders_plan_id_check CHECK (
    plan_id IN (
      'vip-7d','vip-14d','vip-30d','vip-90d','vip-120d','vip-180d','vip-365d',
      'vip-silver-7d','vip-silver-14d','vip-silver-30d','vip-silver-90d','vip-silver-180d','vip-silver-365d',
      'vip-gold-7d','vip-gold-14d','vip-gold-30d','vip-gold-90d','vip-gold-180d','vip-gold-365d',
      'vip-ultimate-7d','vip-ultimate-14d','vip-ultimate-30d','vip-ultimate-90d','vip-ultimate-180d','vip-ultimate-365d'
    )
  );

ALTER TABLE wallet_vip_purchases
  ADD COLUMN IF NOT EXISTS vip_tier TEXT,
  ADD COLUMN IF NOT EXISTS term_days INTEGER,
  ADD COLUMN IF NOT EXISTS term_months INTEGER,
  ADD COLUMN IF NOT EXISTS display_name TEXT;
ALTER TABLE wallet_vip_purchases
  DROP CONSTRAINT IF EXISTS wallet_vip_purchases_plan_id_check;
ALTER TABLE wallet_vip_purchases
  ADD CONSTRAINT wallet_vip_purchases_plan_id_check CHECK (
    plan_id IN (
      'vip-7d','vip-14d','vip-30d','vip-90d','vip-120d','vip-180d','vip-365d',
      'vip-silver-7d','vip-silver-14d','vip-silver-30d','vip-silver-90d','vip-silver-180d','vip-silver-365d',
      'vip-gold-7d','vip-gold-14d','vip-gold-30d','vip-gold-90d','vip-gold-180d','vip-gold-365d',
      'vip-ultimate-7d','vip-ultimate-14d','vip-ultimate-30d','vip-ultimate-90d','vip-ultimate-180d','vip-ultimate-365d'
    )
  );
