# PHASE331 — FACE DT CPK v19 Crosswalk and Transform Evidence

**Status:** workflow verified successful; research-only; no production decoder or GLB authorization.  
**Date:** 2026-12-20  
**Branch:** `main`  
**Workflow run:** [Face CPK Extraction Probe #53](https://github.com/keeyx666/Native-Project/actions/runs/50576653491)  
**Run ID:** `50576653491`  
**Commit:** `29091d41a3e7b9ab1692bc5d8b90b8f763cadfbf`  
**Artifact:** `keeyx-face-cpk-probe` (68,322,797 bytes; artifact ID `17345752513`)

## Scope and preservation

This phase continues the FACE DT CPK investigation only. Body Global / Body v11 is not used as a reference for FACE geometry, hierarchy, transforms, decoding, or texture interpretation. Source CPK, MODEL, DIF, XML, MTL, and DDS data are treated as read-only. No source bytes were rewritten, reordered, stripped, padded, concatenated, or otherwise normalized. No GLB was emitted.

## Workflow correction and verification

The prior run failed in the shell command for the section 4/5/6 crosswalk because of an invalid line continuation. The workflow command was corrected in commit `29091d41a3e7b9ab1692bc5d8b90b8f763cadfbf` and re-run. Run #53 completed with conclusion **success**; all 35 numbered workflow steps completed, including section crosswalk, both centroid diagnostics, material provenance, and both artifact uploads.

## Strict sample coverage

- 29 `face_high_x360.model` files were inventoried.
- 2 strict complete v19 samples were accepted: player IDs `3214` and `881`.
- 27 samples were rejected or incomplete under the strict wrapper/stream grammar. Reasons include incomplete zlib streams and files that are not recognized byte-zero 16-byte WESYS wrappers.
- Conclusions below are therefore limited to the two complete samples; they must not be generalized to every FACE package.

## Section 4/5/6 crosswalk

Across the two strictly complete samples:
- Candidate-C pointer starts are identical.
- Section-4 field-1 targets are identical.
- Section-5 bone-name lists are identical.
- Section-6 material-name lists are identical.
- Section-4 field-5 uses stride 12 in both samples.
- Section-4 field-2 does **not** have a uniform stride across both samples.
- Two structural crosswalk signatures were observed.

Section-4 field-5 stride 12 is a repeatable structural observation, not proof of a semantic type. The section-1 candidate-C targets expose bounded 80-byte windows containing 20 finite float32 values each, but these remain numeric windows only; no geometry semantics are assigned. The crosswalk report explicitly warns that only strictly complete models with the observed v19 array grammar were audited.

## Inverse-matrix translation vs named weighted centroid

The two complete samples each contain 40 bone names and 40 matrices; all 40 passed the matrix-basis preflight. Each sample has 31 facial `skf_` bones.

| Player | Inverse-matrix translation RMS | Direct matrix fourth-column RMS | Random permutation median | Random min | Random <= correct |
|---|---:|---:|---:|---:|---:|
| 3214 | 0.0102473987 | 1.5640355681 | 0.0401638184 | 0.0327508482 | 0 / 1000 |
| 881 | 0.0099525278 | 1.5648745900 | 0.0402792847 | 0.0332862404 | 0 / 1000 |

For both samples, the inverse-matrix translation paired by bone name is substantially closer to the named weighted centroid than the direct fourth column and all 1,000 tested random permutations. This is strong evidence for the tested interpretation **within these two complete samples**: inverse-matrix translation corresponds closely to the named facial weighted-centroid positions.

It is not yet proof of the full transform convention, hierarchy composition, bind-pose/world-space relationship, animation behavior, or a production-ready decoder. Head/neck comparisons also remain separate from the facial `skf_` result.

## DIF named-anchor diagnostic

Both complete samples contain 33 DIF records and a 33-entry mesh-0 palette; 30 named anchor-to-centroid pairs were evaluated.

| Player | Direct same-name RMS | Best translation-fit residual RMS | Random median | Random p10 | Random <= correct |
|---|---:|---:|---:|---:|---:|
| 3214 | 0.9622141487 | 0.0266762182 | 0.0269703224 | 0.0265047845 | 219 / 1000 |
| 881 | 0.9678391537 | 0.0275836615 | 0.0272414129 | 0.026706864? | 818 / 1000 |

The same-name DIF pairing is not consistently better than random permutation after translation fitting. Therefore the hypothesis that DIF records are directly in the same coordinate space as the named weighted centroids is **not supported** by this test. This does not disprove that DIF records are facial anchors; their coordinate space, transform, ordering, or other relationship remains unresolved. No DIF decoder semantics are authorized by this result.

## Package-local material provenance

The artifact includes a package-local MODEL-to-MTL provenance report. For the complete player 3214 sample, the parsed package MTL resolves the mesh material candidates to local definitions:
- `face_phong` → shader `Wrinkle_Face`, with `face.dds`, `face_normal.dds`, and `face_specular_roughness.dds`.
- `head_phong` → shader `Wrinkle`, with the same three face maps.
- `eyelash_mat` → shader `Constant`, with `model/character/face/common/face_eyelash.dds`.
- `eyeocclusion_lambert` → shader `Overlay`, with `eye_occlusion.dds`.

This is package-local material/texture reference evidence, not proof that every referenced external/common texture is included in each extracted player package or that the game shader can be reproduced by a generic GLB material.

## Decision / gates

1. Keep original FACE DT CPK assets unchanged.
2. Keep FACE investigation independent of Body Global.
3. Do not treat section-4 numeric windows or DIF records as decoded geometry/anchors.
4. Do not export GLB yet. Hierarchy composition, DIF coordinate semantics, vertex/index interpretation, skinning behavior, and broader sample coverage remain open.
5. Next research should expand strict complete samples and independently test hierarchy/transform composition while retaining all raw source ranges and rejection reasons. Preserve the successful inverse-matrix finding as a narrow, testable hypothesis—not a universal decoder rule.

## Reproducibility

The run uploaded two artifacts:
- `keeyx-face-cpk-probe` — 68,322,797 bytes, ID `17345752513`.
- `keeyx-x360-structure-preflight` — 9,559 bytes, ID `17345851619`.

The workflow run URL above is the authoritative record of the successful execution. This phase does not claim an APK build, app integration, or GLB generation.
