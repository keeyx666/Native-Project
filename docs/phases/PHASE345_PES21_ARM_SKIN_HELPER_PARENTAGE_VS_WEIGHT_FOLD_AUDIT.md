# PHASE345 — PES21 ARM Skin-Helper Parentage vs Weight-Fold Audit

Date: 2026-12-20  
Repository: `keeyx666/Native-Project`  
Base: `main` after PHASE344  
Input: original `New.Body.Global.Model.v11.zip`, member `common/arm.fmdl`

## Objective

Resolve the four active ARM skin-helper bones that are absent from the inspected PES render-parent table. Explicitly distinguish:
1. FMDL subset parent indices;
2. render/editor parent relationships;
3. fold targets used to redirect weights when a target PES version lacks a bone.

These concepts must not be substituted for one another.

## 1. Exact ARM FMDL parent records

The FMDL parser was run directly against the untouched archive member. All four skin-helper bones have FMDL subset parent index `-1`:

| Bone | FMDL parent index | FMDL parent name |
|---|---:|---|
| `dsk_upperarm_skin_l` | -1 | none in ARM subset |
| `dsk_upperarm_skin_r` | -1 | none in ARM subset |
| `dsk_upperarm_skin_t_l` | -1 | none in ARM subset |
| `dsk_upperarm_skin_t_r` | -1 | none in ARM subset |

This only says that the four bones are roots in the 20-bone ARM FMDL subset. It does not prove that they are roots in the complete runtime/render hierarchy, because FMDL parent indices are subset-local and the full body skeleton is a separate 175-bone structure.

## 2. Render-parent table evidence

The inspected `the4chancup/unlimited-tool-works` `render_parents.rs` table does not contain any of the four names. Its source comment explicitly defines the table as the hierarchy used for mesh splitting and Blender armatures and says that a bone absent from the table is a render root.

Therefore, when following that exact reference implementation, all four are roots:

| Bone | Explicit render-parent entry | PHASE344 resolution |
|---|---|---|
| `dsk_upperarm_skin_l` | absent | render root |
| `dsk_upperarm_skin_r` | absent | render root |
| `dsk_upperarm_skin_t_l` | absent | render root |
| `dsk_upperarm_skin_t_r` | absent | render root |

This is a documented community-converter behavior, not a PES21 runtime trace from the exact Body v11 package. It is acceptable for a diagnostic candidate, not sufficient for release approval.

## 3. Fold table evidence — separate purpose

The same converter's `fold.rs` defines a different table whose comment describes it as: when a target version lacks a bone the model uses, the bone that takes its weight.

Its four entries are:

| Source bone | Weight-fold target |
|---|---|
| `dsk_upperarm_skin_l` | `dsk_upperarm_l` |
| `dsk_upperarm_skin_r` | `dsk_upperarm_r` |
| `dsk_upperarm_skin_t_l` | `dsk_upperarm_l` |
| `dsk_upperarm_skin_t_r` | `dsk_upperarm_r` |

The target is where vertex weights are redirected during version conformance if the source bone is absent from the target skeleton. It does **not** state that the source bone is a child of that target in the render hierarchy.

The converter's retarget implementation confirms this: it resolves fold targets while remapping vertex bone groups, and separately calls `render_parent(name)` when constructing parent links for newly appended bones. The two lookups have different call sites and different semantics.

**Conclusion: the fold table must not be used to fill missing render-parent entries.**

## 4. Exact active weight usage

Raw ARM vertex weights were parsed from the source FMDL. Each count below is the number of non-zero vertex-slot references, not a count of unique vertices; a vertex may reference a bone in more than one context only if its influence lanes encode it.

