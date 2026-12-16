# Phase 58 — Master League Season Contributions

## Changes
- Added a native season leaderboard for total goal contributions (goals + assists).
- Each row shows the total and its goals/assists split.
- Ranking uses existing SeasonData scorer records; ties are ordered by goals, then player name.
- Existing top scorer, assist, and rating boards remain available.

## Data and compatibility
- No new save fields or database tables.
- No changes to `.Xsave` / `.imlsave` serialization.
- No player/coach 3D assets added.
- No WebView added.

## Validation
- Source-level change only; ZIP integrity checked after packaging.
- Android Gradle build and device test not run in this environment.
