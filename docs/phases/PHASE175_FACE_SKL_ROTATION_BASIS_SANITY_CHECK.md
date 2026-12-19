# KeeyX Phase 175 — Face SKL Full Rotation-Basis Sanity Check

## Scope

Inspected all 49 records in the Body v11 `face.skl` file. The file header declares 49 records of 56 bytes; all 49 names are unique and decode successfully. The SKL record matrix was interpreted as row-major 3x4, with translation in slots 3, 7, and 11, as established by the independent parser-format audit.

## Position identity crosscheck

The 49 SKL bone names were checked against the independent PES reference position table in `the4chancup/pes-fmdl-blender/pes-fmdl/PesSkeletonData.py`. All 49 names are present in that reference table.

Representative translations agree at float precision:
- `sk_chest`: SKL (0, 1.262773156, 0.013793258), reference (0, 1.262773991, 0.013793640).
- `sk_neck`: SKL (0, 1.532054901, 0.033468589), reference (0, 1.532055020, 0.033468328).
- `sk_head`: SKL (0, 1.640059948, 0.054332241), reference (0, 1.640058041, 0.054330550).
- `skf_jaw`, `skf_glabella`, `skf_eye_l`, `skf_eye_r`, and `skf_nose`: differences are at or below the precision represented in the reference table for these entries.

The position table validates bone origins, not the full orientation convention.

## Rotation block sanity checks

For each of the 49 records, the upper-left 3x3 block was tested as a rotation matrix:
- All values are finite.
- All 49 matrices are approximately orthonormal; maximum Frobenius norm of (R R^T - I) is (1.57 	imes 10^{-6}).
- Determinants range from approximately 0.9999990 to 1.0000006.
- No record failed the (10^{-4}) orthonormality tolerance.

This strongly supports that the 3x3 block contains proper rotation matrices (within float precision), rather than arbitrary scale/shear matrices. It does not alone determine whether the matrices are row-vector or column-vector transforms, or whether they are stored as model-space or another bind-space convention.

## Important limitation

A matrix can be a valid rotation and still be composed in the wrong direction or coordinate basis. This check does not establish:
- whether the 3x3 block should be transposed for the target math convention;
- how to convert the SKL matrix into a glTF node's parent-local transform;
- how to construct glTF inverse-bind matrices;
- whether the reference GLB's joint transforms match the same bind pose;
- whether animated skin deformation matches PES.

## Next validation gate

Use multiple bones with non-collinear orientations to compare both (R) and (R^T) against a known reference pose, then test a controlled single-joint rotation and compare transformed vertex positions. Only after this should the glTF node and inverse-bind pipeline be implemented.

## Integration status

No GLB was generated. No model was assigned to Master League. No APK or `.Xsave` data was modified.
