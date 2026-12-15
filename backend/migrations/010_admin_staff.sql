CREATE TABLE IF NOT EXISTS admin_staff (
  account_id UUID PRIMARY KEY REFERENCES accounts(id) ON DELETE CASCADE,
  email TEXT NOT NULL UNIQUE,
  role TEXT NOT NULL CHECK (role IN ('viewer','auditor','operator','approver','owner')),
  active BOOLEAN NOT NULL DEFAULT true,
  created_by UUID REFERENCES accounts(id),
  updated_by UUID REFERENCES accounts(id),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS admin_staff_active_idx ON admin_staff(active, role);
