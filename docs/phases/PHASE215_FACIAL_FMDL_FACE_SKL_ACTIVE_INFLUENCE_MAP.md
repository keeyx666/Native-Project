# PHASE215 — FACIAL.FMDL ACTIVE INFLUENCE TO FACE.SKL NAME MAP

Date: 2026-12-19  
Branch: main  
Scope: read-only direct binary parse of the supplied Body Global Model v11 `facial.fmdl` and `face.skl`. This phase verifies active influence resolution by exact bone name, not transform equivalence or a production skin export.

## Source files

| Asset | Size |
|---|---:|
| `facial.fmdl` | 141,087 bytes |
| `face.skl` | 3,409 bytes |

## FMDL structure and mesh results

- FMDL embedded bones: 33.
- Bone groups: 3.
- Meshes: 4.
- Skinned meshes: 4.
- Total skinned vertices: 1,600 (64 + 40 + 156 + 1,340).
- Every vertex in every mesh has four byte weights summing to 255.
- Every active local influence index resolves through its mesh bone group to a valid FMDL embedded bone.
- All 33 FMDL embedded bone names occur exactly once in the 49-record `face.skl` name table.
- No active influence references an absent FMDL bone or absent SKL name.

## Exact name-based FMDL-index to SKL-record mapping

| FMDL bone index | SKL record index | Bone name |
|---:|---:|---|
| 0 | 16 | skf_jaw |
| 1 | 45 | skf_lip_b_l |
| 2 | 46 | skf_lip_b_r |
| 3 | 48 | skf_lip_b_c |
| 4 | 47 | skf_doublechin |
| 5 | 17 | skf_brow_o_l |
| 6 | 18 | skf_brow_i_l |
| 7 | 19 | skf_brow_i_r |
| 8 | 20 | skf_brow_o_r |
| 9 | 21 | skf_glabella |
| 10 | 22 | skf_eyelid_t_l |
| 11 | 23 | skf_eyelid_b_l |
| 12 | 24 | skf_eyelid_b_r |
| 13 | 25 | skf_eyelid_t_r |
| 14 | 28 | skf_nose |
| 15 | 29 | skf_nosewing_l |
| 16 | 30 | skf_nosewing_r |
| 17 | 31 | skf_cheek_l |
| 18 | 32 | skf_cheek_r |
| 19 | 33 | skf_orbicularisoculi_b_r |
| 20 | 34 | skf_orbicularisoculi_b_l |
| 21 | 35 | skf_cheek_s_l |
| 22 | 36 | skf_cheek_s_r |
| 23 | 37 | skf_nasolabialfold_t_l |
| 24 | 38 | skf_nasolabialfold_t_r |
| 25 | 39 | skf_lip_t_l |
| 26 | 40 | skf_lip_t_c |
| 27 | 42 | skf_lip_volume |
| 28 | 41 | skf_lip_t_r |
| 29 | 43 | skf_lip_s_l |
| 30 | 44 | skf_lip_s_r |
| 31 | 1 | sk_neck |
| 32 | 2 | sk_head |

This is a name-derived index map. It is **not** permission to treat FMDL and SKL parent hierarchies as equivalent or to use the FMDL indices directly as glTF joint indices.

## Mesh influence summary

- Mesh 0 (64 vertices; group 0): active slots resolve to brow inner-left, upper/lower eyelid left, nose, cheek left, orbicularis oculi lower-left, and head.
- Mesh 1 (40 vertices; group 1): active slots resolve to upper/lower eyelids on both sides, orbicularis oculi lower-right/left, and head.
- Mesh 2 (156 vertices; group 1): active slots resolve to outer brows, upper/lower eyelids on both sides, cheeks, orbicularis oculi lower-right/left, and head.
- Mesh 3 (1,340 vertices; group 2): active slots resolve to jaw, lower/upper lip regions, double chin, brows, glabella, eyelids, nose/wings, cheeks, orbicularis oculi, nasolabial folds, lip volume, neck, and head.

All reported influence names are drawn from the source FMDL embedded bone table via each mesh's local slot-to-bone-group mapping.

## Important hierarchy discrepancy

The FMDL embedded hierarchy and SKL record parent indices are not identical:
- FMDL records `sk_neck` as root and `sk_head` as its child.
- In `face.skl`, `sk_neck` (record 1) has parent record 0, and `sk_head` (record 2) has parent record 1.
- FMDL `skf_lip_volume` (bone 27) has FMDL parent 26 (`skf_lip_t_c`), while the matching SKL record 42 has parent -1.
- The other facial FMDL bones are recorded with parent -1, and their matching SKL records are also roots.

These differences must remain explicit. No hierarchy was flattened, reconciled, or altered.

## Decision

**PASS:** active FMDL influence slots resolve to FMDL bone names; all 33 names have unique matches in `face.skl`; all four meshes' weight sums equal 255.

**NOT PASSED / STILL BLOCKED:** intended FMDL-SKL pairing authority, transform convention, parent hierarchy reconciliation, inverse-bind construction, rest-pose vertex parity, FTEX/material decoding, controlled facial deformation, and Android Filament rendering.

No GLB was exported, no player registry mapping was enabled, and no Android UI, APK, or `.Xsave` data was changed.
