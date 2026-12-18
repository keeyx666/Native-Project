# Phase 229 — Master League team-strength allocation optimization

## Audit finding
The Master League home match panel computes each club's strength from the 11 highest player OVR values. The previous implementation retained every eligible player's OVR in per-club lists and sorted every full list, although only 11 values per club contribute to the result.

## Change
- Keep at most the best 11 OVR values for each club while scanning the world-player records.
- Replace a club's current lowest retained OVR only when a higher OVR is found.
- Compute the same arithmetic mean from the retained XI.
- Preserve retired-player exclusion, invalid club/OVR filtering, and the existing per-screen strength cache.

## Expected impact
Reduces temporary list growth and sorting work for clubs with large squads/world datasets. The world-player JSON is still traversed once when the strength cache is first populated; this change does not claim to remove that scan or guarantee a measured frame-time improvement.

## Validation status
- Source-level review confirms the cache still averages up to 11 highest eligible OVR values.
- Android unit tests, Gradle build, and device profiling are pending GitHub Actions / device validation.
- No save schema, .Xsave, player attributes, league rules, or match simulation behavior changed.
