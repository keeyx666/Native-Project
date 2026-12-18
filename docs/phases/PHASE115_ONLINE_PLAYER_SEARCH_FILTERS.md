# Phase 115 — Online Player Search & Leaderboard Filters

- Native leaderboard adds a search field for player name or club name.
- Search is submitted to the authenticated backend endpoint; result remains capped at 50 rows.
- Existing Goals / Assists / Rating sort selection remains supported.
- Search term is trimmed and capped at 60 characters; SQL uses parameterized ILIKE matching.
- Player profile remains accessible by tapping a result.

Validation: backend syntax check passed; online league/roster tests 11/11 passed. Android Gradle build and device testing were not run in this environment.
