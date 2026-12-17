# Phase 126 — Unified Online Notification Center

## Changes
- Unified the native Online League inbox so fixture schedule/result events, incoming transfer offers, completed transfers, and contract expiry alerts appear in one chronological local history.
- Added event-key deduplication for fixture and transfer events; repeat dashboard refreshes do not add duplicate inbox entries.
- Incoming transfer offers generate a local Android notification and an inbox item. Completed transfer history is added to the inbox when first observed.
- Fixture schedule and newly verified result events are now also stored in the inbox, not only posted as Android notifications.
- Inbox rows show their category (MATCH, TRANSFER, CONTRACT); clearing history remains available.
- Transfer and contract data continue to come from authenticated, member-scoped server endpoints. No offline Master League save data is modified.

## Validation
- `node --check backend/src/server.js`: passed (backend unchanged in this phase).
- `node --test backend/test/online-league-management.test.js`: 7/7 passed.
- ZIP integrity: verified with Python `ZipFile.testzip()`.
- Android Gradle build and device testing were not run in this environment.

## Limitations
- Events are discovered when the Online League dashboard refreshes; this phase does not add background polling or push delivery while the app is closed.
- Transfer completion events are discovered from the server's current season transfer history. Older transfers already present on the first refresh are treated as newly observed and may appear in the inbox once.
