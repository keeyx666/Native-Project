# Phase 116 — Online Player Leaderboard Scope Filters

## Changes
- Added `online_player_season_stats` with per-season and per-division player aggregates.
- Verified league fixture results now write both the existing global aggregate and the scoped season aggregate in the same match-result transaction.
- Added migration `025_online_player_season_stats.sql` and indexes for division/season goal and assist rankings.
- `GET /v1/online/rank` now accepts optional `division=1..10` and `season_id=<uuid>` filters; invalid values return HTTP 400. When either scope is supplied, the endpoint queries scoped aggregates rather than pretending the global table can be filtered.
- Native leaderboard adds optional division and season-ID filters while retaining player/club search and sort controls.

## Data boundary
- Existing historical global aggregates are not backfilled into season/division buckets because their source match-to-fixture attribution is not retained in the old aggregate table.
- Scoped rankings begin accumulating for verified league fixtures after migration 025 is applied. Casual online matches without a scheduled league fixture remain in the global leaderboard only.
- The season filter accepts a season UUID. The UI does not fabricate a season ID; it requires the actual ID from the league season record.

## Validation
- `node --check backend/src/server.js`: passed.
- `node --test test/online-league-management.test.js test/online-league-roster.test.js`: 11/11 passed.
- Android Gradle build and device test: not run; this environment has no configured Android SDK/Gradle build toolchain.
- Database migration/live API test: not run.
