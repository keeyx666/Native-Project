CREATE TABLE IF NOT EXISTS admin_alert_config (
  severity TEXT PRIMARY KEY CHECK (severity IN ('warning','critical')),
  threshold INTEGER NOT NULL CHECK (threshold BETWEEN 2 AND 1000),
  window_minutes INTEGER NOT NULL CHECK (window_minutes BETWEEN 1 AND 1440),
  enabled BOOLEAN NOT NULL DEFAULT true,
  updated_by UUID REFERENCES accounts(id) ON DELETE SET NULL,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
INSERT INTO admin_alert_config(severity,threshold,window_minutes,enabled) VALUES
 ('warning',5,10,true),('critical',2,5,true) ON CONFLICT(severity) DO NOTHING;
CREATE TABLE IF NOT EXISTS admin_security_incidents (
  id BIGSERIAL PRIMARY KEY, fingerprint TEXT NOT NULL UNIQUE, severity TEXT NOT NULL CHECK (severity IN ('warning','critical')),
  title TEXT NOT NULL, summary TEXT NOT NULL, event_count INTEGER NOT NULL DEFAULT 0,
  status TEXT NOT NULL DEFAULT 'open' CHECK (status IN ('open','acknowledged','resolved')),
  first_event_at TIMESTAMPTZ NOT NULL, last_event_at TIMESTAMPTZ NOT NULL,
  acknowledged_by UUID REFERENCES accounts(id) ON DELETE SET NULL, acknowledged_at TIMESTAMPTZ,
  resolved_by UUID REFERENCES accounts(id) ON DELETE SET NULL, resolved_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(), updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS admin_security_incidents_status_idx ON admin_security_incidents(status,last_event_at DESC);
CREATE TABLE IF NOT EXISTS admin_alert_outbox (
  id BIGSERIAL PRIMARY KEY, incident_id BIGINT NOT NULL REFERENCES admin_security_incidents(id) ON DELETE CASCADE,
  recipient_email TEXT NOT NULL, subject TEXT NOT NULL, body TEXT NOT NULL,
  status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending','sent','failed')),
  attempts INTEGER NOT NULL DEFAULT 0 CHECK (attempts BETWEEN 0 AND 5), last_error TEXT,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(), sent_at TIMESTAMPTZ, UNIQUE(incident_id,recipient_email)
);
CREATE INDEX IF NOT EXISTS admin_alert_outbox_pending_idx ON admin_alert_outbox(status,created_at) WHERE status='pending';
