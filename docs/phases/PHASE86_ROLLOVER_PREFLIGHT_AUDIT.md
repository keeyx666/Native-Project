# Phase 86 — New Season Rollover Preflight

- Added a read-only preflight guard for completed-season rollover.
- Requires a fully completed and archived season, matching season/team identity, matching competition identity, the user's club in world data, player data, and core finance fields.
- Added tests for valid preserved data and missing/mismatched core data.
- No rollover mutation was introduced. Inspection confirms the project does not yet define a complete rollover contract for calendar advancement, schedule regeneration, transfers/contracts, competition membership, or promotion/relegation. Creating a new season without those rules risks partial or destructive save changes.
- Existing active season, world, player, squad, finance, transfer, and history data are not modified by this phase.
- Tests were added but not executed; Gradle build and Android device validation were not run.
