# PHASE330 — DT CPK FACE DIF Named-Anchor vs Weighted-Centroid Diagnostic

## Scope

Read-only diagnostic using the candidate facial-anchor names from PHASE328, the mesh-0 bone group from PHASE329, and the two strictly complete FACE-high MODEL v19 samples.

The question is deliberately narrow: do the DIF vectors behave like same-name per-bone weighted geometry centroids, possibly after one common translation?

- FACE-only; Body Global excluded.
- Only the 30 explicitly named skf anchors are compared. The two eye anchors have no matching section-5 skf bone, and slot 17 remains unresolved.
- Source CPK, XML, DIF, MODEL, MTL, and DDS bytes remain unchanged.
- No coordinate conversion, matrix interpretation, production decoder, or GLB export is authorized.

## Method

For each complete model:

1. Resolve mesh-0's 33-entry local bone group to section-5 global names.
2. Decode mesh-0 position, four-lane weight, and local bone-index streams using the already validated FACE v19 layout.
3. Compute one weighted centroid for each palette entry from the 1,374 mesh-0 vertices.
4. Pair the 30 DIF records whose candidate names are explicit in the community facial-anchor list and present in the mesh-0 palette.
5. Compare the DIF vector with the weighted centroid for the same name.
6. Fit one translation offset to the 30 pairs, then compare its residual with 1,000 deterministic random permutations of the centroid assignment (seed 1234).

The translation fit is a diagnostic only. It does not establish a coordinate system or a semantic mapping.

## Results

### Direct same-name comparison

| Player | Named pairs | Direct RMS |
|---|---:|---:|
| 3214 | 30 | 0.962214 |
| 881 | 30 | 0.967839 |

Direct-space values differ substantially because the model geometry is in a different apparent origin/range from the compact DIF triplets. This alone does not prove or disprove a transform relationship.

### Translation-only fit

| Player | Fitted centroid-minus-DIF offset | Residual RMS |
|---|---|---:|
| 3214 | (-0.003476, 1.658741, 0.154915) | 0.026676 |
| 881 | (-0.002268, 1.667601, 0.164191) | 0.027584 |

A common translation reduces the residual, but this fit uses the same 30 points to estimate its offset. It is not an independent proof that the named anchors correspond to those centroids.

### Random-permutation control

| Player | Correct-name residual | Random median | Random p10 | Random minimum | Random permutations at or below correct |
|---|---:|---:|---:|---:|---:|
| 3214 | 0.026676 | 0.026970 | 0.026505 | 0.025947 | 219 / 1,000 |
| 881 | 0.027584 | 0.027241 | 0.026706 | 0.025968 | 818 / 1,000 |

The correct-name assignment is not consistently better than random assignments. For player 881 it is worse than the random median. Therefore the translation-only residual cannot be used as evidence of a same-name centroid mapping.

### Additional correlation checks

Within-sample spatial correlations between the 30 DIF vectors and same-name centroids are weak and inconsistent:

| Player | X | Y | Z |
|---|---:|---:|---:|
| 3214 | -0.0742 | 0.3029 | -0.0910 |
| 881 | -0.2319 | -0.0575 | -0.0344 |

Cross-player per-name delta correlations are also weak/inconsistent: X = -0.3765, Y = 0.3519, Z = -0.0767. Only two complete models are available, so these are descriptive diagnostics, not statistical proof.

## Decision

- Same-name weighted-centroid interpretation: **NOT SUPPORTED**.
- Translation-only fit as proof of name correspondence: **REJECTED**; random permutations fit similarly.
- Facial-anchor interpretation from PHASE327–329: **REMAINS SUPPORTED** by independent fixed offsets and the name-set crosswalk.
- The result does not disprove that DIF records are facial anchor/bone-position data; a true anchor point need not equal a mesh's weighted vertex centroid.
- DIF coordinate space, parent transform, and exact record-to-name order remain unresolved.

## Gate status

- 2/2 complete FACE samples processed.
- 30 explicit named DIF-to-centroid pairs evaluated per sample.
- Mesh position/weight/index fields revalidated before centroid calculation.
- Random permutation control: 1,000 iterations per sample, deterministic seed 1234.
- Production DIF decoder use: **NOT AUTHORIZED**.
- GLB export: **BLOCKED** pending independent coordinate-space, transform, deformation, and final material/visual validation.
- Original source assets: **UNCHANGED**.
- PR #3: untouched and unmerged.

## Reproducibility

Added:
- tools/pes_model/dt_cpk_face_dif_named_anchor_centroid_diagnostic.py
- tools/pes_model/tests/test_dt_cpk_face_dif_named_anchor_centroid_diagnostic.py
- .github/workflows/face-dif-named-anchor-centroid-tests.yml

The read-only local analysis of the archived probe accepted the two complete FACE-high samples and rejected the 27 incomplete/unsupported model pairs. The three synthetic regression tests passed in GitHub Actions workflow run #1 (run ID 50574349932): **success**. The unit tests validate the translation-fit, Pearson, and deterministic permutation-control helpers; they do not constitute a runtime geometry/deformation test.

## Next gate

Do not use weighted centroids as the DIF decoder. Continue with a coordinate-space investigation that preserves the candidate facial-anchor identity but independently proves how its positions relate to the FACE rig's transforms. Keep the unknown slot 17 and all unverified records opaque.
