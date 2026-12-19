# PHASE227 — X360 Face Bone Palette Resolution

## Scope
Read-only follow-up on the two real-player X360 face models:
- `3214/face_high_x360.model`
- `881/face_high_x360.model`

No production decoder, model asset, or runtime code was changed.

## Reference parser semantics
The upstream PES Model Blender `ModelFile.py` source documents and implements the intended relationship:
1. Section 0 entry type 1 stores a bone group as a list of 16-bit bone IDs.
2. Each ID is an index into the model's global bone list.
3. A mesh record points to one of these bone groups.
4. Vertex bone-index bytes are local indices into that mesh's bone group.
5. The parser resolves each vertex influence as `mesh.boneGroup.bones[vertex.boneMappingIndex]`.

This is stronger evidence than a range check alone and provides the correct palette resolution model for these samples.

## Verified results
Both target files have the same 40 global bone names and four mesh palettes.

| Mesh/material | Vertices | Palette size | Active influence lanes | Local-index errors |
|---|---:|---:|---:|---:|
| face_phong | 1,374 | 33 | 3,832 | 0 |
| eyelash_mat | 134 | 9 | 340 | 0 |
| eyeocclusion_lambert | 40 | 9 | 92 | 0 |
| head_phong | 630 | 10 | 1,019 | 0 |

For every active lane (weight > 1e-8):
- The vertex index is within the corresponding mesh palette.
- The palette entry resolves to a valid global bone ID (0–39).
- Per-vertex weight sums range from approximately 0.99999980 to 1.00000012.

The 9-entry eyelash and eye-occlusion palettes are:
`[25,24,17,16,18,15,23,22,2]`

The head palette is:
`[9,3,4,7,1,2,8,0,5,6]`

The face palette is:
`[25,9,24,27,26,35,34,37,12,36,32,17,16,31,30,18,29,28,15,21,38,23,20,22,14,19,10,13,11,2,39,1,33]`

Global skeleton indices correspond to the 40 bone names stored in section 5; both samples have identical ordering.

## Conclusion
The earlier apparent active index-9 issue was a diagnostic serialization bug, not a source-model problem. This phase confirms the complete two-stage index resolution for all active vertex influences in both target files:
`vertex local index → mesh bone palette → global skeleton bone ID`.

This validates index mapping and weight normalization, but does not validate the transform convention, parent hierarchy, bind pose, inverse-bind matrices, or animated deformation. Those remain required before claiming a correct skinned GLB or runtime-ready face.

## Next gate
Build a controlled bind-pose test using the resolved global bone IDs and verify matrix layout/handedness/coordinate conversion against a known reference. Keep UV/material/texture validation separate. Do not alter production parsing or claim final GLB readiness based on this phase alone.
