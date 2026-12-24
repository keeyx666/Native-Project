-- Manual bank-transfer top-ups; existing Midtrans rows stay readable.
ALTER TABLE wallet_topups DROP CONSTRAINT IF EXISTS wallet_topups_provider_check;
ALTER TABLE wallet_topups ADD CONSTRAINT wallet_topups_provider_check CHECK (provider IN ('midtrans','manual'));
ALTER TABLE wallet_topups
  ADD COLUMN IF NOT EXISTS manual_payer_name TEXT,
  ADD COLUMN IF NOT EXISTS manual_payment_reference TEXT,
  ADD COLUMN IF NOT EXISTS manual_note TEXT,
  ADD COLUMN IF NOT EXISTS reviewed_by UUID REFERENCES accounts(id) ON DELETE RESTRICT,
  ADD COLUMN IF NOT EXISTS reviewed_at TIMESTAMPTZ,
  ADD COLUMN IF NOT EXISTS review_note TEXT;
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname='wallet_topups_manual_metadata_check') THEN
    ALTER TABLE wallet_topups ADD CONSTRAINT wallet_topups_manual_metadata_check
      CHECK (provider <> 'manual' OR (
        manual_payer_name IS NOT NULL AND length(manual_payer_name) BETWEEN 2 AND 80
        AND manual_payment_reference IS NOT NULL AND length(manual_payment_reference) BETWEEN 3 AND 100
      ));
  END IF;
END $$;
CREATE UNIQUE INDEX IF NOT EXISTS wallet_topups_manual_reference_unique
  ON wallet_topups (lower(manual_payment_reference))
  WHERE provider='manual' AND manual_payment_reference IS NOT NULL;
CREATE INDEX IF NOT EXISTS wallet_topups_manual_review_idx
  ON wallet_topups (status,created_at DESC) WHERE provider='manual';
