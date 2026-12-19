# KeeyX Phase 186 — arm.fmdl / body.skl Exact Record Cross-Check

## Inputs

Inspected the uploaded Body Global Model v11 archive directly:

- `common/arm.fmdl`
- `common/body.skl`

## FMDL embedded bone table

- Embedded FMDL bone-name entries: **20**
- Unique names: **20**
- All 20 names have an exact match in `body.skl`.

The FMDL names are:
`dsk_upperarm_l`, `sk_upperarm_r`, `sk_forearm_r`, `sk_hand_r`, `sk_upperarm_l`, `sk_forearm_l`, `dsk_forearm_t_l`, `dsk_forearm_l`, `dsk_forearm_t_r`, `dsk_wrist_r`, `dsk_forearm_r`, `dsk_elbow_r`, `dsk_upperarm_skin_t_l`, `sk_hand_l`, `dsk_upperarm_r`, `dsk_upperarm_skin_r`, `dsk_upperarm_skin_l`, `dsk_wrist_l`, `dsk_elbow_l`, `dsk_upperarm_skin_t_r`.

## SKL record checks for the 20 names

- `body.skl` header: magic 12, 175 records, record size 56 bytes.
- Total SKL records: **175**
- Unique SKL names: **175**
- Duplicate SKL names: **0**
- Each of the 20 FMDL names resolves to exactly one SKL record.
- All 20 sampled 3×3 rotation blocks are finite and close to proper orthonormal rotations: maximum `R·Rᵀ - I` absolute error **1.27×10⁻⁷**; determinant range approximately **0.99999988–1.00000012**.
- Parent indices for these 20 records are within the decoded SKL record index domain. Fourteen use parent `-1`; six reference other SKL records.

## Interpretation

This closes an important structural part of the sample investigation: every embedded arm bone name maps unambiguously to one unique record in `body.skl`, and the sampled rotation blocks are numerically well-formed.

It does **not** yet prove that `body.skl` is the intended runtime companion, nor that the SKL parent field is the glTF render hierarchy. The FMDL embedded parent relationship, SKL parent semantics, and render hierarchy must remain distinct until validated. A valid rotation matrix is not proof of the correct coordinate basis or bind transform.

## Remaining gates for this sample

1. Re-run and preserve a per-mesh active-influence report for `arm.fmdl`, including every nonzero local skin slot and its resolved FMDL bone index/name.
2. Establish authoritative runtime pairing evidence for `arm.fmdl + body.skl`.
3. Determine model-space to glTF node-local transform conversion and mesh coordinate basis.
4. Generate inverse-bind matrices only after the preceding transform semantics are established.
5. Verify rest-pose vertex parity and at least one known articulated pose.

## Decision and project impact

`arm.fmdl + body.skl` remains a **strong investigation candidate**, not an approved export pair. No GLB was generated. No model was assigned to Master League. No runtime asset, APK, or `.Xsave` was modified.
