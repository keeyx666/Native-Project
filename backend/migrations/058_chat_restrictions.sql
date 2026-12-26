-- Each moderation action has its own lifetime. Reversing one must not lift another.
CREATE TABLE IF NOT EXISTS chat_restrictions (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  account_id uuid NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  report_id bigint UNIQUE REFERENCES global_chat_reports(id) ON DELETE SET NULL,
  issued_by uuid REFERENCES accounts(id) ON DELETE SET NULL,
  reason text NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  expires_at timestamptz NOT NULL,
  appeal_status text CHECK (appeal_status IN ('pending','upheld','revoked')),
  appeal_reason text CHECK (char_length(appeal_reason) BETWEEN 10 AND 500),
  appealed_at timestamptz,
  reviewed_by uuid REFERENCES accounts(id) ON DELETE SET NULL,
  decision_reason text CHECK (char_length(decision_reason) BETWEEN 10 AND 500),
  decided_at timestamptz,
  CHECK (reviewed_by IS DISTINCT FROM account_id),
  CHECK (reviewed_by IS NULL OR reviewed_by IS DISTINCT FROM issued_by),
  CHECK ((appeal_status IS NULL) = (appeal_reason IS NULL)),
  CHECK ((appeal_status IS NULL) = (appealed_at IS NULL)),
  CHECK ((coalesce(appeal_status,'') IN ('upheld','revoked')) = (decided_at IS NOT NULL)),
  CHECK ((decision_reason IS NULL) = (decided_at IS NULL))
);
CREATE INDEX IF NOT EXISTS chat_restrictions_account ON chat_restrictions(account_id,expires_at DESC);
CREATE INDEX IF NOT EXISTS chat_appeals_queue ON chat_restrictions(appealed_at) WHERE appeal_status='pending';

-- Preserve existing restrictions at cutover. Retain the old table for historical records.
INSERT INTO chat_restrictions(account_id,reason,created_at,expires_at)
SELECT account_id,reason,created_at,muted_until FROM global_chat_mutes old_mute
WHERE NOT EXISTS (SELECT 1 FROM chat_restrictions c WHERE c.account_id=old_mute.account_id
  AND c.expires_at=old_mute.muted_until AND c.created_at=old_mute.created_at);
