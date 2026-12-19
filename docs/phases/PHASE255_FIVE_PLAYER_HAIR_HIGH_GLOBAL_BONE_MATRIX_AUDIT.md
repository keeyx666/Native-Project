# PHASE255 — Five-Player Hair-High Global Bone Mapping and Matrix Audit

## Scope
Read-only audit of the five compact hair-high models (1080, 2137, 3214, 881, 922). The established geometry parser resolves each mesh's local palette through the section-0 bone-group list into the model's ordered global bone-name array. The 12-float matrix records are interpreted as row-major 3x4 affine transforms, with the 3x3 linear part at scalar offsets [0..2], [4..6], [8..10] and translation at [3,7,11]. This layout is consistent with the earlier X360 matrix record audit. No production code or source model was changed.

## Global bone mapping
All five models have the same ordered 11-bone name list:
1. sk_neck
2. sk_head
3. dsk_neckback
4. dsk_scm
5. skf_jaw
6. skf_brow_o_l
7. skf_brow_i_l
8. skf_brow_i_r
9. skf_brow_o_r
10. skf_cheek_s_l
11. skf_cheek_s_r

The two mesh palettes are identical across all five:
- Hair mesh local palette → global bone IDs: [4, 2, 1, 3, 10, 9, 7, 5, 8, 6, 0].
- Head mesh local palette → global bone IDs: [2, 0, 1, 3].

Every active local bone index resolves through its mesh palette to a valid global bone ID. Across each model:
- Hair mesh active influence lanes: 794.
- Head mesh active influence lanes: 581.
- Total active influence lanes: 1,375.
- Invalid active palette indices: 0.
- Weight-sum range: approximately 0.99991637–1.00000012.
- The global-bone usage histogram is identical across all five models: global IDs 0–10 have active lane counts [168, 179, 408, 152, 420, 14, 5, 5, 14, 5, 5] respectively.

## Matrix structure and comparison
All five models contain 11 matrix records matching the 11 named bones. Under the 3x4 interpretation:
- All matrix values are finite.
- Each 3x3 linear part passes the orthonormal-row and determinant +1 checks at 1e-4 tolerance.
- The first four matrices (sk_neck, sk_head, dsk_neckback, dsk_scm) are byte-decoded value-identical across all five players.
- The remaining seven facial matrices vary slightly by player. Maximum per-element differences relative to player 1080:
  - 2137: 0.00923501
  - 3214: 0.01346409
  - 881: 0.00825500
  - 922: 0.01283002

## Interpretation boundary
- Local-to-global palette resolution is now established for these five hair-high models.
- Influence indices are in range, and the global influence usage pattern matches across players.
- The shared first four matrices and small player-specific facial matrix differences are observed facts under the tested 3x4 interpretation.
- Parent hierarchy, matrix role (bind pose vs inverse bind vs engine-space transform), multiplication convention, and deformation behavior are not established by this phase.
- The matching global influence histogram does not prove that skin deformation is visually correct.
- No production decoder, app runtime, or GLB release integration is approved.

## Next validation
1. Locate or infer the hair-high parent hierarchy from independent structural evidence; do not assume name order is parent order.
2. Test matrix role and multiplication convention against a known bind-pose or reference render, preserving all candidate interpretations.
3. Produce an isolated diagnostic deformation/GLB only after hierarchy and matrix semantics have an independently checkable validation target.
4. Keep the face-high model matrix audit separate: its 40-bone skeleton is not interchangeable with this 11-bone hair-high skeleton.

## Gate status
- Five-player local palette → global bone mapping: PASS.
- Active influence palette bounds: PASS.
- 11 matrix records correspond one-to-one with ordered bone names: PASS.
- 3x4 affine linear-part rigidity checks: PASS.
- Parent hierarchy: UNRESOLVED.
- Bind/inverse-bind semantics: UNRESOLVED.
- Production integration / release GLB: NOT APPROVED.
