ALTER TABLE payment_orders
  ADD COLUMN IF NOT EXISTS midtrans_order_id TEXT;

CREATE UNIQUE INDEX IF NOT EXISTS payment_orders_midtrans_order_id_uq
  ON payment_orders(midtrans_order_id) WHERE midtrans_order_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS payment_orders_midtrans_status_idx
  ON payment_orders(provider, status, created_at DESC) WHERE provider = 'midtrans';
