# PHASE312 — DT CPK FACE v19 Bone-Group and Active Influence Validation

## Scope

Read-only follow-up to PHASE311 for the same two strictly complete FACE-high v19 samples:

- CPK 068 / player 3214 — payload SHA-256 7b15af4c06c7a4dd0bfe10a71adac5763978edc4f72a83a2a4a12b3f4e07e2a1.
- CPK 094 / player 881 — payload SHA-256 7fda26bc86b63a8c88f515e7b2c56b35068582429eb8d8a3845bc3b76f427f79.

This phase follows the corrected section-4 owning-base rules established in PHASE311. It does not use Body Global, modify source assets, or export GLB.

## Bone-name and transform inventory

Both complete samples contain:

- 40 section-5 bone-name records; all names resolve to unique printable strings.
- 40 section-0 type-7 transform records; each declares one 48-byte matrix.
- All 40 matrices are in-bounds and contain finite float32 values.
- Every global bone ID used by the four mesh bone groups resolves to one of the 40 names.

This confirms structural name/group/matrix availability. It does not establish matrix space, inverse-bind semantics, hierarchy correctness, or animated deformation.

## Mesh bone-group mapping

Each section-4 mesh record's field 1 points to a one-entry bone-group pointer array, which resolves to a section-0 group record. The four group sizes and maximum active local influence indices are identical in both samples:

| Mesh | Material | Bone-group size | Max active local index | Active influence lanes |
|---:|---|---:|---:|---:|
| 0 | face_phong | 33 | 32 | 3,832 |
| 1 | eyelash_mat | 9 | 8 | 340 |
| 2 | eyeocclusion_lambert | 9 | 8 | 92 |
| 3 | head_phong | 10 | 9 | 1,019 |

All group entries are 16-bit global bone IDs and resolve within the 40-name table. The local influence indices are interpreted as zero-based positions in each mesh's group, consistent with the declared group sizes and all observed active lanes.

## Active influence and weight checks

For every vertex, the audit reads four byte-sized local bone indices and four big-endian float32 weights.

- Active lanes are those with weight greater than zero.
- Every active local index is less than that mesh's bone-group size.
- No active local index is out of range.
- All weights are finite and non-negative within the small float tolerance.
- Every vertex's four weights sum to 1.0 within 1e-4.

Weight-sum ranges across both samples:

| Mesh | Minimum sum | Maximum sum |
|---:|---:|---:|
| 0 | 0.9999998137 | 1.0000001192 |
| 1 | 0.9999998957 | 1.0000000298 |
| 2 | 0.9999998510 | 1.0000001192 |
| 3 | 0.9999997988 | 1.0000001192 |

The four mesh group orders, group sizes, active local-index maxima, and weight-sum ranges match between player 3214 and player 881.

## PHASE225 discrepancy review

PHASE225 previously reported 21 vertices each in the eyelash and eye-occlusion meshes with an active local index of 9 despite a 9-entry group. That specific anomaly is **not reproduced** by this strict reparse of the two complete v19 payloads:

- both 9-entry groups have maximum active local index 8;
- the raw index streams contain no value 9 in those two meshes;
- all active indices are within their group;
- all per-vertex weight sums pass the 1e-4 tolerance.

The earlier PHASE225 observation is therefore retained as a historical discrepancy requiring its original input/parser path for reproduction; it is not accepted as a current defect in these two payloads.

## Implementation and local validation

Added:

- tools/pes_model/dt_cpk_face_v19_skin_group_audit.py
- tools/pes_model/tests/test_dt_cpk_face_v19_skin_group_audit.py

The local audit scanned all 29 extracted face_high_x360.model entries: two strictly complete samples passed, and 27 incomplete/unsupported samples remained rejected. Four new unit tests pass for valid local-index mapping, out-of-range active indices, invalid weight sums, and negative weights.

## Gate decision

- Bone-name table: PROVEN for both complete samples.
- 40 finite transform records: PROVEN structurally; matrix semantics remain open.
- Mesh-to-bone-group pointers: PROVEN for both complete samples.
- Active local bone indices: IN RANGE for every active lane.
- Per-vertex weight sums: PASS within 1e-4.
- Inverse-bind matrices, hierarchy, coordinate spaces, and animated deformation: NOT YET PROVEN.
- Texture/material visual correctness: NOT YET PROVEN.
- GLB export: STILL BLOCKED pending matrix/deformation and final material/visual validation.
- Original assets: UNCHANGED.
- PR #3: untouched and unmerged.


## PHASE313 follow-up

PHASE313 additionally checks the 40 type-7 transform records per sample. Their 3x3 basis portions pass orthonormal/right-handed tolerances, but matrix-space and inverse-bind semantics, hierarchy, and animated deformation remain unproven.
