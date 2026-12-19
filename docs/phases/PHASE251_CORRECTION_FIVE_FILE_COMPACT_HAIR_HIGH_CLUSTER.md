# PHASE251 — Correction: Five-File Compact Hair-High Cluster

## Correction
PHASE250 identified four hair-high files in the 64,848-byte decoded-size cluster. A complete re-enumeration of all 29 hair-high records shows **five** files, not four:

- 1080
- 2137
- 3214
- 881
- 922

All five decompress to exactly 64,848 bytes and pass root-array preflight. Their decoded SHA-256 hashes are different; therefore equal decoded size and matching root-array counts do not establish identical content.

## Shared root-array signature
The five files share these section counts in the current parser's structural inventory:
- section 0: 3
- section 1: 2
- section 2: 3
- section 3: 3
- section 4: 2
- section 5: 11
- section 6: 2
- section 7: 2

The shared count signature is a useful candidate for a compact model subtype, but section semantics and geometry equivalence have not been established by this comparison alone.

## Boundary
- Five-file compact size cluster: CONFIRMED.
- Shared root-array count signature: CONFIRMED.
- Identical decoded bytes or geometry: NOT ESTABLISHED.
- Face-high equivalence for player 922: NOT ESTABLISHED.
- Production decoder or GLB export changes: NOT JUSTIFIED.

## Next validation
Compare parsed mesh, material, skeleton, vertex, and index records for these five hair-high files. Preserve their separate hashes and do not collapse them into a shared asset unless full content equivalence is demonstrated.
