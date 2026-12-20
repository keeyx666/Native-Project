# PHASE343 — ARM FMDL PES21 Template Bind-Source Verification

Date: 2026-12-20  
Repository: `keeyx666/Native-Project`  
Base: `main` (post-PHASE342)  
Archive: `New.Body.Global.Model.v11.zip`  
Model: `common/arm.fmdl`  
Shared skeleton: `common/body.skl`

## Objective

Determine which data source supplies bind matrices for the ARM FMDL when the archive has no same-basename `arm.skl`. Distinguish FMDL position fields, optional FMDL bone-matrix data, companion SKL matrices, and the PES21 template skeleton.

## 1. Source archive inventory

The archive contains these seven SKL members:

- `common/body.skl`
- `common/boots.skl`
- `common/face.skl`
- `common/hand_l.skl`
- `common/hand_r.skl`
- referee flag scene skeletons `referee_f_close.skl` and `referee_flag.skl`

There is **no `arm.skl`** member. The ARM model therefore has no same-basename companion skeleton in this archive.

The ARM FMDL's parsed section-1 buffers are:

| Block | Bytes | Meaning in the inspected FMDL codec |
|---|---:|---|
| 0 | 80 | FMDL string buffer |
| 1 | **0** | optional per-bone local-space matrix block |
| 2 | 86,492 | shared vertex/index data |
| 3 | 617 | auxiliary string/data buffer |

Block 1 is present but empty. It does not provide a usable per-bone matrix set.

## 2. Modern version-aware converter behavior

The inspected `the4chancup/unlimited-tool-works` implementation documents:

- FMDL `local_position`: position relative to the parent bone.
- FMDL `world_position`: position in model space.
- These are position fields, not the full 3×4 bind matrix.
- The FMDL-to-IR importer reads a companion `.skl` matrix by bone name when one is supplied.
- If no companion SKL exists, it resolves the matrix from the PES21 template skeleton tables.
- The template lookup explicitly uses `PesVersion::Pes21`, with body first, then face and hands.
- The importer keeps FMDL parentage; when a companion SKL parent differs, the FMDL parent wins and the SKL parent is reported as a dropped native field.
- The FMDL's optional local-space bone-matrix block is treated as redundant with the SKL/template bind pose and is not carried into the canonical IR.

This is a specific converter implementation, not a Konami runtime trace. It is useful evidence for a safe source-selection strategy.

## 3. Application to Body Global Model v11

The following facts now align:

1. The archive's `body.skl` is byte-identical to the extracted PES21 `body.skl` (PHASE340).
2. The ARM FMDL contains 20 bone names; all 20 resolve in that exact 175-bone body skeleton (PHASE341).
3. The ARM FMDL has no same-basename `arm.skl`.
4. Its optional section-1 block-1 bone-matrix payload is empty.
5. The version-aware converter's no-companion path uses the PES21 template matrices by bone name.

**Result:** the evidence-backed bind-matrix source for the standard ARM bone names is the exact PES21 body skeleton/template, not the FMDL `localPosition`/`globalPosition` values and not a guessed identity matrix. This is the best-supported conversion path for this asset pair.

## 4. What this does not solve

- The render-parent table remains a manually transcribed names-only table, not a game-file field or exact Body v11 runtime trace.
- The table's 139 entries span body, hands, and face; names absent from it are roots in that implementation. The four ARM skin-helper bones absent from the table remain an unresolved attachment question for this exact package.
- FMDL subset parentage is not the complete 175-joint render hierarchy.
- The exact matrix multiplication order, axis/handedness mapping to the target glTF scene, and node-local composition must still be independently checked.
- The known-pose deformation and shoulder/forearm attachment have not been compared against a trusted PES21 runtime result.
- The old GLB remains `DIAGNOSTIC_ONLY_NOT_RELEASE_APPROVED`.

## 5. Required next implementation step

Build a new **diagnostic-only** GLB candidate using:

1. The exact PES21 body SKL transforms for all standard names.
2. The reference render-parent table as an explicitly labeled candidate mapping.
3. Root treatment for names absent from that table, with no SKL-parent fallback.
4. Preserved FMDL geometry, UVs, normals, indices, and all source weights.
5. Full provenance in the GLB extras and an audit JSON that clearly marks the hierarchy as unverified.

This candidate may be used for structural inspection and a visual comparison, but not player assignment or release until the remaining runtime and known-pose gates pass.

## Project impact

- No original ZIP or source asset changed.
- No production GLB or Android runtime asset changed.
- No player assignment, Master League data, or `.Xsave` changed.
- The evidence-backed bind source is now narrowed to the exact PES21 template skeleton.
- The release gate remains fail-closed.

## References

- FMDL-to-IR importer: https://github.com/the4chancup/unlimited-tool-works/blob/main/crates/libs/model_convert/src/formats/fmdl/import.rs
- PES21 template lookup: https://github.com/the4chancup/unlimited-tool-works/blob/main/crates/libs/model_convert/src/formats/fmdl/mod.rs
- FMDL semantic bone positions: https://github.com/the4chancup/unlimited-tool-works/blob/main/crates/libs/fmdl/src/model/mod.rs
- FMDL record layout: https://github.com/the4chancup/unlimited-tool-works/blob/main/crates/libs/fmdl/src/format/records.rs
- PES21 skeleton inventory and extracted source: https://github.com/the4chancup/unlimited-tool-works/blob/main/resources/skeletons/README.md
- PHASE340 exact SKL identity; PHASE341 raw FMDL/SKL position crosswalk; PHASE342 field-semantics qualification.


## PHASE344 output — diagnostic-only GLB generated

A new candidate was generated from the exact PES21 body SKL transforms and the inspected community `render_parents.rs` table. Every one of the 175 body.skl names is assigned either an explicit table edge or a render root; **no SKL-parent fallback** is used. The four ARM skin-helper names absent from the table are roots in this diagnostic candidate, not guessed children.

Artifact: `KeeyX_Body_Global_Model_v11_arm_PES21_RENDER_PARENT_DIAGNOSTIC.glb`  
SHA-256: `e50e3c39ec7b4f51fefabd1846809d0ee100f5f1c68c208bee0adddccc1ad040`  
Size: 234,580 bytes.  
Audit: `KeeyX_Body_Global_Model_v11_arm_PES21_RENDER_PARENT_DIAGNOSTIC.json`.

The GLB parser check reads one geometry (1,690 vertices, 3,146 triangles) and a 175-joint skin. This proves structural readability only. The candidate has 67 explicit render-parent edges and 108 roots under the reference table's absent-entry rule. The CPU rest check is algebraic because inverse binds are computed from the same source matrices; the small forearm translation is a synthetic smoke test, not a known PES pose. No runtime animation or independent pose validation was performed.

The artifact is therefore strictly `DIAGNOSTIC_ONLY_NOT_RELEASE_APPROVED`. It is not assigned to a player or included in Android runtime data. See PHASE344 for all checks and limitations.
