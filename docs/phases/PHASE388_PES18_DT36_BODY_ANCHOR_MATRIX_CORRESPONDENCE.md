# PHASE388 — PES18 DT36 Body-Anchor Matrix Correspondence Against the Exact Release body.skl

Date: 2026-12-25  
Repository: keeyx666/Native-Project  
Source audit branch: `KeeyX-PES-New` (selectively integrated into `KeeyX-Claude`)  
Source release: leeyx-body-v11

## Objective

Extend PHASE386's name-only body.skl crosswalk with a bounded numerical comparison of the shared body anchors present in dt36 face/appearance MODEL v19 files. This tests whether a matching bone name also carries a MODEL 3x4 matrix numerically close to the inverse same-name transform stored in the exact PES18 dt32 body.skl.

The analysis reuses the existing compare_inverse_skl_payloads helper from cpk_model_asset_census.py; it does not invent a second matrix inversion routine or relax any structural parser gate.

## Evidence and method

Exact sources remain the same as PHASE386:

- dt36_x36.cpk: 1,720,875,070 bytes; SHA-256 182b30bb61f809f7ba70878afb45dbde122b8b177bf4d92b4ccee172bceac347.
- dt32_x36.cpk: 267,567,962 bytes; SHA-256 4e073f19b0e4faaa34cb87f1dfe5f135b89ba122fb926b5f63383ba7c2f3897b.
- Exact common/character1/model/character/body/body.skl: 76 unique records, acyclic parent graph, finite 12-float transform payloads.

The structural census now retains MODEL 3x4 matrix records only for the following shared body anchors:

sk_chest, sk_head, sk_neck, dsk_clavicle_l, dsk_clavicle_r, dsk_neckback, dsk_scm.

For each same-name anchor, the existing helper compares the MODEL matrix payload with the inverse of the same-name row-major 3x4 payload in body.skl. It reports maximum absolute component difference and cumulative tolerance counts at 1e-5, 1e-4, and 1e-3.

This is a numeric correspondence hypothesis only. The helper's row-major affine inverse convention has not thereby been proven to be the renderer's runtime transform convention.

## CI result

GitHub Actions run 51710948227 completed SUCCESS on commit 53ab77f73e379e290f74b95db59a4b457fbeae09 on 25 December 2026. The workflow regenerated the pinned dt36 directory, prefix, MODEL v19 structural and body.skl reports, then completed the matrix crosswalk.

Artifact: pes18-dt36-nested-cpk-directory-inventory  
Artifact ID: 17818699856  
Artifact SHA-256: 7506b67a8a0601bec84d569eaa4f3efa931abf3643da3f97b6cd580b5c164e41

## Aggregate result

| Measure | Result |
|---|---:|
| Geometry-validated MODEL files with matrix comparisons | 5,009 |
| Same-name body-anchor matrix comparisons | 23,391 |
| Exact numeric equality | 0 |
| Maximum absolute difference at 1e-5 | 20,051 / 23,391 |
| Maximum absolute difference at 1e-4 | 23,391 / 23,391 |
| Maximum absolute difference at 1e-3 | 23,391 / 23,391 |
| Largest component difference | 0.000022637 (dsk_neckback) |

The absence of bit-exact equality is expected for floating-point payloads and is why tolerance bands are reported separately. Every compared anchor falls within 1e-4, but the result does not prove a common runtime transform space.

## Per-anchor breakdown

| Bone | Comparisons | Max absolute difference | Within 1e-5 | Within 1e-4 |
|---|---:|---:|---:|---:|
| dsk_clavicle_l | 1,681 | 0.000000645 | 1,681 | 1,681 |
| dsk_clavicle_r | 1,681 | 0.000000681 | 1,681 | 1,681 |
| dsk_neckback | 3,340 | 0.000022637 | 0 | 3,340 |
| dsk_scm | 3,340 | 0.000000416 | 3,340 | 3,340 |
| sk_chest | 3,340 | 0.000000417 | 3,340 | 3,340 |
| sk_head | 5,009 | 0.000001343 | 5,009 | 5,009 |
| sk_neck | 5,000 | 0.000000442 | 5,000 | 5,000 |

The dsk_neckback outlier is systematic: after retaining and comparing full-precision MODEL binary32 values, all 3,340 comparisons have the same component-difference vector. Exactly two components exceed 1e-5 in every row: row_2_col_1 (maximum 2.2637001e-5) and row_3_col_2 (maximum 2.2636998e-5). This is not a random set of large mismatches, and the two exact MODEL samples independently show binary32 zeros at those positions. The full-precision batch result is documented in PHASE389.

All remaining 20,051 comparisons are within 1e-5; all 23,391 are within 1e-4. The largest non-neckback component difference is approximately 1.342674e-6 on sk_head. The exact raw comparison result did not broaden tolerances.

## Interpretation

The matrix evidence is materially stronger than name overlap alone:

- The shared head, neck, chest, sternocleidomastoid and clavicle anchors have same-name MODEL matrices numerically close to the inverse same-name transforms in the exact PES18 body.skl.
- This supports a same-release body-transform correspondence hypothesis for those shared anchors.
- It does not fill the 31 missing skf_* facial names or the missing dsk_hair helper from PHASE386.
- It does not establish the parent/render hierarchy; PHASE386 still reports zero models with every body.skl parent ancestor included in the individual model palette.
- It does not prove whether the MODEL matrices are local, global, inverse-bind, or another engine-space transform.
- It does not validate joint-index interpretation, helper-bone runtime behavior, face animation track mapping, interpolation, or non-bind-pose deformation.

The dsk_neckback systematic difference must not be fixed by altering source values or broadening tolerances. Preserve the raw source. PHASE389 records the raw float32 payloads and the successful full-batch component audit.

## Gate status

animation_tracks_mapped, posed_deformation_validated, all_model_transform_spaces_verified, and production_asset_approved remain false. No GLB is exported, no player identity is assigned, and no Android renderer, roster, PESDB mapping, or .Xsave is modified by this phase.

## Integration note — KeeyX-Claude, 25 December 2026

This phase record is selectively mirrored from `KeeyX-PES-New`; its sources are the pinned direct PES18 Release CPK assets identified in the phase. The phase report and source-run artifact IDs are retained as provenance, not claimed as new target-branch results. Only the dedicated CI workflow runs on `KeeyX-Claude` can establish a fresh reproduction here. No source archive, extracted user game image, split archive, third-party patch, or unverified payload has been imported by this integration. The evidence remains diagnostic/read-only: it does not authorize production GLB/APK, player registry, roster, or career-save changes.
