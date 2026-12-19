# PHASE277 — Arm CPU Bind-Pose Skinning Check

## Input
Decoded `arm.model` and `body.skl` from PES2018 CPK Inventory CI #44 artifact (run [50490796344](https://github.com/keeyx666/Native-Project/actions/runs/50490796344)).
- 1,142 positions.
- Four joint slots and four float32 weights per vertex.
- 16 named arm palette entries.
- 16-entry bone-group table: [0, 1, 2, 3, 4, 5, 14, 15, 12, 6, 11, 13, 7, 8, 9, 10].

## Test
For each nonzero influence on every vertex:
1. Resolve the joint reference to an arm palette entry (tested both direct palette indexing and through the bone-group table).
2. Resolve the palette bone name to its matching `body.skl` record.
3. Apply the skeleton transform and corresponding arm Section 0 inverse matrix to the source position.
4. Blend the transformed positions by the vertex weights.
5. Compare the resulting bind-pose position with the original decoded position.

The test uses the 3×4 affine matrix interpretation and homogeneous column-vector application, extended to 4×4 for multiplication.

## Results
| Interpretation | Max position error | Mean position error | 99th percentile |
|---|---:|---:|---:|
| Direct joint -> palette | 0.000023880 | 0.000001017 | 0.000006390 |
| Joint -> bone-group table -> palette | 0.000023880 | 0.000000991 | 0.000006487 |

Vertex weight sums: 0.9999806 to 1.0000001. All 1,142 output positions remained finite.

## Interpretation
Both tested resolutions preserve the bind-pose positions to a very small numerical tolerance. This supports the paired skeleton/Section 0 inverse matrices and the candidate affine transform convention for this arm asset.

This test does **not** distinguish the runtime meaning of the bone-group table: both tested paths produced similarly small errors because each selected palette entry was paired with its own corresponding inverse matrix. It does not prove animated deformation, group-slot semantics, face orientation, or correctness on other body parts.

## Next gate
Use an independent animation/mesh reference or decoded engine-format evidence to establish the precise joint/group lookup order. Then test a non-bind pose and compare deformation against a trusted reference. No Android renderer integration is approved by this phase.
