# Phase 106 — Online Club & Opponent Profiles

- Added a native club directory interaction to the Online League standings and fixture panels.
- Tapping either panel opens the current season's club list, ordered by official standings.
- Selecting a club opens its profile summary: rank, matches, wins, draws, losses, goals for/against, goal difference, and points.
- Profile data is sourced from the existing authenticated, member-scoped standings endpoint; no account IDs or private account details are displayed.
- No database migration or new backend endpoint required.

Validation:
- `node --check backend/src/server.js`: passed.
- `node --test backend/test/online-league-management.test.js`: 7/7 passed.
- Android Gradle build and device interaction tests were not run because the environment has no configured Android SDK/Gradle build tool.
