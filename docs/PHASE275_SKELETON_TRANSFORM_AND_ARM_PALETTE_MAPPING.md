# PHASE275 — Skeleton Transform and Arm Palette Index Mapping

## Inputs
- Decoded `body.skl` and `arm.model` from PES2018 CPK Inventory CI #44 artifact (run [50490796344](https://github.com/keeyx666/Native-Project/actions/runs/50490796344)).
- Skeleton: 76 records, 56 bytes each, Big Endian.
- Arm model palette: 16 names; one bone group contains palette IDs 0..15.

## 12-float transform payload analysis
Each skeleton record's final 48 bytes parse as 12 Big Endian float32 values, arranged as a 3×4 affine matrix candidate:
`[r00 r01 r02 tx; r10 r11 r12 ty; r20 r21 r22 tz]`.

Numerical checks across all 76 records:
- All 12-float payloads are finite.
- Maximum Frobenius error of `R × Rᵀ - I`: 0.000001678.
- Rotation-basis determinant range: 0.999999122 to 1.000000289.
- Translation bounds: X [-0.603479, 0.603477], Y [0.021185, 1.700250], Z [-0.092945, 0.226064].

These values strongly support an orthonormal affine basis plus translation. Under the row-major 3×4 interpretation, parent-relative transforms computed as `inverse(parent_global) × child_global` yield plausible local translations along the main torso and arm chains. Example:
- `sk_belly` root translation approximately (0, 1.09612, 0).
- `sk_chest` relative to `sk_belly`: (0.16722, 0, 0).
- `sk_neck` relative to `sk_chest`: (0.26998, 0.00347, 0).
- `sk_upperarm_l` relative to `sk_shoulder_l`: (0.08992, 0, 0).
- `sk_forearm_l` relative to `sk_upperarm_l`: (0.29, 0, 0).
- `sk_hand_l` relative to `sk_forearm_l`: (0.29, 0, 0).

This is strong structural/numerical evidence for the candidate transform representation, but the exact engine convention (row/column vector application, handedness, and whether these are bind-global transforms) still needs confirmation against an independent known pose or animation.

## Exact arm palette -> body.skl record mapping
All 16 palette names resolve uniquely. Palette indices map as follows:

| Arm palette ID | Bone name | body.skl record index |
|---:|---|---:|
| 0 | sk_upperarm_l | 12 |
| 1 | sk_forearm_l | 15 |
| 2 | sk_hand_l | 16 |
| 3 | sk_upperarm_r | 13 |
| 4 | sk_forearm_r | 14 |
| 5 | sk_hand_r | 17 |
| 6 | dsk_forearm_l | 31 |
| 7 | dsk_upperarm_r | 24 |
| 8 | dsk_forearm_r | 32 |
| 9 | dsk_wrist_l | 27 |
| 10 | dsk_wrist_r | 28 |
| 11 | dsk_forearm_t_l | 33 |
| 12 | dsk_forearm_t_r | 34 |
| 13 | dsk_upperarm_l | 23 |
| 14 | dsk_elbow_r | 30 |
| 15 | dsk_elbow_l | 29 |

The mapping is name-derived and exact for this decoded arm model and skeleton. It does not imply that palette ID equals skeleton record index; the two index spaces are different.

## Remaining gates
- Confirm transform application convention and bind/global semantics from a known animation or independent model reference.
- Determine whether the mesh's 4 influence bone IDs are local palette IDs (the structural probe currently validates them against the local group size).
- Build a CPU skinning check using the resolved palette-to-skeleton mapping and a verified inverse-bind interpretation.
- Validate a posed arm preview before any Android renderer integration.

## Scope
No Android gameplay or renderer code was changed. This phase is a decoded-asset structural/numerical audit, not a claim of production-ready skinning.
