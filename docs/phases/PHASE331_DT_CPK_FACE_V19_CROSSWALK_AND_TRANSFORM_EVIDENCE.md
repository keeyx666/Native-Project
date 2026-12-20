# PHASE331 — FACE DT CPK v19 Crosswalk and Transform Evidence

**Status:** workflow verified successful; research-only; no production decoder or GLB authorization.  
**Date:** 2026-12-20  
**Branch:** `main`  
**Workflow run:** [Face CPK Extraction Probe #53](https://github.com/keeyx666/Native-Project/actions/runs/50576653491)  
**Run ID:** `50576653491`  
**Workflow commit:** `29091d41a3e7b9ab1692bc5d8b90b8f763cadfbf`  
**Phase documentation commit:** `b3fe3ba1b4fde096fcdc49397d502ab5eaab9100`  
**Artifact:** `keeyx-face-cpk-probe` (68,322,797 bytes; artifact ID `17345752513`)

## Scope and preservation

FACE DT CPK only. Body Global / Body v11 is not used as a reference for FACE geometry, hierarchy, transforms, decoding, or texture interpretation. Source CPK, MODEL, DIF, XML, MTL, and DDS data remain read-only. No source bytes were rewritten, reordered, stripped, padded, concatenated, or normalized. No GLB was emitted.

## Workflow correction and verification

The prior run failed in the section 4/5/6 crosswalk shell command because of an invalid line continuation. The workflow command was corrected in `29091d41a3e7b9ab1692bc5d8b90b8f763cadfbf` and re-run. Run #53 completed with conclusion **success**; all 35 numbered steps completed, including the crosswalk, both centroid diagnostics, material provenance, and both artifact uploads.

## Strict sample coverage

- 29 `face_high_x360.model` files inventoried.
- 2 strict complete v19 samples accepted: player IDs `3214` and `881`.
- 27 rejected or incomplete under strict wrapper/stream grammar. Reasons include incomplete zlib streams and files not recognized as byte-zero 16-byte WESYS wrappers.
- Conclusions are limited to the two complete samples.

## Section 4/5/6 crosswalk

Across the two strictly complete samples:
- Candidate-C pointer starts are identical.
- Section-4 field-1 targets are identical.
- Section-5 bone-name lists are identical.
- Section-6 material-name lists are identical.
- Section-4 field-5 uses stride 12 in both samples.
- Section-4 field-2 does **not** have a uniform stride across both samples.
- Two structural crosswalk signatures were observed.

Field-5 stride 12 is a repeatable structural observation, not proof of a semantic type. Section-1 candidate-C targets expose bounded 80-byte windows containing 20 finite float32 values each, but these remain numeric windows only; no geometry semantics are assigned.

## Inverse-matrix translation vs named weighted centroid

Each complete sample contains 40 bone names and 40 matrices; all 40 passed matrix-basis preflight. Each has 31 facial `skf_` bones.

| Player | Inverse-matrix translation RMS | Direct matrix fourth-column RMS | Random permutation median | Random min | Random <= correct |
|---|---:|---:|---:|---:|---:|
| 3214 | 0.0102473987 | 1.5640355681 | 0.0401638184 | 0.0327508482 | 0 / 1000 |
| 881 | 0.0099525278 | 1.5648745900 | 0.0402792847 | 0.0332862404 | 0 / 1000 |

For both samples, inverse-matrix translation paired by bone name is substantially closer to the named weighted centroid than the direct fourth column and all 1,000 tested random permutations. This is strong evidence for this narrow interpretation **within these two complete samples**.

It is not proof of the full transform convention, hierarchy composition, bind-pose/world-space relationship, animation behavior, or a production-ready decoder. Head/neck comparisons remain separate from the facial `skf_` result.

## DIF named-anchor diagnostic

Both samples contain 33 DIF records and a 33-entry mesh-0 palette; 30 named anchor-to-centroid pairs were evaluated.

| Player | Direct same-name RMS | Best translation-fit residual RMS | Random median | Random p10 | Random <= correct |
|---|---:|---:|---:|---:|---:|
| 3214 | 0.9622141487 | 0.0266762182 | 0.0269703224 | 0.0265047845 | 219 / 1000 |
| 881 | 0.9678391537 | 0.0275836615 | 0.0272414129 | 0.0267062946 | 818 / 1000 |

Same-name DIF pairing is not consistently better than random permutation after translation fitting. The hypothesis that DIF records are directly in the same coordinate space as named weighted centroids is **not supported**. This does not disprove that DIF records are facial anchors; their coordinate space, transform, ordering, or other relationship remains unresolved. No DIF decoder semantics are authorized.

## Package-local material provenance

For the complete player 3214 sample, the parsed package MTL resolves mesh material candidates:
- `face_phong` → `Wrinkle_Face`, with `face.dds`, `face_normal.dds`, and `face_specular_roughness.dds`.
- `head_phong` → `Wrinkle`, with the same three face maps.
- `eyelash_mat` → `Constant`, with `model/character/face/common/face_eyelash.dds`.
- `eyeocclusion_lambert` → `Overlay`, with `eye_occlusion.dds`.

This is package-local material/texture reference evidence, not proof that every referenced external/common texture is included in each player package or that the game shader can be reproduced by a generic GLB material.

## Decision / gates

1. Keep original FACE DT CPK assets unchanged.
2. Keep FACE investigation independent of Body Global.
3. Do not treat section-4 numeric windows or DIF records as decoded geometry/anchors.
4. Do not export GLB yet. Hierarchy composition, DIF coordinate semantics, vertex/index interpretation, skinning behavior, and broader sample coverage remain open.
5. Expand strict complete samples and independently test hierarchy/transform composition while retaining raw source ranges and rejection reasons. Preserve the inverse-matrix finding as a narrow, testable hypothesis—not a universal decoder rule.

## Reproducibility

Run #53 uploaded:
- `keeyx-face-cpk-probe` — 68,322,797 bytes, ID `17345752513`.
- `keeyx-x360-structure-preflight` — 9,559 bytes, ID `17345851619`.

The workflow run URL above is the authoritative execution record. This phase does not claim an APK build, app integration, or GLB generation.
