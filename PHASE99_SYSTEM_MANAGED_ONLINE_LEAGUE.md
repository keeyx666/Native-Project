# Phase 99 — System-Managed Online League

- Replaces player-created leagues and invitation-code joining with one authenticated registration endpoint: `POST /v1/online/leagues/register`.
- Legacy player-create and player-join endpoints return HTTP 410.
- KeeyX automatically assigns registered clubs to system-owned divisions and league pools (20 clubs per pool).
- League pool creation is serialized per division with a PostgreSQL transaction advisory lock.
- A returning account is detected and is not enrolled twice.
- Competitive roster snapshots still come from the server's canonical player baseline; edited Master League values are not accepted as online competitive values.
- Adds migration `021_system_managed_online_leagues.sql`.
- Backend test suite: 123 passed, 1 failed in the pre-existing release-CI keystore-signature test (not related to league code).
- Database migration was not applied to a live database; API integration was not tested against a running PostgreSQL service.
