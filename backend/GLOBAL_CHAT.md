# KeeyX World Chat v1

The first release contains two authenticated public rooms: `global` and `indonesia`.
Messages are stored in PostgreSQL and therefore shared by signed-in accounts across devices.
The Android client polls for new messages every 4.5 seconds while the chat screen is visible;
this avoids introducing a second socket server into the existing API deployment.

## Endpoints

- `GET /v1/chat/messages?room=global&after_id=0` — latest 50 messages. Pass the last seen message ID as `after_id` for incremental updates.
- `POST /v1/chat/messages` — `{"room":"global","body":"Hello" }`; message length is 1–500 characters.
- `POST /v1/chat/reports` — `{"message_id":123,"reason":"spam","details":""}`.
- `POST /v1/chat/blocks` — `{"blocked_account_id":"<account UUID>"}`.

All routes require an existing KeeyX bearer session. The server returns a pseudonymous player handle and does not expose account email addresses. The server enforces a per-account message rate limit and respects moderation mutes. Block and report actions are stored server-side. Reports are queued in `global_chat_reports` for moderator review.


## Moderation API

The authenticated admin console can read the report queue with `GET /v1/admin/chat/reports?status=open` (auditor role with admin MFA). An operator with admin MFA can review a report using `POST /v1/admin/chat/reports/{id}/review` and JSON `{"action":"remove","mute_minutes":60}`. Supported actions are `resolve`, `dismiss`, and `remove`; optional mute duration is limited to seven days. Reports remain in the database for audit and review.
