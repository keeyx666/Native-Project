# PHASE326 — DT CPK FACE DIF vs Bone-Palette Weighted-Centroid Crosscheck

## Scope and safeguards

Read-only FACE-only comparison of the 29 paired face.xml / face_high_x360.model entries in the current keeyx-face-cpk-probe archive. The test asks whether the 33 DIF triplets correspond directly, in order, to the 33-entry face-mesh bone palette or to per-bone weighted geometry centroids.

- Body Global is excluded.
- Original nested CPK, XML, DIF, MODEL, MTL, and DDS bytes remain unchanged.
- Incomplete model streams are rejected; partial decompression output is not promoted.
- No semantic names are assigned to DIF components.
- No GLB is exported and no production decoder/runtime path is changed.

## Strict sample population

The archive contains 29 paired FACE DIF/model folders. The strict WESYS/MODEL v19 gate accepts two complete face_high_x360.model samples:

| Player | CPK | Decoded model bytes | Face vertices | Face palette entries |
|---|---|---:|---:|---:|
| 3214 | 068 | 188,848 | 1,374 | 33 |
| 881 | 094 | 188,848 | 1,374 | 33 |

The other 27 model streams remain incomplete or unsupported and are excluded from geometry correlation. The two accepted model payload hashes are:

- 3214: 7b15af4c06c7a4dd0bfe10a71adac5763978edc4f72a83a2a4a12b3f4e07e2a1
- 881: 7fda26bc86b63a8c88f515e7b2c56b35068582429eb8d8a3845bc3b76f427f79

Both paired DIF files pass the 960-byte FACE v5 check and the 33-record float32_be × 3 + zero-u32 layout.

## Candidate order correspondence

For both complete samples:

- The DIF contains 33 ordered triplets.
- Face mesh 0 has a 33-entry local-to-global bone group.
- The global bone IDs resolve to the same 33 ordered bone names in both models.
- All active face-mesh local influence indices are within the 33-entry group.
- The four skin weights per vertex are finite, non-negative, and sum to 1 within 1e-4.
- Every palette entry has positive accumulated influence weight and therefore a computable weighted centroid.

The ordered palette is recorded as a candidate crosswalk only. Equal record/group counts and stable order do not prove that DIF record i belongs to palette slot i.

## Geometry-centroid comparison

For each face-mesh palette slot, a weighted centroid was computed from the 1,374 face-mesh positions. Each vertex contributes its position multiplied by the sum of its active weights for that local palette slot. This is a derived geometric reference, not an assumed DIF decoder.

Direct same-slot RMS differences:

| Comparison | Player 3214 | Player 881 |
|---|---:|---:|
| DIF triplets vs weighted centroids | 0.961446 | 0.967327 |
| DIF triplets vs corresponding matrix fourth-column values | 0.962710 | 0.962265 |

The direct-space values do not support interpreting the DIF triplets as the face palette's weighted centroid positions or as a direct copy of the matrix fourth-column values.

## Cross-player delta comparison

The two complete samples have the same ordered palette, so per-slot changes were compared descriptively:

| DIF component index | Pearson vs centroid delta | Pearson vs matrix fourth-column delta |
|---:|---:|---:|
| 0 | -0.0849 | -0.3498 |
| 1 | 0.3400 | 0.1332 |
| 2 | -0.1189 | -0.2875 |
| Flattened 3-component set | 0.2948 | -0.1187 |

These low/inconsistent correlations do not establish a stable one-to-one relationship. There are only two complete paired models, and the 33 palette slots are not 33 independent player samples. The correlation values are descriptive checks, not statistical evidence for semantic mapping.

## Result

1. The 33-to-33 DIF-record / face-palette count match is confirmed in both complete samples.
2. The ordered palette names are identical across the two complete models.
3. DIF triplets do not directly match same-slot weighted centroids.
4. DIF triplet changes do not show a strong, consistent component-wise relationship to weighted-centroid or matrix-fourth-column changes in this two-sample comparison.
5. No record-to-bone, record-to-vertex, morph-target, facial-animation, or transform semantic is proven.

## Gate status

- DIF v5 container and 33-triplet layout: **PASS** (carried forward from PHASE285–286).
- Face mesh geometry / bone-group data: **PASS** for the two strict complete samples (PHASE311–313).
- 33-entry count and ordered palette crosswalk candidate: **CONFIRMED**.
- DIF-to-bone or DIF-to-geometry semantic mapping: **NOT PROVEN**.
- Production decoder use of DIF: **NOT AUTHORIZED**.
- GLB export: **BLOCKED** pending independently supported DIF semantics, matrix space/hierarchy, deformation validation, and final material/visual validation.
- Original source assets: **UNCHANGED**.
- PR #3: untouched and unmerged.

## Reproducibility

Added:
- tools/pes_model/dt_cpk_face_dif_bone_palette_centroid_crosscheck.py
- tools/pes_model/tests/test_dt_cpk_face_dif_bone_palette_centroid_crosscheck.py

The helper strictly checks the paired XML/DIF and MODEL v19 wrappers, array bounds, 33-entry face palette, 40-name table, position/weight/index attribute formats, active local influence bounds, and per-vertex weight sums before computing the comparison. Four synthetic regression tests cover wrapper acceptance/rejection, Pearson controls, and RMS controls.

Local probe result: 2 strictly paired samples accepted; 27 incomplete/unsupported samples rejected. The four synthetic regression tests passed in GitHub Actions workflow run #1 (run ID 50573598993): success. This verifies the helper's wrapper, correlation, and RMS unit tests; it does not increase the two-sample model population or prove DIF semantics.

## Next gate

Continue FACE-only work by seeking an independently complete FACE-high model source or an independent format consumer that can validate additional original samples. Do not strip, prepend, concatenate, pad, or reorder embedded WESYS prefixes without format-level proof. Once more strict complete pairs exist, repeat the pre-defined palette/centroid comparison on held-out samples; do not relax the wrapper gate to increase sample count.
