# PHASE226 — Correction: Per-Geometry Skin Streams and Bone-Index Mapping

## Why this correction is required
The initial PHASE225 diagnostic JSON writer accidentally reused the final geometry's skin-index and weight arrays when serializing every geometry row. That made the reported index 9 appear in the two 9-entry eyelash/eye-occlusion groups. The source model data was not at fault; the diagnostic report assembly was.

The diagnostic output has now been regenerated using the skin arrays stored with each individual geometry record.

## Corrected per-geometry results (3214 and 881)
Both target files produce the same per-geometry skin layout:

| Geometry | Vertices | Bone group size | Active local indices | Result |
|---|---:|---:|---|---|
| Face | 1,374 | 33 | 0–32 | In range |
| Eyelash | 134 | 9 | 0–8 | In range |
| Eye occlusion | 40 | 9 | 0–8 | In range |
| Head | 630 | 10 | 0–9 | In range |

All skin stream row counts now match their own geometry vertex counts. The previous report's 21 active index-9 entries in the eyelash and eye-occlusion meshes were false positives caused by the diagnostic serializer bug.

## Current conclusion
The local bone-index range check passes for all four target geometry records when using the correct per-geometry streams. This supports the expected zero-based, mesh-local palette interpretation for these two target face files.

It does not validate the actual global bone mapping/deformation, matrix convention, bind pose, or inverse-bind transforms. Those remain separate validation gates.

## Geometry preview quality note
The XY wireframe preview shows a recognisable front projection of the head, eye surfaces, and rear/head-related geometry. The earlier 3D preview image is not useful (its axes/layout obscured the geometry) and should not be used as visual evidence. A corrected 3D renderer and textured preview are still required.

## Next gate
1. Retain the corrected per-geometry skin stream serialization as a regression check.
2. Resolve each local palette index through its mesh's bone group into the global skeleton.
3. Validate bone matrices and hierarchy in a controlled bind-pose/deformation test.
4. Confirm UVs, DDS textures, MTL material references, normals, and triangle winding in a real 3D viewer.
5. Do not promote to production decoder or claim GLB readiness until visual validation passes.
