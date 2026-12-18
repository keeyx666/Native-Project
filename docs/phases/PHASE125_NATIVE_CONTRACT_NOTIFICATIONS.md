# Phase 125 — Native Online Contract Notifications

## Changes
- Added a native "Pusat notifikasi Liga Online" entry point to the Online dashboard.
- On dashboard refresh, the authenticated client fetches the selected season's contract alerts using the existing member-scoped `/v1/online/leagues/contracts/alerts` endpoint.
- New/changed alert fingerprints are deduplicated per season and player; newly observed alerts produce Android local notifications.
- Added a dedicated Android notification channel for online contract alerts, respecting Android 13+ notification permission and system notification enablement.
- Stores up to 50 recent contract-alert entries locally and displays them in the native notification center, with a clear-history action.
- Existing offline Master League contract data and save format are not modified.

## Validation
- `node --check backend/src/server.js`: passed.
- `node --test backend/test/online-league-management.test.js`: 7/7 passed.
- ZIP integrity checked after packaging.
- Gradle/Android SDK build and on-device notification testing were not available in this environment.
- Notifications are fetched when the Online dashboard is refreshed; this phase does not add background polling or push delivery while the app is closed.
