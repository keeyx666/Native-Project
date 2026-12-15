# Phase 178 — Competitive Save Validation Endpoint

## Added
- Authenticated `POST /v1/competitive/save/validate` endpoint.
- Requires an active account session via Bearer token.
- Checks the submitted roster version and SHA-256 digest against an active server-owned `competitive_roster_baselines` row.
- Rejects saves reporting `player_editor_used=true` and fails closed for missing/inactive baselines or digest mismatch.
- Persists validation outcome in `competitive_save_validation_events` (migration 014).

## Request
```json
{
  "roster_version": "2026.12.1",
  "roster_sha256": "<64 lowercase hex characters>",
  "player_editor_used": false
}
```

## Important limits
- This endpoint validates a roster fingerprint, not the entire career-save payload or match simulation. A client-provided `player_editor_used` flag is not a trusted anti-cheat signal by itself.
- Competitive release must only trust server-issued validation state and server-controlled roster baselines; never rely on a local `eligible` flag.
- No official player roster dataset or production baseline is bundled. An authorized release process must populate and activate baselines.
- Endpoint is not deployed; database migration, live authentication, rate limiting, integration tests, and production security review remain required.
- Offline `.Xsave` editing and storage are unchanged.

## Checks performed
- `node --check backend/src/server.js`: passed.
- `node --test backend/test/competitive-save-policy.test.js`: 5/5 passed.
- No live database, endpoint integration, Android client, Gradle, or device test was run.
