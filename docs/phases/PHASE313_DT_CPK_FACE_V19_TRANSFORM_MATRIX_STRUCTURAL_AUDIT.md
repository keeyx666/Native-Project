# PHASE313 — DT CPK FACE v19 Transform-Matrix Structural Audit

## Scope

Read-only continuation of PHASE312 on the same two strictly complete FACE-high v19 payloads (CPK 068/player 3214 and CPK 094/player 881). No Body Global data was used. Original CPK/model assets remain unchanged. No GLB was emitted.

## Matrix inventory

Each sample contains 40 section-0 type-7 records. Every record declares one 48-byte block of twelve big-endian float32 values. All 40 blocks are in-bounds and finite.

The 3x3 basis portion was checked using row lengths, pairwise row dot products, and determinant. Both samples pass a 1e-4 tolerance:

| Metric | Player 3214 | Player 881 |
|---|---:|---:|
| Maximum row-length deviation from 1 | 6.13e-8 | 6.40e-8 |
| Maximum absolute row dot product | 8.78e-8 | 8.78e-8 |
| Determinant minimum | 0.9999998774 | 0.9999998774 |
| Determinant maximum | 1.0000001126 | 1.0000001280 |
| Matrices passing the basis check | 40/40 | 40/40 |

This is consistent with an orthonormal, right-handed 3x3 basis embedded in a 3x4 record. The fourth components are retained as raw row-fourth values; their exact coordinate convention is not assigned here.

## Cross-player comparison

The ordered 40 matrix records were compared by exact float32 byte representation:

- 9 records are byte-identical.
- 31 records differ.
- Both models still have the same 40 ordered bone names and the same four mesh bone-group orders.

This shows that the matrix records are not one shared static block across these two player samples. It does not establish whether the differences represent player-specific pose, rig adjustments, or another transform-space convention.

## Interpretation boundary

The matrix audit establishes finite 3x4 records with a highly regular orthonormal basis. It does **not** prove:

- whether these are bind, inverse-bind, local, or model-space matrices;
- the parent hierarchy or bone evaluation order;
- whether the fourth components are translation in the target runtime's convention;
- whether matrix multiplication is row-vector or column-vector based;
- whether the model deforms correctly under animation.

No matrix inversion or hierarchy reconstruction is promoted to production code in this phase.

## Implementation and local validation

Updated:

- tools/pes_model/dt_cpk_face_v19_skin_group_audit.py
- tools/pes_model/tests/test_dt_cpk_face_v19_transform_matrix_audit.py

The audit checks all 40 matrix records, basis orthonormality, determinant sign/range, and exact cross-sample matrix hashes. Three new unit tests pass for identity, scaled, and reflected basis cases. The combined local regression run for PHASE311–313 checks is 12/12 passing.

## Gate decision

- 40 finite matrix records per complete sample: PROVEN.
- Orthonormal proper-rotation basis: PASS for 40/40 in both samples.
- Exact cross-player matrix identity: 9 identical / 31 different.
- Matrix-space convention and inverse-bind semantics: OPEN.
- Parent hierarchy and animated deformation: OPEN.
- Final texture/material visual validation: OPEN.
- GLB export: STILL BLOCKED.
- Original assets: UNCHANGED.
- PR #3: untouched and unmerged.


## PHASE314 follow-up

PHASE314 confirms the four mesh/material/shader links and the MTL sampler paths. The core texture payload set remains incomplete, so rendered visual parity and GLB export remain blocked.
