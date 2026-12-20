# PHASE341 — ARM FMDL to Exact PES21 SKL Bind-Position Crosswalk

Date: 2026-12-20  
Repository: `keeyx666/Native-Project`  
Base: `main` at `2201620f91ac57c4f364635355d6454a1d6c5d8d`  
Source archive: `New.Body.Global.Model.v11.zip`  
Selected pair: `common/arm.fmdl` + `common/body.skl`

## Objective

Use the exact PES21 `body.skl` identity established in PHASE340 to compare all ARM FMDL bone definitions against the shared body skeleton by exact bone name. This is a source-data crosswalk, not a GLB export or a runtime animation test.

## Method

- Read the original ZIP without modifying it.
- Parse the FMDL section-0 bone definitions and their FMDL-local parent indices.
- Parse the SKL header and all 175 records using the documented 56-byte record layout.
- Resolve each FMDL bone name against the exact PES21 SKL name table.
- Compare the FMDL `globalPosition.xyz` against the translation column of the corresponding SKL 3×4 bind transform.
- Keep units in source coordinates; no meter conversion or axis remap is assumed.

## Results

- FMDL embedded bone definitions: **20**.
- Names resolving uniquely in the exact PES21 body skeleton: **20 / 20**.
- Position comparisons within (10^{-6}) source units: **18 / 20**.
- Two exceptions: `dsk_elbow_l` and `dsk_elbow_r`, each with approximately **0.0289** source-unit distance between FMDL globalPosition and SKL bind translation.
- The 18 active weighted influence names are all present in the 20-name FMDL group and resolve in the 175-bone PES21 SKL.

### Position comparison

| FMDL bone | FMDL global XYZ | PES21 SKL bind translation XYZ | Euclidean delta |
|---|---|---|---:|
| `sk_upperarm_l` | (0.195000201, 1.467054963, 0.033468451) | (0.195000201, 1.467054009, 0.033468641) | 0.000000972 |
| `sk_upperarm_r` | (-0.195002303, 1.467056990, 0.033469010) | (-0.195002303, 1.467056990, 0.033469010) | 0 |
| `sk_forearm_l` | (0.399118900, 1.261996031, 0.013814410) | (0.399118900, 1.261996031, 0.013814410) | 0 |
| `sk_forearm_r` | (-0.399120897, 1.261998057, 0.013815100) | (-0.399120897, 1.261998057, 0.013815100) | 0 |
| `sk_hand_l` | (0.603476286, 1.063923955, 0.069542028) | (0.603476286, 1.063923955, 0.069542028) | 0 |
| `sk_hand_r` | (-0.603478611, 1.063925982, 0.069542952) | (-0.603478611, 1.063925982, 0.069542952) | 0 |
| `dsk_elbow_l` | (0.399118900, 1.261996031, 0.013814410) | (0.397884309, 1.260460973, -0.015016590) | 0.028898221 |
| `dsk_elbow_r` | (-0.399120897, 1.261998057, 0.013815100) | (-0.397881001, 1.260460019, -0.015017000) | 0.028899704 |

The full 20-bone numerical comparison is retained in the PHASE341 audit work, with the remaining 12 names also within the stated (10^{-6}) threshold.

## Parent-index crosswalk

FMDL parent indices are local to the 20-bone ARM subset. The SKL parent index refers to the full 175-bone PES21 body skeleton. Examples:

- `sk_upperarm_l`: FMDL parent is `-1` (subset root); SKL parent is `sk_shoulder_l`.
- `sk_upperarm_r`: FMDL parent is `-1`; SKL parent is `sk_shoulder_r`.
- `sk_forearm_l` and `sk_forearm_r`: both FMDL and SKL parent to their corresponding upperarm bones.
- `sk_hand_l` and `sk_hand_r`: both FMDL and SKL parent to their corresponding forearm bones.
- Most helper bones are FMDL subset roots and SKL roots; their display hierarchy must not be inferred from those local parent values.

This independently confirms why FMDL parent indices cannot be copied directly into the complete GLB skeleton.

## Render-parent candidate comparison

The inspected PES conversion reference `render_parents.rs` explicitly separates render parentage from SKL parentage. For the 18 active ARM influence names:

