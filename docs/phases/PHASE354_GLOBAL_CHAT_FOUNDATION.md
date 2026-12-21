# PHASE354 — KeeyX Global Chat Foundation

## Product decision
- Global Chat is free for every authenticated KeeyX account.
- Global room is the first launch surface.
- League/division rooms are enabled only when a server-verified membership source is wired.
- Private messages are a later phase; do not expose an unbacked UI entry.
- VIP may receive profile cosmetics only; no message-rate or moderation advantage.

## Security and moderation baseline
- Server-owned message IDs, timestamps, room keys, and account identity.
- Never expose email, access tokens, or private account identifiers to other players.
- Authenticated sessions only.
- Message length ceiling: 500 characters.
- Server-side rate limiting/cooldown required before send endpoints are enabled.
- Block list, report queue, moderation mute state, soft-delete support.
- Client-side filters are convenience only; server validation is authoritative.
- No attachments, links, voice, or image uploads in the initial release.

## Database foundation
Migration 041 adds:
- `global_chat_messages` with global and future verified league/division room keys.
- `global_chat_blocks` for per-account filtering.
- `global_chat_reports` with a fixed reason vocabulary and review state.
- `global_chat_mutes` for server-enforced moderation.

## Implementation order
1. Apply and test migration 041.
2. Add authenticated history/send/report/block endpoints with server-side cooldown and cursor pagination.
3. Resolve a safe public manager/club display identity from verified account and online profile data.
4. Add native Android chat UI under Online, including unread state, pagination, report/block controls.
5. Add moderation review tooling and automated abuse/rate monitoring.
6. Run backend tests, Android build, and native unit tests before release.

## Current status
Database schema foundation committed. API routes, verified public identity resolution, native UI, and CI validation remain pending. No claim of a working chat feature until these steps pass.
