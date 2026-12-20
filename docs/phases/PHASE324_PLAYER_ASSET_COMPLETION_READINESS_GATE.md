# PHASE324 — Player Asset Completion Readiness Gate

## Purpose
Consolidate verified player-component coverage and identify the remaining evidence gates before calling any player model complete. This phase does not assemble, alter, or export a new player model.

## Source separation
- FACE work remains on the DT CPK source path. The Body v11 package is not used as a FACE reference or to infer FACE geometry, textures, hierarchy, or decoder behavior.
- The Body v11 FMDL/SKL/FTEX findings below describe that package's own body, limb, clothing, and accessory source assets only.
- All source assets remain read-only. No Body Global data is copied into FACE assets.

## Existing component export inventory

The repository's Phase 155 summary records 33 GLB assets in `app/src/main/assets/players/fmdl_static_components/`, including the earlier 13-component static library and later additions. The exported components cover:
- face-related geometry: facial, eye, eye_new, mouth, neck, highneck;
- limbs: arm variants, left/right hands;
- lower-body/clothing: thigh variants, pants layers, socks variants, spats, tights;
- upper clothing: inner and outer shirt.

Phase 155 reports 19 new exports, 26,777 vertices, and 47,658 triangles. These are geometry-only exports with successful GLB round-trip checks. The combined reference assembly report contains 21 geometry primitives, 16,640 vertices, and 29,220 triangles.

**Critical limit:** the repository explicitly labels these assets as static references. The reference assembly is not a complete player: verified torso/core body, boots/feet, all part transforms, skinning, materials, textures, and animation are not included. Do not register it as a finished player.

## Rig and skinning evidence already established for Body v11

From PHASE178–179:
- 127 FMDLs parsed; 178 skinned meshes; 141,310 skinned vertices.
- 126 FMDLs contain active weighted influences.
- All active bone names resolve to at least one supplied SKL candidate.
- 109 FMDLs have one name-set candidate; 17 remain ambiguous.
- Name coverage does not by itself prove intended runtime skeleton pairing or parent hierarchy.

For the controlled `arm.fmdl + body.skl` sample, PHASE186 established exact name correspondence for 20/20 embedded bone names and unique SKL name matches. It did not establish final hierarchy semantics, coordinate conversion, inverse-bind matrices, or articulated deformation parity.

## Texture and material evidence already established for Body v11

From PHASE190, 17 FTEX containers and 152/152 mip payloads passed structural/decompression validation. Pixel decoding and appearance validation remain separate gates.

From PHASE194, 127 FMDLs parsed with 156 material instances and 504 texture-slot references. Only eight unique referenced stems match supplied FTEX basenames exactly. The unmatched references may be supplied by other runtime packages; no substitutions are authorized.

From PHASE203, UV0/UV1 layouts were inventoried. Limb Skin_Occ meshes use UV0; several face, neck, uniform, pants, socks, eye, and NrmUV families retain UV1. The limb base-texture binding remains unresolved and must not be guessed.

## Player completion blockers

| Gate | Current status | Required proof |
|---|---|---|
| FACE DT CPK decode | BLOCKED | Resolve embedded prefix and obtain complete valid texture payload decode |
| Complete body/core mesh coverage | OPEN | Identify and verify required torso/body source components |
| Part-to-skeleton pairing | PARTIAL | Resolve all active influences and 17 ambiguous candidates with package/runtime evidence |
| Skeleton hierarchy | OPEN | Establish parent semantics and acyclic render hierarchy |
| Bind transforms / inverse binds | OPEN | Prove matrix convention, coordinate basis, and rest-pose parity |
| Clothing and footwear | PARTIAL | Existing static shirt/pants/socks/tights/spats; missing/uncertain boot/foot and runtime kit bindings |
| Texture pixel decode | PARTIAL | Validate BC1/BC3/BC7 image output and channel/color-space conventions |
| Material reconstruction | OPEN | Preserve shader family, all declared texture roles, UV sets, and runtime overrides |
| Complete player assembly | BLOCKED | Verify component transforms, skinning, materials, textures, and rest pose together |
| Animation deformation | BLOCKED | Validate at least one articulated pose against a trusted PES reference |

## Execution order

1. Continue the FACE DT CPK evidence path without using Body v11 as a FACE benchmark.
2. Close the Body v11 skeleton pairing and transform semantics using the existing FMDL/SKL source evidence.
3. Identify the missing torso/core and footwear components from the correct package sources.
4. Complete texture pixel decoding and per-material texture/runtime binding.
5. Assemble one controlled full player only after the preceding gates pass.
6. Validate rest pose, articulated deformation, material appearance, and GLB structure before any Android integration.
7. Expand to the remaining player assets only after the first complete player passes.

## Safety and integration boundary
- No source CPK/FMDL/SKL/FTEX asset was modified.
- No new GLB was exported in this phase.
- No app runtime, player registry, APK, or `.Xsave` was modified.
- The 33 existing GLBs remain static geometry references, not a finished player.
- No claim of successful CI or device rendering is made by this documentation phase.

## Decision
**Player completion remains in progress.** The existing work provides a substantial static component library and broad structural skinning/material inventories, but a fully skinned, textured, animated player is not yet proven. The next technical gate is the controlled skeleton/transform proof, while FACE DT CPK continues independently.