- 14 have explicit entries in that reference table, and the candidate script's entries for those names agree with it.
- Four skin-helper names are absent: `dsk_upperarm_skin_l`, `dsk_upperarm_skin_r`, `dsk_upperarm_skin_t_l`, and `dsk_upperarm_skin_t_r`.
- That reference implementation treats names absent from its table as render roots. The earlier local candidate instead supplied parent links for those four names.

Because the table is manually transcribed and is not an engine-extracted PES21 runtime trace, neither its root behavior nor the candidate's additional four parent links is promoted as final truth here. The disagreement is recorded as an explicit unresolved hierarchy gate.

## Interpretation

The exact PES21 SKL identity plus 20/20 name resolution and 18/20 near-identical FMDL/SKL global translations strongly corroborate that `arm.fmdl` is authored against this shared body skeleton. The two elbow helper offsets require a separate explanation and must not be normalized away.

The translation agreement supports a shared model-space position basis for most ARM bones. It does not prove the 3×3 rotation interpretation, renderer multiplication order, handedness, final glTF local matrices, or inverse-bind composition.

## Release decision

**No production GLB is approved by PHASE341.**

The previous GLB remains `DIAGNOSTIC_ONLY_NOT_RELEASE_APPROVED`. No candidate hierarchy is silently replaced, and no GLB is generated from the manual render-parent table.

## Next gate

1. Explain the two elbow helper position offsets from FMDL/SKL semantics or a trusted PES21 export.
2. Establish whether the shared render-parent table is valid for this exact PES21 player model and how the four absent skin-helper bones are attached by the game.
3. Verify the FMDL mesh coordinate basis and bind-transform matrix application with an independent PES21 rest-pose reference.
4. Validate at least one known articulated arm pose against independently measured deformed vertices.
5. Only then rebuild the GLB with proven node-local and inverse-bind matrices.

## Project impact

- Original ZIP and all source member bytes remain unchanged.
- No Android runtime, player assignment, Master League data, or `.Xsave` changed.
- No new GLB was generated or promoted.
- This phase adds a numerical FMDL-to-PES21-SKL crosswalk and preserves the fail-closed export gate.

## References

- PHASE340: `docs/phases/PHASE340_BODY_V11_PES21_SKELETON_EXACT_MATCH_AND_RENDER_HIERARCHY.md`
- PES21 skeleton source inventory: https://github.com/the4chancup/unlimited-tool-works/blob/main/resources/skeletons/README.md
- SKL parser: https://github.com/the4chancup/unlimited-tool-works/blob/main/examples/skl.py
- Skeleton parent and bind transform implementation: https://github.com/the4chancup/unlimited-tool-works/blob/main/crates/libs/model_convert/src/skeletons/mod.rs
- Render-parent candidate table: https://github.com/the4chancup/unlimited-tool-works/blob/main/crates/libs/model_convert/src/skeletons/render_parents.rs


## PHASE342 semantics correction — FMDL position field meaning is not established

The numerical crosswalk above is retained as a raw-value comparison, but its interpretation is narrowed. The inspected FMDL reference implementation's `FmdlFile.py` explicitly warns that the names `localPosition` and `globalPosition` are misleading: their exact semantics appear to vary across different games using FMDL and even across different bones in the same model.

The same reference code uses these fields contextually rather than treating them as universal bind-matrix translations:

- In `IO.py`, bones present in the known `PesSkeletonData` table use the table's display start/end positions; only bones absent from that table use FMDL `localPosition` as a head and `globalPosition` as a tail.
- In `FmdlMeshSplitting.py`, `globalPosition` is used as a reference point for orienting a split direction relative to the vertex cloud.

Therefore the 18/20 numerical proximity to PES21 SKL matrix translations is **not proof** that the FMDL field is a bind-pose translation or that both fields have identical semantics. It remains a useful name/value correspondence signal. The two elbow offsets remain recorded without correction or normalization.

The PHASE341 statement that this comparison supports a shared model-space position basis is superseded. No matrix-basis, bind-pose, or transform-convention conclusion may be drawn from that numerical comparison alone. The exact PES21 `body.skl` byte identity remains independently proven by PHASE340.
