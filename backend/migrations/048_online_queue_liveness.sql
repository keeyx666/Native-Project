ALTER TABLE online_queue
  ADD COLUMN IF NOT EXISTS last_seen_at TIMESTAMPTZ NOT NULL DEFAULT now();

-- Expire stale lobby entries without changing FIFO queue ordering.
CREATE INDEX IF NOT EXISTS online_queue_last_seen_idx
  ON online_queue(last_seen_at);
