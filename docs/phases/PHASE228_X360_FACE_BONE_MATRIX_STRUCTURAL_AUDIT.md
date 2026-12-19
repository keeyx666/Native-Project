# PHASE228 — X360 Face Bone Matrix Structural Audit

## Scope
Read-only matrix audit of:
- `3214/face_high_x360.model`
- `881/face_high_x360.model`

The audit reads the 40 section-0 matrix records in global section-5 bone-name order. It does not change production code.

## Structural findings
For both models:
- 40 bone names and 40 matrix records are present.
- Each matrix is stored as 12 big-endian float32 values, interpreted as a 3×4 affine transform for diagnostics.
- Every matrix contains finite values.
- The 3×3 linear portion is orthonormal within floating-point tolerance (maximum observed `|R·Rᵀ − I|` approximately `1.23e-7`).
- Every 3×3 determinant is approximately +1 (observed range approximately 0.99999988 to 1.00000011).
- No singular or near-singular rotation/linear component was observed.

These findings indicate rigid rotation-plus-translation transforms, not arbitrary scaled/sheared matrices.

## Cross-player comparison
The 40 matrices are not identical between players 3214 and 881. The maximum absolute element difference is approximately 0.239874. Therefore, a shared hard-coded face skeleton transform table must not be substituted for each player's model data.

## What this does not establish
The file contains bone names and per-bone matrices, but the inspected structure does not provide a verified parent-index hierarchy. The upstream reference parser also reads these as bone matrices and pairs them with names; it does not establish from this structure alone whether they are:
- global bind transforms,
- inverse-bind transforms,
- or another engine-space bone transform representation.

Consequently, the matrices must not yet be labelled inverse-bind matrices or used to generate a production skinned GLB without an independent bind-pose test.

## Gate status
- Matrix count/name pairing: PASS.
- Finite values and rigid-transform structure: PASS.
- Matrix invertibility at the 3×3 rotation level: PASS.
- Parent hierarchy: NOT ESTABLISHED.
- Transform semantic (bind vs inverse bind vs engine-space): NOT ESTABLISHED.
- Skin deformation and bind-pose reconstruction: NOT YET VALIDATED.

## Next validation
Use a trusted reference pose or matching PES skeleton data to establish matrix semantics and hierarchy. Then perform a bind-pose reconstruction and compare the resulting mesh against the source geometry before authorizing GLB export.
