# Phase 123 — Online Player Contracts & Wage Cap

- Added migration `029_online_player_contracts.sql` with season-scoped club wage ceilings and player contract records.
- New authenticated `GET /v1/online/leagues/contracts?season_id=...` returns contracts, weekly payroll, cap, and available weekly wage budget for the requesting member only.
- New authenticated `POST /v1/online/leagues/contracts/sign` signs or renews a contract only for a player in the member's online roster. The server locks the roster and wage budget, calculates replacement payroll, rejects cap overruns, and writes atomically.
- Default weekly wage cap is 1,000,000 KX per club per season; contract duration is 1–260 weeks. Values are online-only and do not modify offline Master League saves or transfer budgets.
- Native API client methods added for reading contracts/payroll and signing/updating a contract.
- This phase provides club-managed contract signing and wage-cap enforcement. It does not simulate player-agent counteroffers, weekly wage deductions, or contract expiry processing yet.
