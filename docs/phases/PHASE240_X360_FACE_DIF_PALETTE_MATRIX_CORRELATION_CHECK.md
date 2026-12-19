# PHASE240 — FACE DIF vs Face Palette and Matrix Correlation Check

## Scope
A read-only comparison was performed for players 3214 and 881 using their decoded FACE DIF payloads and X360 face model data. The 33 DIF records were compared in record order with the 33-entry face mesh bone palette and the corresponding bone-matrix translation components.

## Results

### Record count
- Each DIF contains 33 repeated vector records.
- The face mesh bone palette contains 33 global bone IDs.
- The count match is exact for both players.

### Palette-order comparison
The 33 DIF vectors do not numerically match the translation column of the corresponding palette-ordered bone matrices:
- Player 3214: component-wise RMS difference approximately 0.963 model units.
- Player 881: component-wise RMS difference approximately 0.962 model units.
- Per-axis correlation is weak and inconsistent between the two players.
- Nearest-matrix-translation matching is also poor; all 33 DIF vectors select the same nearest matrix translation in this limited direct-space comparison.

The DIF vectors have small magnitudes (milliscale to low-centiscale), while the matrix translations include values around unit scale. No simple direct-space or palette-order identity is supported.

## Interpretation
The shared count of 33 is an observed structural coincidence/correlation candidate, not proof of a one-to-one bone mapping. The current matrix comparison does not support interpreting the DIF vectors as the face palette's matrix translation column.

This does not rule out:
- vectors stored in a different coordinate space,
- local offsets requiring a transform,
- a different 33-item table unrelated to the face palette,
- morph or deformation parameters with a separate topology/index mapping.

No such alternative has been validated.

## Gate status
- DIF 33-record layout: CONFIRMED.
- Face palette has 33 entries: CONFIRMED.
- One-to-one DIF record ↔ palette bone mapping: NOT ESTABLISHED.
- Direct match to palette-ordered matrix translations: NOT SUPPORTED.
- Morph-target or facial-animation semantics: NOT PROVEN.
- Production decoder use: NOT AUTHORIZED.

## Next validation
1. Establish whether corresponding face vertices have stable indexing across players 3214 and 881 before comparing geometry deltas.
2. If topology/index correspondence is proven, test whether DIF vectors correlate with per-bone or per-region geometric changes.
3. Avoid assigning bone names or animation semantics based solely on the matching record count.
