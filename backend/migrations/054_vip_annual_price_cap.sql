-- Align the persisted annual VIP plan with KeeyX's approved maximum price.
UPDATE vip_catalog
SET amount = 1200000, updated_at = now()
WHERE plan_id = 'vip-365d';
