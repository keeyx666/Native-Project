# Phase 202 — Body v11 Material Family Census

## Scope and method
A read-only census was run over the extracted `New.Body.Global.Model.v11.zip` archive at `/tmp/bodyv11`. The parser reads FMDL section descriptors and the material-related segment-0 blocks:
- Block 4: material instance records.
- Block 6: texture filename/directory records.
- Block 7: texture-role assignments.
- Block 8: shader and technique string pairs.
- Block 12: string table.

Each material instance is counted once. Families are grouped by the exact FMDL shader string and technique string. Texture slot counts are counts of assignments, not unique textures. This is a package census, not a full-game census.

## Validation totals
- FMDL files discovered: 127 (the archive's full FMDL inventory from prior package audit).
- Material instances decoded in this pass: 78.
- Unique shader + technique families: 18.
- FMDL material parse errors: 0.
- Material instance strings and texture assignment indices were bounds-checked during parsing.

## Highest-count families

| FMDL shader | Technique | Instances | Files | Texture roles |
|---|---|---:|---:|---|
| `pes_3ddf_basic_color` | `pes3DDF_Blin` | 22 | 21 | Base_Tex_SRGB, NormalMap_Tex_NRM, SpecularMap_Tex_LIN |
| `pes_3ddf_skin_occ` | `pes3DDF_Skin_Occ` | 14 | 14 | NormalMap_Tex_NRM, SpecularMap_Tex_LIN, Translucent_Tex_LIN |
| `fox_3dfw_glass` | `fox3DFW_Glass_LNM` | 7 | 7 | Base_Tex_LIN, NormalMap_Tex_NRM, GlassReflection_Tex_SRGB |
| `pes_3ddf_basic_color` | `pes3DDF_Blin_LNM` | 7 | 7 | Base_Tex_SRGB, NormalMap_Tex_NRM, SpecularMap_Tex_LIN |
| `pes_3ddf_basic_color_nrmuv` | `pes3DDF_Blin_NrmUV` | 6 | 6 | Base_Tex_SRGB, NormalMap_Tex_NRM, SpecularMap_Tex_LIN |
| `pes_3ddf_pants_nb` | `pes3DDF_Pants_NB_NC` | 4 | 4 | NormalMap_Tex_NRM, Pattern_Tex_LIN, Number_Tex_LIN |
| `pes_3ddf_uniform` | `pes3DDF_Uniform` | 4 | 4 | NormalMap_Tex_NRM, SpecularMap_Tex_LIN, Pattern_Tex_LIN |
| `pes_3ddf_eye` | `pes3DDF_Eye` | 2 | 2 | Base_Tex_SRGB, NormalMap_Tex_NRM, SpecularMap_Tex_LIN, Translucent_Tex_LIN, ViewReflection_Tex_LIN, LensHeight_Tex_LIN, Base_Tex2_SRGB, CubeMap_Tex_LIN, NormalMap2_Tex_NRM |

The remaining 10 families each contain one or two instances. They include skin, eye occlusion, collar adjustment, translucent oral material, hair/eyelash-related and other accessory/material variants. Exact shader/technique strings are retained in the generated census output; no suffix-based family merging was performed.

## Notable texture-slot findings

### Skin limb family
Fourteen `pes_3ddf_skin_occ / pes3DDF_Skin_Occ` instances split into two repeated slot sets:
- arm: `arm_nrm.tga`, `arm_srm.tga`, `arm_trm.tga` (7 assignments each).
- thigh: `thigh_nrm.tga`, `thigh_srm.tga`, `thigh_trm.tga` (7 assignments each).

The FMDL instances do not declare a Base slot in this family. The source reference report describes engine/runtime base texture binding for limbs. KeeyX must not silently invent a base texture binding from the absence of a slot.

### Accessory Blin family
The 22-instance `pes3DDF_Blin` family includes 13 accessory instances referencing:
- `accessory_bsm.tga`
- `accessory_nrm.tga`
- `accessory_srm.tga`

This provides an exact match to three of the supplied Body v11 texture stems. The single translucent accessory variant separately adds `Translucent_Tex_LIN` and should remain its own family.

### Socks and pants
- Socks (4 instances): `socks_nrm.tga`, `dummy_srm.tga`, `uni_pattern.dds`.
- Pants (4 instances): `pants_normal.tga`, `uni_pattern.dds`, `dummy.tga` for `Number_Tex_LIN`.

The dummy assignments are placeholders/defaults, not real texture evidence. The external PES 2021 report describes runtime kit atlas/SRM/marking bindings and texture arrays; this archive's FMDL slot list alone does not provide those runtime resources.

### Eye family
Two `pes3DDF_Eye` instances expose nine roles. `ViewReflection_Tex_LIN` is present in the FMDL but the external PES 2021 shader report says it is not an active shader slot in the inspected build. Keep it as an FMDL declaration, but do not bind it into a Filament shader without evidence.

## Interpretation
1. The most useful first controlled prototype family is the 14-instance skin-limb family, because its shader/technique and three declared data maps are consistent across the arm and thigh variants, and the external reference documents the family.
2. However, its Base/albedo map is absent from FMDL material slots and must be traced to a confirmed package/runtime binding before the prototype can be considered complete.
3. The accessory Blin family has exact Body v11 texture stem matches and is another good isolated test candidate, but it is an accessory, not a complete player-skin material.
4. Uniform materials are more complex: pattern arrays, multiple UV sets, kit runtime textures and per-part parameters must be accounted for. Do not approximate them with a simple cloth material.
5. Glass, translucent oral, hair/face and eye materials remain separate families.

## Limitations
- This pass does not decode per-mesh UV channel counts or prove which UV set each shader consumes.
- It does not decode material parameter payloads into a runtime Filament parameter block.
- It does not establish complete texture availability for all referenced files.
- It does not create or modify a GLB, Filament material, Android source, APK or `.Xsave`.

## Next gate
Trace the skin-limb Base binding and verify the UV channel layout for the accessory and skin meshes. Only then build a controlled material prototype with known textures and a reference image.
