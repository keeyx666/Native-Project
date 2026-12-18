# Phase 73 — Master League Player Detail & Statistics Polish

- Added a compact seasonal contribution row to the native player detail screen.
- Goals and assists are read from the existing `SeasonData` match ledger and keyed to the player's existing card identity.
- Injury and fatigue labels reuse the existing career repository state.
- Contract expiry is shown only when `contract_until` exists in the player record; otherwise the UI reports that it is unavailable.
- No new save fields, migrations, fabricated statistics, or changes to `.Xsave` serialization were introduced.
- Existing attribute groups, radar, position map, skills, player figure, and edit action remain intact.

Validation: source-level patch applied. Gradle/device validation not performed.
