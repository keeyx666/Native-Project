# Phase 181 — .Xsave Player Identity Extraction

## Implemented
- Added a server-side extractor for the documented `gameplayers` table using the explicit `card`, `serial`, and `json` columns.
- Produces a sorted SHA-256 digest of stable `card:serial` identities.
- Deliberately excludes mutable career fields such as player name, OVR, position, attributes, club, and shirt number. Those can legitimately change during an offline career and must not cause identity drift.
- Rejects unknown column layouts, malformed player JSON, invalid IDs, duplicate identities, and out-of-range player counts.
- The `.Xsave` parser now includes this structural roster result while continuing to set `competitiveEligible: false`.

## Important boundary
This is **not** official-catalog verification or anti-cheat approval. It proves only that the save contains structurally valid, unique card/serial identities in the recognized table layout. A future trusted catalog must establish that each identity is legitimate, and server-side career rules must validate transfers, development, generated players, and other legal progression. The client cannot author or update that catalog.

## Tests
- Added Node tests for stable ordering, mutable career changes, unknown schema, malformed data, and duplicate identities.
- Android build/device tests were not run.