| Active bone | Non-zero vertex-slot references | Sum of raw weight bytes |
|---|---:|---:|
| `dsk_upperarm_skin_l` | 426 | 46,003 |
| `dsk_upperarm_skin_r` | 426 | 46,003 |
| `dsk_upperarm_skin_t_l` | 221 | 10,442 |
| `dsk_upperarm_skin_t_r` | 221 | 10,442 |
| `sk_upperarm_l` | 494 | 31,929 |
| `sk_upperarm_r` | 494 | 31,929 |
| `dsk_forearm_t_l` | 634 | 73,770 |
| `dsk_forearm_t_r` | 634 | 73,770 |
| `dsk_forearm_l` | 323 | 45,260 |
| `dsk_forearm_r` | 323 | 45,260 |
| `sk_forearm_l` | 8 | 19 |
| `sk_forearm_r` | 8 | 19 |
| `dsk_elbow_l` | 214 | 5,986 |
| `dsk_elbow_r` | 214 | 5,986 |
| `sk_hand_l` | 59 | 725 |
| `sk_hand_r` | 59 | 725 |
| `dsk_wrist_l` | 37 | 1,341 |
| `dsk_wrist_r` | 37 | 1,341 |

Every vertex's four raw weight bytes sum to 255. No vertex is unweighted. This confirms that the four skin-helper bones are genuinely used by the ARM mesh; they are not unused metadata.

## 5. Previous candidate status

- The PHASE344 candidate follows the external render-parent table exactly and leaves the four absent skin-helper entries as roots.
- The earlier pre-PHASE344 candidate linked the skin-helper bones into the upperarm chain. That mapping has no independent render-hierarchy evidence in the FMDL subset parent records or the external render-parent table.
- The pre-PHASE344 candidate remains superseded and diagnostic-only.
- PHASE344 remains diagnostic-only because the external render-parent table is manually transcribed and no exact runtime pose has been validated.

No new GLB was generated in PHASE345. Do not change the current PHASE344 diagnostic candidate based solely on fold targets.

## 6. What would resolve the remaining hierarchy question

A trustworthy resolution requires at least one of:

1. An exact PES21 player/body model export that preserves the runtime render hierarchy for these four names.
2. A game-side or trusted tool trace showing the parent node used when evaluating these bones in the exact PES21 model.
3. An independently validated known-pose deformation comparison that distinguishes root vs upperarm-parent behavior for the skin-helper weights.

The FMDL local parent index and fold-target table do not supply this evidence.

## Project impact

- Original ZIP and source FMDL/SKL/FTEX bytes remain unchanged.
- No GLB regenerated, replaced, or promoted.
- No Android runtime, player assignment, Master League data, or `.Xsave` changed.
- PHASE344 is annotated to prevent fold targets being misread as render parents.
- Release gate remains fail-closed.

## References

- Render-parent table: https://github.com/the4chancup/unlimited-tool-works/blob/main/crates/libs/model_convert/src/skeletons/render_parents.rs
- Fold/weight-transfer table: https://github.com/the4chancup/unlimited-tool-works/blob/main/crates/libs/model_convert/src/skeletons/fold.rs
- Retarget implementation (separate fold and render-parent operations): https://github.com/the4chancup/unlimited-tool-works/blob/main/crates/libs/model_convert/src/skeletons/retarget/mod.rs
- Exact source parsing and weights: `/mnt/data/phase344/source/arm.fmdl` with the PHASE344 audit builder.
- Prior diagnostic artifact: PHASE344.


## PHASE347 correction — separate original render-parent source found

A direct inspection of `the4chancup/pes-fmdl-blender/pes-fmdl/PesSkeletonData.py` found a `Bone` class with separate `sklParent` and `renderParent` fields. Its body table explicitly declares the four skin-helper render parents:

- `dsk_upperarm_skin_t_l -> sk_upperarm_l`
- `dsk_upperarm_skin_l -> dsk_upperarm_skin_t_l`
- `dsk_upperarm_skin_t_r -> sk_upperarm_r`
- `dsk_upperarm_skin_r -> dsk_upperarm_skin_t_r`

The same file's `skeletonBones['PES2019']['body']` list includes all four names. All four names also exist in the exact PES21 `body.skl` from this archive. This is explicit render-parent metadata, unlike the fold/weight-transfer table.

Therefore, PHASE345's statement that these names are absent from the modern Rust table remains accurate, but the broader implication that there is no separate render-parent source for them is superseded. See PHASE347/348. The Python source is version-scoped PES2019 community metadata, not an engine trace for this exact PES21 package.
