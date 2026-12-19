# KeeyX Phase 161 — Reference GLB Skinning Benchmark

## Input

User-supplied reference file: `MessiPSG2021ALV.glb`.

The file was inspected as a binary glTF 2.0 container and its JSON/BIN chunks and referenced accessors were read directly. This is a reference benchmark only; it is not a KeeyX release asset and has not been installed in the app.

## Structural results

- GLB magic/version: `glTF` / 2.0.
- One mesh, one primitive, one skin.
- 49 skin joints and 49 inverse-bind matrices.
- 50 nodes in the scene.
- 55,724 vertices.
- 144,570 indices (48,190 triangles).
- Vertex attributes include POSITION, NORMAL, TEXCOORD_0, JOINTS_0, WEIGHTS_0, and COLOR_0.
- JOINTS_0 uses unsigned-short VEC4; WEIGHTS_0 uses float VEC4.
- Two embedded PNG images and two textures.
- One material.
- Four animation clips: `Blink`, `MouthOpen`, `HeadTurn`, and `Dynamic`.

## Skin data checks

- Every JOINTS_0 index is in the range 0–39, within the 49-joint skin.
- All 55,724 WEIGHTS_0 rows sum to approximately 1.0 (observed min 0.9999998, max 1.0000001).
- The inverse-bind accessor is FLOAT MAT4 with exactly 49 entries.
- The skin joint names are unique.

## Important comparison to KeeyX v11

The reference GLB's 49 joint names have an exact **49/49 name-set match** with the 49 readable bone names recorded for the supplied KeeyX `face.skl`.

This is a strong and useful correspondence result, but the joint sequence is not the same as the token listing order. Therefore, names alone cannot be used to copy indices or inverse-bind matrices. The reference GLB's parent hierarchy, local transforms, coordinate basis, and bind pose still need to be compared against the parsed KeeyX SKL records before any direct mapping is approved.

## What this benchmark enables

The reference provides a concrete target schema for the KeeyX exporter and Filament viewer:
- skin joint array and inverse-bind accessor,
- per-vertex joint/weight attributes,
- UV and normal attributes,
- material and embedded texture structure,
- animation clip organization.

## Gate

**Reference GLB structure and skin payload: PASS.**  
**Exact face.skl bone-name set correspondence: PASS (49/49).**  
**KeeyX SKL transform equivalence / joint-index mapping / inverse-bind equivalence: NOT VERIFIED.**  
**FMDL-to-GLB conversion and player runtime integration: NOT YET APPROVED.**

Do not copy the reference's joint indices or inverse-bind matrices into KeeyX assets. The next controlled proof must construct them from KeeyX's own verified skeleton data, then compare a rendered skinned mesh against a known-good reference pose.
