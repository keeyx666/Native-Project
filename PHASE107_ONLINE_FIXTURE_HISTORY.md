# Phase 107 — Online Fixture Details & Match History

- Reused the member-scoped `/v1/online/leagues/fixtures?season_id=...` response; no new public endpoint or account identifiers were added.
- The native fixture panel now opens a complete season fixture/history list rather than the eight-row preview only.
- Each row opens a native match detail dialog with round, home club, away club, status, and final score when played; `played_at` is shown when supplied.
- Empty schedules explain that fixtures activate after the system-managed pool reaches 20 clubs.
- Standings panel continues to open the club directory/profile.
- Network fetching remains on the existing league executor; fixture list uses data already fetched for the dashboard.

Validation: backend route and existing league tests are reused; Android Gradle/device validation is not available in this environment.
