# Phase 121 — Native Online Transfer Market

- Added a native Online League transfer-market entry on the Online dashboard.
- The market loads the user's current league season, standings and incoming offers using the authenticated native API client.
- Users can select an opposing club from the standings and offer an eligible player from their currently open Master League club roster.
- Incoming offers can be accepted or rejected; the backend remains authoritative and performs the atomic online roster update.
- Added a season transfer-history view.
- Offline Master League save data is not modified by these online transfer actions.

## Validation limits

- Source-level API wiring and Java structure checks only; no Gradle wrapper/installation or Android SDK is available in this environment.
- No live database migration or authenticated end-to-end transfer transaction was run.
