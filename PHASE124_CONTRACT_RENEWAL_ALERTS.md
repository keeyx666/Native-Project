# Phase 124 — Contract Renewal & Expiry Alerts

- Added authenticated member-scoped `GET /v1/online/leagues/contracts/alerts?season_id=...`.
- Returns contracts with four weeks or less remaining, including expired contracts if present.
- Added `POST /v1/online/leagues/contracts/renew` alias using the existing atomic contract-signing path; ownership and weekly wage cap checks remain server-enforced.
- Added native API client methods to fetch contract alerts and renew a contract.
- Alerts are pull-based when the client refreshes; no background push notification or automatic weekly countdown was introduced.
- Database migration and live API/device tests were not run.
