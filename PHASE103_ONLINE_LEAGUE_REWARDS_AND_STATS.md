# Phase 103 — Online League Rewards & Season Statistics

## Rewards (competitive points, not cash)
- Champion: 100 points.
- Runner-up: 75 points.
- Third place: 50 points.
- Other positions: 10 participation points.
- Promotion candidate: +30 bonus points.
- Relegation does not remove previously earned points.
- Awards are inserted once per account and season; cumulative totals update only when a new award row is created.

## Statistics
- Authenticated endpoint `GET /v1/online/leagues/stats` returns cumulative seasons, titles, podiums, promotions, relegations, reward points, and up to 50 season-history records.
- `GET /v1/online/leagues/stats?season_id=<uuid>` returns that member's award for the selected season.
- Existing wallet, VIP balance, and payments are not changed.

## Validation
- League tests: 7/7 passed.
- Backend suite: 127 passed, 1 pre-existing release-CI keystore-signature test failed.
- `node --check src/server.js` passed.
- Migration `024_online_league_rewards_stats.sql` must be applied before deployment.
- No live DB migration, API integration test, or Android device test was run.
