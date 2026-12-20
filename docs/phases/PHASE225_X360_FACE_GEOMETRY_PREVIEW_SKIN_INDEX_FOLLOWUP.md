# PHASE225 — X360 Face Geometry Preview and Skin Index Follow-up

## Scope
A geometry-only XY projection was generated from target face model 3214 using the read-only big-endian parser. The same structural parse was run for 881. This is a diagnostic preview, not a textured render, GLB export, or production decoder change.

## Verified geometry
For both 3214 and 881:
- 2,178 vertices across four geometry records.
- 3,998 triangles.
- Four mesh/material assignments: `face_phong`, `eyelash_mat`, `eyeocclusion_lambert`, and `head_phong`.
- The largest geometry (1,374 vertices / 2,690 triangles) projects to a recognisable front-facing head surface.
- Separate geometry records correspond to eyelash and eye-occlusion surfaces, plus a larger rear/head-related surface.
- UV data is present for all four geometry records.

The local diagnostic image is a wireframe XY projection only. It shows topology and rough component placement, not shading, texture correctness, normals, depth, or anatomical accuracy.

## Important new skin-index finding
A stricter follow-up check found an unresolved discrepancy:
- In the 9-entry eyelash and eye-occlusion bone groups, some active vertex influence lanes use index 9.
- There are 21 affected vertices in each of those two geometry records.
- These are not zero-weight padding lanes; the corresponding weights are active.
- The 33-entry face group and 10-entry head group did not show this condition.

Therefore it is not yet safe to conclude that all vertex bone indices are valid when interpreted as zero-based local indices into each mesh's bone group. Possible explanations include a different index base, a special group encoding, or a parser interpretation detail. This needs resolution before skinning/export.

## UV and winding observations
- The face, eyelash, and head UVs occupy plausible normalized ranges.
- The eye-occlusion UV record includes negative U values, so its UV convention/transform needs checking rather than silently clamping or normalizing.
- Signed projected triangle areas have mixed signs on the face and head surfaces. The XY projection is not sufficient to decide global front-face winding because the model is 3D and triangles may be oriented differently by surface region. Do not flip all triangles based only on this projection.

## Next gate
1. Decode and compare the exact 9-entry bone-group payloads with the active bone-index lanes for both 3214 and 881.
2. Determine whether vertex indices are group-local, global skeleton indices, or remapped through an additional table.
3. Check normals/tangents and triangle winding in 3D space.
4. Verify UV transforms and material texture bindings against the associated DDS/MTL/XML files.
5. Only after those gates, perform a textured visual preview and a controlled skin-deformation test.

## Safety of conclusions
The face topology is now inspectable and structurally coherent. Skin index semantics, UV convention for eye occlusion, texture assignment, bind pose, and deformation remain open. No GLB has been generated and no production parser/decoder has been modified.


## PHASE312 strict v19 re-audit note

The earlier 21-vertex active-index-9 discrepancy for the two 9-entry groups was not reproduced by the strict complete-payload re-audit in PHASE312. In both complete FACE-high v19 samples, the eyelash and eye-occlusion groups each have 9 entries and their active local indices range only from 0 through 8. Their weight sums also pass the 1e-4 check. Retain the original observation as a historical discrepancy pending reproduction from its original parser/input path; do not treat it as a confirmed defect in the two PHASE312 samples.
