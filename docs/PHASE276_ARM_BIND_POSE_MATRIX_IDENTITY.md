# PHASE276 — Arm Bind-Pose Matrix Identity Check

## Source
Decoded `arm.model` and `body.skl` from PES2018 CPK Inventory CI #44 artifact (run [50490796344](https://github.com/keeyx666/Native-Project/actions/runs/50490796344)).

## Decoded arm palette and group order
The arm model has 16 palette names and a 16-entry bone-group table:
`[0, 1, 2, 3, 4, 5, 14, 15, 12, 6, 11, 13, 7, 8, 9, 10]`.

The group table is not the identity sequence. Do not silently treat the group slot as the skeleton record index or assume it is the same index space as the palette-name table.

## Matrix identity test
For each of the 16 arm palette names:
1. Resolve the name to its unique `body.skl` record.
2. Read the skeleton record's 3×4 affine transform candidate and extend it to homogeneous 4×4 form.
3. Read the corresponding 3×4 matrix in the arm model's Section 0 matrix array and extend it to 4×4 form.
4. Test both multiplication orders against identity.

All 16 pairs produced exact identity at the printed float32 precision:
- `max_abs(body_skeleton_matrix × arm_model_matrix - I) = 0.0`
- `max_abs(arm_model_matrix × body_skeleton_matrix - I) = 0.0`

This is strong direct evidence that the Section 0 matrices are inverse transforms for the corresponding named skeleton records in the tested arm asset, under the decoded 3×4 row-major affine interpretation. The pairwise result independently supports the transform convention more strongly than orthonormality alone.

## What this proves / does not prove
Proves for this asset:
- The arm palette's 16 named bones resolve to 16 unique body skeleton records.
- Each corresponding arm Section 0 matrix is the numerical inverse of that skeleton record transform.
- The arm's Section 0 matrix order is aligned with the arm palette name order for these 16 entries.

Still to validate:
- Interpret the non-identity bone-group order in the actual vertex JOINTS stream. The group table values must be applied exactly as the engine expects.
- Confirm that per-vertex joint bytes index group slots and resolve through this group table, rather than directly indexing the palette.
- Run a CPU bind-pose skinning test over all 1,142 vertices using the verified mapping and compare output positions to the source positions within a defined tolerance.
- Check other body parts before generalizing beyond `arm.model`.

## Gate
No Android renderer integration yet. A full CPU bind-pose skinning test and group-slot semantics check are the next gate.
