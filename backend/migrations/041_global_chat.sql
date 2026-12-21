-- KeeyX Global Chat foundation: server-owned messages and moderation state.
CREATE TABLE IF NOT EXISTS global_chat_messages (
  id BIGSERIAL PRIMARY KEY,
  account_id UUID NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  room_key TEXT NOT NULL DEFAULT 'global',
  body TEXT NOT NULL CHECK (char_length(body) BETWEEN 1 AND 500),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  deleted_at TIMESTAMPTZ,
  CHECK (room_key = 'global' OR room_key ~ '^(division|competition):[A-Za-z0-9._:-]{1,64}$')
);
CREATE INDEX IF NOT EXISTS global_chat_room_cursor_idx
  ON global_chat_messages(room_key, id DESC) WHERE deleted_at IS NULL;
CREATE INDEX IF NOT EXISTS global_chat_account_rate_idx
  ON global_chat_messages(account_id, created_at DESC);

CREATE TABLE IF NOT EXISTS global_chat_blocks (
  account_id UUID NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  blocked_account_id UUID NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY(account_id, blocked_account_id),
  CHECK(account_id <> blocked_account_id)
);

CREATE TABLE IF NOT EXISTS global_chat_reports (
  id BIGSERIAL PRIMARY KEY,
  reporter_account_id UUID NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  message_id BIGINT NOT NULL REFERENCES global_chat_messages(id) ON DELETE CASCADE,
  reason TEXT NOT NULL CHECK (reason IN ('spam','harassment','hate','inappropriate','other')),
  details TEXT NOT NULL DEFAULT '' CHECK (char_length(details) <= 300),
  status TEXT NOT NULL DEFAULT 'open' CHECK (status IN ('open','reviewing','resolved','dismissed')),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE(reporter_account_id, message_id)
);
CREATE INDEX IF NOT EXISTS global_chat_reports_queue_idx
  ON global_chat_reports(status, created_at DESC);

CREATE TABLE IF NOT EXISTS global_chat_mutes (
  account_id UUID PRIMARY KEY REFERENCES accounts(id) ON DELETE CASCADE,
  muted_until TIMESTAMPTZ NOT NULL,
  reason TEXT NOT NULL DEFAULT 'moderation',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
