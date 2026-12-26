-- Add the Indonesia room while preserving system-managed division/competition rooms.
ALTER TABLE global_chat_messages
  DROP CONSTRAINT IF EXISTS global_chat_messages_room_key_check;

ALTER TABLE global_chat_messages
  ADD CONSTRAINT global_chat_messages_room_key_check
  CHECK (
    room_key IN ('global', 'indonesia')
    OR room_key ~ '^(division|competition):[A-Za-z0-9._:-]{1,64}$'
  );
