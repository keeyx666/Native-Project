ALTER TABLE payment_orders
  ADD COLUMN IF NOT EXISTS provider TEXT NOT NULL DEFAULT 'generic',
  ADD COLUMN IF NOT EXISTS paypal_order_id TEXT,
  ADD COLUMN IF NOT EXISTS paypal_amount TEXT,
  ADD COLUMN IF NOT EXISTS paypal_currency CHAR(3),
  ADD COLUMN IF NOT EXISTS paypal_capture_id TEXT;

CREATE UNIQUE INDEX IF NOT EXISTS payment_orders_paypal_order_id_uq
  ON payment_orders(paypal_order_id) WHERE paypal_order_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS payment_orders_paypal_capture_id_uq
  ON payment_orders(paypal_capture_id) WHERE paypal_capture_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS payment_orders_provider_status_idx
  ON payment_orders(provider, status, created_at DESC);
