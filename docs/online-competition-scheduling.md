# KeeyX Online Competitions — scheduled match operations

## Product decisions

- Online League, UEFA Champions League (UCL), and UEFA Europa League (UEL) fixtures are scheduled and processed by KeeyX services.
- Kick-off slots use Indonesia western time (WIB, `Asia/Jakarta`): 09:00, 16:00, and 19:00.
- A club may have at most one competitive fixture on a calendar day. The three slots distribute different fixtures across the competition calendar; they do not require a club to play three times per day.
- Each 20-club domestic pool plays a 38-round home-and-away season. With one fixture per club per day, the season spans 38 matchdays, not seven days.
- A new domestic season is aligned to Monday in `Asia/Jakarta`. The first round starts on the next Monday; each following round is scheduled on the next WIB calendar day.
- Sunday is the weekly review boundary for standings and summaries, not a season reset. Promotion/relegation and the next season are processed only after all 380 fixtures in the pool are complete; the next season starts on the next Monday.
- Users do not need to sign in, open the app, or keep a device online for a scheduled match to run.
- The server persists the match result, standings, player statistics, competition progress, and notification event. The app reads the latest state when the user next opens it; push notifications are optional delivery, not a dependency for match execution.

## European qualification

For each full system-managed Division 1 league pool:
- Places 1–4 qualify for UCL.
- Places 5–8 qualify for UEL.
- KeeyX selects and registers qualified clubs automatically when the domestic season is finalized.
- Qualification must be idempotent: retrying season finalization cannot create duplicate European entries.

## Required server architecture

1. **Fixture planner**
   - Assigns every domestic and European fixture a persisted UTC kickoff timestamp derived from the WIB slot.
   - Uses a stable competition calendar and avoids scheduling a club in more than one fixture on the same WIB date.
   - Stores the competition kind, season, round/matchday, home/away accounts, and scheduled kickoff.
   - Reschedules postponed fixtures through an auditable server operation; never relies on a client clock.

2. **Server-side match runner**
   - A backend worker claims due fixtures with a database lock/lease so multiple worker instances cannot simulate the same fixture concurrently.
   - Runs a deterministic, versioned simulation from server-owned roster snapshots and match settings. A stored seed and engine version make results reproducible for audits.
   - Commits the result, events, standings, player statistics, and completion state in one database transaction.
   - Is safe to retry after process restarts and does not require a participant session or active device.
   - Client-submitted scores are not accepted as proof of an automated scheduled result.

3. **Competition progression**
   - Domestic standings finalize before European qualification is calculated.
   - UCL and UEL participants, draws, fixtures, standings, knockout progression, and awards are system-managed.
   - UCL/UEL matches use the same scheduled server runner and audit trail as domestic matches.

4. **Notifications and app**
   - Notifications are emitted from persisted server events after transaction commit.
   - Push delivery failure must not roll back a match or block the next fixture.
   - Native app screens show local WIB kick-off times, competition badges, upcoming fixtures, results, standings, and history.

## Reliability and security acceptance checks

- A fixture is processed once even with multiple workers, retries, or a server restart.
- A user being logged out or having the app uninstalled does not prevent match execution.
- No club receives two fixtures on the same WIB date.
- Only the server match runner can mark a scheduled fixture as automatically played.
- Re-running a completed match job does not duplicate standings, player statistics, awards, or notifications.
- All kick-off timestamps are stored in UTC and displayed in `Asia/Jakarta`.
- Initial and subsequent domestic seasons begin on Monday WIB; Sunday is a weekly summary boundary, never an early reset.
- A 38-round season does not reset after seven days while preserving the one-match-per-club-per-day limit.
- Season finalization and European qualification are transactional or safely retryable.
- Tests cover the three daily slots, date boundaries, daylight/time-zone handling, worker contention, crash recovery, and qualification boundaries (places 4/5 and 8/9).

## Implementation status

This document records the requested product behavior and implementation contract. The Monday-aligned domestic fixture planner and European competition schema/qualification rules have been added. The simulation worker, automatic result processing, and complete UCL/UEL draw and knockout progression are not implemented yet. The existing backend currently generates domestic round-robin fixtures, but the audited result flow still relies on participant reports; that flow must not be mistaken for the trusted server simulation described here.

## Unified casual Online matches and global club ranking

- Regular Online matchmaking remains separate from scheduled Online League fixtures: any authenticated user can queue a casual match, and the queue pairs users across the entire user population (not by division).
- Every mutually confirmed completed Online match contributes to the same global club ranking, regardless of whether it was a casual match or a league fixture.
- Global club ranking is account-wide and ordered by points, goal difference, goals scored, wins, then stable club/account tie-breakers. Win = 3 points, draw = 1, loss = 0.
- Global club ranking endpoint: GET /v1/online/rank/clubs. The existing player leaderboard without division/season filters remains the global player leaderboard.
- Division and season filters remain optional scoped views; they do not split or reset the all-user global leaderboard.
- The existing two-participant result-report mechanism is still a trust limitation for casual matches; production-grade anti-cheat requires server-authoritative match simulation before ranking is considered tamper-resistant.
