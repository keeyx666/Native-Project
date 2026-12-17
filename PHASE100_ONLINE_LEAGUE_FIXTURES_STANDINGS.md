# Phase 100 — Online League Fixtures & Standings

- System league pools activate when 20 clubs have registered.
- Generates a 38-round double round-robin schedule (19 home + 19 away fixtures per club).
- League fixtures are prioritized during matchmaking when both queued clubs have a scheduled fixture.
- Verified match reports update the linked fixture and both clubs' standings in the same database transaction.
- Standings are ordered by points, goal difference, goals scored, wins, then club name.
- Adds authenticated season-scoped endpoints:
  - `GET /v1/online/leagues/fixtures?season_id=<uuid>`
  - `GET /v1/online/leagues/standings?season_id=<uuid>`
- League members can only read their own season fixtures and standings.
- Tests: online league module 4/4 passed; backend suite 125 passed, 1 pre-existing release-CI keystore-signature test failed.
- Server JavaScript syntax check passed. Live PostgreSQL migration and end-to-end API/device tests were not run.
- Promotion/relegation is reserved for the next phase; it is not active in this phase.
