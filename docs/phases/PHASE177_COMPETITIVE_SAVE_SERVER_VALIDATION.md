# Phase 177 — Competitive Save Server Validation Foundation

## Implemented
- Added migration `013_competitive_roster_baselines.sql` for server-owned, versioned roster fingerprints.
- Added `backend/src/competitive-save-policy.mjs` to normalize player identity/OVR/position data, compute a stable SHA-256 roster digest, and compare it against an active server baseline using constant-time digest comparison.
- Policy fails closed for player-editor-marked saves, malformed input, missing/inactive baselines, unknown roster versions, duplicate player IDs, and roster mismatches.
- Added five Node test cases covering ordering stability, invalid/duplicate data, exact match, edited/mismatched/unknown roster, and inactive baseline.

## Security boundary — important
This is a backend validation foundation, not a deployed competitive anti-cheat service. No roster baseline is populated, no competitive API endpoint is exposed, and no server is hosted by this ZIP. The baseline table must be populated only by trusted release tooling after the official roster snapshot is independently approved. Do not let a normal Android client create or update baselines. Client-supplied `playerEditorUsed` is only an additional signal; the server-side roster digest match is the actual check. A complete release still needs the authenticated API route to load the save's player roster server-side (or receive a signed/verified save payload), database migration in the hosted environment, and integration/device tests.

## Save compatibility
No `.Xsave` fields are rewritten by this phase. The policy is additive and does not migrate or delete existing save files.

## Validation
Run `npm test` in `backend/`. Gradle/APK build, live database migration, hosted API, and device tests are not performed in this environment.
