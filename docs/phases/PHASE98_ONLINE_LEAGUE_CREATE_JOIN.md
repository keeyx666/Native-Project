# Phase 98 — Online League Create & Join

- Added authenticated API to create a league and its first season.
- Added invite-code join flow for leagues still forming.
- Added endpoint to list the signed-in user's leagues.
- Both create and join fetch the active canonical player baseline from the server; client-edited attributes are not trusted.
- League membership and standings rows are inserted transactionally; duplicate membership is rejected by database constraints.
- Newly created leagues enter Division 10 and Season 1 in forming state. Automatic division promotion/relegation and fixture generation are not part of this phase.
- Added five management tests. Targeted league tests: 9/9 passed. Full backend suite: 126 passed, 1 pre-existing APK workflow assertion failed (`KeeyX-1.0.0.apk` expectation vs version-variable workflow).
- `node --check backend/src/server.js` passed. No database migration was applied and no live server/database integration test was run.
