# Native Club Switch — Porting Plan and Safety Audit

Date: 2026-12-19
Branch: main

## Finding

The legacy `switchClub(X, opt)` in `index.html` is a multi-record save migration, not a presentation-only action. The current native `NativeClubLeagueRepository` is a read model: it reads `iml_world_v1`, `my_league_state_v1`, clubs, players, membership, played rounds, and schedule, but it does not yet expose a transactional club-switch operation. `CareerScreens.addDashboard()` also has no equivalent native club-switch workflow.

A UI-only button or a change to `summary.team_name` would be incorrect: it would leave the roster, fixtures, standings, coach employment, and team identity out of sync.

## Legacy behavior that must be preserved

The reference implementation:

1. Rejects an unknown/missing target club, the current club, and a switch after a season has started unless the season is marked finished.
2. Prepares the destination schedule and played-round state before mutating anything.
3. Verifies that the destination schedule contains the target club.
4. Collects both clubs' player IDs and checks for cross-world ID collisions before moving records.
5. Swaps club ownership for both rosters and swaps the club-level numeric fields `n`, `squad_value`, `payroll`, `wage_cap`, `budget`, and `level` where both sides contain numeric values.
6. Updates league state, world metadata, optional league-news history, finance budget (when requested), Europe current-club references, save summary, squad base-team identity, save mark, and coach employment.
7. Rebuilds derived world indexes only after the migration is complete.

## Native implementation requirements

- Implement the operation as a repository-level transaction, not as view code.
- Work on deep copies of every affected JSON object first. Validate all references, memberships, schedules, and player-ID collisions before committing any mutation to the live `SaveDocument`.
- If validation fails, leave the original document byte-for-byte equivalent at the JSON data level.
- Require an automatic private backup before exposing the confirmation action.
- Keep the existing VIP policy consistent with the reference UI; do not silently bypass existing access rules.
- Preserve the existing export flow and save format. The operation edits the active in-memory save and is persisted only through the established save export path.
- For cross-competition switches, migrate both world objects and optional league-news data; do not silently downgrade this to a same-world switch.
- Refresh every affected native screen after a successful commit.

## Required test matrix before enabling the UI

1. Same competition, season not started: both rosters swap; target schedule is selected; current club/competition summary and squad identity update.
2. Same competition, season in progress: rejected with no mutation.
3. Finished season, destination league history complete: destination results and standings are restored consistently.
4. Cross-competition, fresh destination league: world objects and players migrate without ID collisions; old league is retained under its archived metadata key.
5. Cross-competition, destination season already started: rejected with no mutation.
6. Missing target club/world, incomplete club record, malformed schedule, and player-ID collision: each rejected with no partial mutation.
7. Read-only/guarded save: rejected without changing the document.
8. Finance option: keep current budget by default; copy destination budget only when explicitly selected.
9. Coach employment, Europe ownership, save summary, squad base-team, and save integrity metadata all point to the new club.
10. Export and re-import the resulting save; verify it remains a valid `.Xsave`-compatible save through the existing codec.

## Implementation status

- Added `NativeClubSwitchService` with detached-copy preparation and validation before committing the modified save.
- Added same-world and cross-competition roster transfer, club numeric-field exchange, schedule validation/generation, played-round conversion, league-news archival, Europe reference update, save summary and squad identity updates, coach employment update, optional destination-budget selection, and save-integrity marking.
- Added a native Home dashboard action. It creates a private backup before applying the switch, lets the user select a destination club, and defaults to keeping the current budget.
- Added repository-cache invalidation after the transaction so refreshed native screens do not reuse stale metadata/table references.
- Added unit tests for same-league roster/asset exchange and rejection during an active season without partial mutation.
- Added a GitHub Actions unit-test workflow for pushes and pull requests to `main`. Its first run is currently in progress.
- Cross-competition cases, full export/re-import validation, APK build, emulator testing, and physical-device testing still require verification. Do not treat the feature as device-validated until those checks pass.
