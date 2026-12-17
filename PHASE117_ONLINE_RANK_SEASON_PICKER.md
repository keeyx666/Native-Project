# Phase 117 — Automatic Online Rank Season Picker

- Added authenticated `GET /v1/online/rank/seasons` endpoint.
- The endpoint returns only seasons the signed-in account belongs to and that have recorded player-season statistics; optional division filter is validated (1–10).
- Native leaderboard now loads available season options from the server. Users select a readable Division / Season / League label instead of typing a UUID.
- Selecting “Semua musim” clears the season scope; division and player/club search remain available.
- No Master League save data or online statistics are modified by this UI change.

Validation: backend syntax check passed; league, roster, and online-match unit tests passed (19/19). Android Gradle build, live database migration/API test, and device test were not run.
