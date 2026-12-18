# Phase 101 — League Season Finalization & Movement Qualification

- A system-managed league season is finalized only after all 380 fixtures are marked played and exactly 20 standings rows exist.
- Final positions use points, goal difference, goals scored, wins, then account ID as deterministic tie-breakers.
- Top 3 in divisions 2–10 are recorded as promotion candidates.
- Bottom 3 in divisions 1–9 are recorded as relegation candidates.
- Other clubs are recorded as staying in their division.
- Movement records are idempotent and persisted in `online_league_movements`.
- The season and league are marked completed after successful finalization.
- Authenticated endpoint `GET /v1/online/leagues/movements?season_id=<uuid>` exposes the outcome only to league members.
- Tests: online league module 5/5 passed; backend suite 126 passed, 1 pre-existing release-CI keystore-signature test failed.
- Server JavaScript syntax check passed.
- Actual reassignment to a new division/pool and creation of the next season are not yet implemented; they require coordinated cross-pool allocation and are the next phase.
- Database migrations were not applied to a live database; no live PostgreSQL/API or Android device test was run.
