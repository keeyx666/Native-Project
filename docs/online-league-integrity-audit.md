# KeeyX Online League — integrity audit

## Verified from current implementation

- Registration requires an authenticated account and a Master League roster.
- The registration request carries player `card_id` and `serial_id`; the server resolves canonical player data from the active `competitive_player_baselines` catalog through `normalizeMasterLeagueRosterForOnline`.
- The server stores the normalized roster snapshot and its SHA-256 digest, then assigns the account to a system-managed league.
- A second active registration is not created for an account that already belongs to a forming or active season.
- System leagues are populated to 20 clubs; the server generates a 38-round home-and-away round robin when the pool reaches 20.
- League standings, fixtures, season awards, and division movement are read and updated on the backend.
- Season completion is gated on all 380 fixtures being marked played and exactly 20 standings rows.
- Player-created league endpoints return `410 player_created_leagues_disabled`.

## Important integrity limitation found

The current `onlineMatchResult` handler accepts a goal report from each participant and finalizes a result only when both reports match. This detects disagreement between clients, but it is not independent proof that the reported score, goal events, assists, or ratings came from a legitimate match simulation. Two agreeing clients could potentially submit the same fabricated report.

The current `/v1/competitive/save/validate` endpoint also evaluates a client-submitted roster digest and a client-provided `player_editor_used` boolean with `serverVerifiedRoster: false`. It should not be treated as authoritative verification of an actual save file or roster.

## Required hardening before competitive launch

1. Make the server the authority for match simulation/results, or validate a signed, replayable match event log against server-issued match state. Do not award league points from two untrusted matching summaries alone.
2. Derive goal scorers, assists, ratings, and player statistics from the validated event stream, not client-supplied aggregate stats.
3. Bind every match to its exact pending fixture, season, participants, and roster snapshot. Reject stale, duplicate, out-of-order, or cross-season submissions.
4. Keep canonical player attributes server-owned. On registration and every roster-changing operation, resolve player data from the active canonical catalog; never accept edited attributes from the client.
5. Add automated tests proving that altered attributes are ignored/rejected, unknown card/serial pairs fail closed, duplicate reports cannot double-count, mismatched reports never update standings, and only a verified match can complete a fixture.
6. Add concurrency tests for the last open league slot, simultaneous registration, duplicate match result submissions, season finalization, and promotion/demotion assignment.
7. Add end-to-end tests for 20-team fixture generation (380 fixtures), standings arithmetic, rewards, promotion/relegation, and repeat-safe season finalization.

## Release status

This is a source-level audit, not a passing test report. No Android build, backend test run, or live-service test is claimed by this document. Do not enable ranked rewards or describe match results as cheat-proof until the hardening and tests above are complete.
