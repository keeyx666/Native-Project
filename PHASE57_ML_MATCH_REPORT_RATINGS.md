# Phase 57 — Master League Match Report & Player Ratings

## Changes
- Match reports now show sorted player ratings for both the user's team and the opponent.
- Goal and assist markers remain beside the relevant player's name.
- Rating pills retain the existing performance thresholds and visual colors.
- Match-stat comparison rows and proportional home/away bars remain in place.
- Uses existing `MatchStats` data and does not add or alter save fields.

## Scope safeguards
- No player database, squad, transfer, finance, or save schema changes.
- No 3D player/coach assets reintroduced.
- Native Android UI only; this change adds no WebView.

## Validation
- Source patch applied to `GameScreens.java`.
- ZIP CRC validation performed after packaging.
- Gradle build/device test not run in this environment.
