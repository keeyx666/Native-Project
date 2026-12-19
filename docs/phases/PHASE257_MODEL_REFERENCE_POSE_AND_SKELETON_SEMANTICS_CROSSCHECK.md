# PHASE257 — External MODEL Format Reference Cross-Check for Hair Skeleton Semantics

## Scope
This phase compares the decoded X360 hair-high structure with the public `the4chancup/pes-model-blender` MODEL format notes. The external notes describe PES16–17 mesh models. They are used as a format reference, not as proof that every undocumented PES18 Xbox 360 detail is identical. The local five-player findings remain the primary evidence for the KeeyX assets.

Reference:
- `https://github.com/the4chancup/pes-model-blender/blob/master/format.txt`

Relevant statements in the external format notes:
- A MODEL file refers to bone names defined elsewhere; the animation skeleton definition is not stored as a complete hierarchy in the MODEL.
- MODEL section 0 stores each referenced bone's 3x4 transformation matrix and the mesh bone groups.
- The matrix records are indexed by bone ID; section 5 supplies bone names using the same ID scheme; bone groups refer to those IDs.
- The notes describe these matrices as the transformation matrix a bone had when posing the model and call them equivalent to the reference-orientation information stored in PES18+ SKL files.
- The notes distinguish bone matrix records from bone groups: groups are lists of uint16 global bone IDs.

## Cross-check against KeeyX hair-high sample
The five compact hair-high models (1080, 2137, 3214, 881, 922) have:
- 11 section-0 bone matrix records;
- 11 section-5 bone names in the same index order;
- mesh bone groups containing global bone IDs;
- per-mesh local bone indices resolved through those group lists.

This matches the broad section-0 / section-5 / bone-group relationship described in the public reference notes. It independently supports the current interpretation that the 11 matrices are per-bone reference-pose transforms, rather than arbitrary mesh-local data.

## Important refinement to previous gate language
The earlier question "bind pose or inverse bind?" was too narrow. The public notes call the matrices reference-orientation transforms and compare them to SKL reference-orientation data. That is useful evidence for their intended role, but it does not alone establish the exact matrix convention required for a GLB skin:
- whether stored values are local-to-parent or model/global reference transforms;
- whether a downstream converter must invert them;
- row/column vector and multiplication convention;
- the parent-index hierarchy for these exact 11 named hair bones;
- coordinate-system conversion and handedness.

Therefore, do not relabel them as inverse-bind matrices, and do not directly feed them into GLB inverseBindMatrices without deriving and validating the required transforms.

## Hierarchy conclusion
The external format notes say the skeleton definition is defined elsewhere / presumed hardcoded in the PES executable. They do not provide the parent links for the exact 11 hair-high bone names in this sample. The five X360 model files likewise have not exposed a verified parent-index table in the fields parsed so far.

Thus:
- reference-pose matrix role: SUPPORTED by external format documentation, with PES16–17 applicability caveat;
- exact local/global matrix convention: UNRESOLVED;
- exact 11-bone parent hierarchy: UNRESOLVED;
- GLB inverse-bind construction: BLOCKED pending convention and hierarchy validation.

## Next validation
1. Look for a matching PES18+ SKL or engine skeleton record for the exact 11 bone names, not a merely similar face skeleton.
2. Compare matrix values and ordering against that independent skeleton source.
3. Derive global bind transforms from verified parent links and compare candidate inverse-bind matrices against a known bind-pose mesh.
4. Keep geometry-only previews separate from skinned GLB until these checks pass.

## Gate status
- Local palette/global bone ID mapping: PASS (PHASE255).
- External reference-pose interpretation: SUPPORTED, format-family caveat applies.
- Exact hierarchy and matrix convention: OPEN.
- Skinned GLB export: NOT RELEASE-APPROVED.
- Production decoder/runtime changes: NOT APPROVED.
