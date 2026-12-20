# PHASE314 — DT CPK FACE v19 Material / MTL / Texture Reference Crosswalk

## Scope

Read-only material-link validation for the two strictly complete FACE-high v19 samples (CPK 068/player 3214 and CPK 094/player 881). The audit follows the proven mesh-to-material pointers from PHASE311. No Body Global data was used. Original assets remain unchanged and no GLB was emitted.

## Strict MTL and XML decode

For both samples:

- face.mtl passes the 16-byte WESYS wrapper, compressed-size, decoded-size, and zlib EOF checks.
- face.xml passes the same strict wrapper checks.
- Decoded face.mtl SHA-256 is identical in both samples: 68aac8ef89bb66b248e3c7cd33128af3bde9e3dbd5c23a059b0d9f84ac65966f.
- face.xml declares model path ./face_high_*.model and material path ./face.mtl.
- All four section-6 material names exist exactly once in face.mtl.

The material definition order in face.mtl differs from the section-6 name table order, so the audit joins by exact material name rather than array position.

## Proven mesh/material/shader mapping

| Mesh | Section-6 material | MTL shader |
|---:|---|---|
| 0 | face_phong | Wrinkle_Face |
| 1 | eyelash_mat | Constant |
| 2 | eyeocclusion_lambert | Overlay |
| 3 | head_phong | Wrinkle |

This confirms the material-name and shader association for the four decoded mesh records in both complete samples.

## Texture references

- face_phong and head_phong reference local face.dds, face_normal.dds, and face_specular_roughness.dds.
- eyelash_mat references model/character/face/common/face_eyelash.dds, an external common asset path. That file is not included in the current 29-model probe archive, so its global availability is not determined here.
- eyeocclusion_lambert references local eye_occlusion.dds.

The PHASE310 texture-readiness report shows that the core face texture set is not complete for either fully decoded model:
- Player 3214: face.dds valid; face_specular_roughness.dds valid; face_normal.dds has a zlib error; eye_occlusion.dds has no aligned WESYS header.
- Player 881: face.dds valid; face_specular_roughness.dds valid; face_normal.dds is incomplete; eye_occlusion.dds is incomplete.

Thus the material names and sampler paths are proven, but the full texture payload set is not yet ready for a faithful rendered export.

## Implementation and local validation

Added:

- tools/pes_model/dt_cpk_face_v19_material_link_audit.py
- tools/pes_model/tests/test_dt_cpk_face_v19_material_link_audit.py

The audit strictly decodes face.mtl and face.xml, parses material/sampler declarations, matches all four section-6 material names, resolves the mesh material pointer mapping, and records local versus external texture paths. Three new regression tests pass for strict wrapper decode, sampler parsing, and duplicate-name rejection.

Local run:
- 2 strictly complete samples audited.
- 0 material/XML crosswalk failures.
- Both samples resolve all four mesh/material/shader links.

## Gate decision

- Mesh-to-material name mapping: PROVEN.
- MTL shader and sampler declarations: PROVEN.
- Local/external texture paths: PROVEN as references.
- Complete valid face texture payload set: NOT READY.
- External eyelash common texture: NOT PRESENT IN THIS PROBE ARCHIVE; global availability remains unknown.
- Final rendered material parity: OPEN.
- GLB export: STILL BLOCKED pending valid texture payloads and final render validation.
- Original assets: UNCHANGED.
- PR #3: untouched and unmerged.
