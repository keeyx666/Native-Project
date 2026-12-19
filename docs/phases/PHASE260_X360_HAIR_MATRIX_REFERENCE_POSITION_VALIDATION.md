# PHASE260 — X360 Hair-High Matrix Convention and PES2018 Reference-Position Validation

## Scope
A numerical cross-check was performed on the five compact X360 hair-high models (1080, 2137, 3214, 881, 922), using the exact PES2018 reference bone positions in the pinned `the4chancup/pes-fmdl-blender` `PesSkeletonData.py` source.

For each 3×4 matrix `M = [R | t]`, the candidate reference position was recovered as:

`p = -transpose(R) × t`

This is the translation implied by the inverse of the rigid affine transform represented by the stored matrix. It was compared against the independent PES2018 bone-position table, in the same coordinate frame. No production code or source asset was modified.

## Numerical results

### Four shared neck/head-base bones
For all five players, the recovered positions for these four bones match the pinned PES2018 reference values to float32 precision:

| Bone | Reference position (x, y, z) | Result |
|---|---|---|
| sk_neck | (0, 1.53205502, 0.03346833) | matches |
| sk_head | (0, 1.64005804, 0.05433055) | matches |
| dsk_neckback | (-0.00003228, 1.62034905, 0.04433158) | matches |
| dsk_scm | (0, 1.58115697, 0.04295431) | matches |

Maximum observed absolute position discrepancy for these four across all five models is below 3e-7 model units.

This is strong numerical evidence that the X360 hair-high 3×4 records use the same reference-position convention as the PES2018 skeleton table for these four shared bones. It also confirms the row-major 3×4 interpretation and the `-Rᵀt` position recovery for this subset.

### Seven facial bones
The same calculation was compared for `skf_jaw`, four brow bones, and two `skf_cheek_s_*` bones. Their recovered positions are close to, but not exactly equal to, the generic PES2018 reference table. Across the five player models:
- minimum per-bone positional error is approximately 0.01 mm;
- maximum observed error is approximately 17.90 mm;
- the facial differences vary by player.

These differences may reflect player-specific face calibration/reference data or version/content variation. The comparison alone does not identify the cause. They must not be erased by substituting generic reference positions.

## Matrix-role conclusion
The numerical agreement for the four shared bones supports interpreting the stored matrices as inverse affine transforms of reference-pose bone frames (equivalently, the matrices encode the reference orientation/transform whose inverse translation recovers the listed bone position). This is materially stronger than checking orthonormality alone.

However, this phase does **not** prove:
- the full parent-index hierarchy for every X360 face helper bone;
- the exact transform multiplication order used by the PES18 Xbox 360 runtime;
- the complete face-diff calibration application;
- that all seven facial bones should use generic PES2018 reference positions;
- a ready-to-use GLB inverse-bind array without explicit hierarchy and coordinate-system conversion.

## Audit correction
A separate exploratory checker emitted false matrix-rigidity warnings because it sliced the first nine floats of a row-major 3×4 matrix as if the 3×3 linear part were contiguous. In a 3×4 row-major matrix, the linear rows are at scalar offsets [0:3], [4:7], and [8:11]. The warnings from that checker are invalid and must not be used as evidence against the matrices. The direct reshape-to-3×4 audit and this position-recovery check are the valid checks.

## Gate status
- Row-major 3×4 matrix layout: CONFIRMED for the tested five hair-high models.
- `-Rᵀt` recovery matches PES2018 reference positions for sk_neck, sk_head, dsk_neckback, dsk_scm: PASS across all five.
- Facial-bone position comparison: close but player-dependent; cause unresolved.
- Generic render-parent metadata as authoritative X360 SKL parent indices: NOT ESTABLISHED.
- Full GLB inverse-bind construction and skinned export: still gated on complete hierarchy and conversion validation.
- Production decoder/runtime changes: NOT APPROVED.

## Next validation
1. Compare the four shared bone rotation blocks with the PES2018 face/body reference matrices, not only their recovered positions.
2. Use the exact PES2018 face render-parent data for a diagnostic hierarchy while retaining explicit missing-parent nodes; do not claim it is the original X360 hierarchy.
3. Compare player-specific facial matrix offsets against each player's decoded `face.xml` calibration only as a hypothesis test; do not infer semantic correspondence from correlation alone.
4. Produce a diagnostic-only transform report or geometry preview before any skinned GLB.
 
## Sources
- PES2018 skeleton position and render-parent data (pinned revision):
  `https://github.com/the4chancup/pes-fmdl-blender/blob/231093d3a056176b8d6e33e79d13f5563b27b985/pes-fmdl/PesSkeletonData.py`
- PES MODEL section-0 matrix/bone-ID format notes:
  `https://github.com/the4chancup/pes-model-blender/blob/master/format.txt`
