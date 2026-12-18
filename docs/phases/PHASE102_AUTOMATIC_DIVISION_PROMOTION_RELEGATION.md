# Phase 102 — Automatic Division Movement & Next Season Allocation

- After all 380 fixtures are verified, the system finalizes the season and computes final positions.
- Top 3 clubs move one division up (except Division 1); bottom 3 move one division down (except Division 10); all others stay.
- KeeyX automatically assigns each club and its normalized roster snapshot to a forming system pool in the destination division.
- Destination pools are filled to 20 clubs; on reaching 20, a 38-round double round-robin schedule is generated and the season is activated.
- Existing forming pools are reused; pool allocation is serialized with PostgreSQL advisory transaction locks.
- Movement records store destination division, next season ID, and applied timestamp to prevent duplicate transfers on retries.
- Member-only movements endpoint now exposes actual destination and whether assignment was applied.
- Online league helper tests: 6/6 passed. Backend suite: 127 passed, 1 pre-existing release-CI keystore-signature test failed. Server syntax check passed.
- Migration `023_online_league_next_season.sql` must be applied before deployment.
- No live PostgreSQL migration, server integration test, or Android device test was run.
