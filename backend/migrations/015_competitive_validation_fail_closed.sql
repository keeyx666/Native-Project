-- Client hashes alone cannot establish save integrity. Record the fail-closed state.
ALTER TABLE competitive_save_validation_events
  DROP CONSTRAINT IF EXISTS competitive_save_validation_events_reason_check;
ALTER TABLE competitive_save_validation_events
  ADD CONSTRAINT competitive_save_validation_events_reason_check
  CHECK (reason IN (
    'player_editor_used',
    'invalid_roster_version',
    'invalid_roster_digest',
    'baseline_unavailable',
    'roster_mismatch',
    'verified_roster_match',
    'server_verification_unavailable'
  ));
