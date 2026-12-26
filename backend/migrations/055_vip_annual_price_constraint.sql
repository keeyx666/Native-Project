-- Enforce the approved annual VIP maximum at the database boundary as well.
-- Migration 054 normalizes any existing row before this constraint is installed.
DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1
    FROM pg_constraint
    WHERE conname = 'vip_catalog_annual_price_cap'
      AND conrelid = 'vip_catalog'::regclass
  ) THEN
    ALTER TABLE vip_catalog
      ADD CONSTRAINT vip_catalog_annual_price_cap
      CHECK (plan_id <> 'vip-365d' OR amount <= 1200000);
  END IF;
END
$$;
