# Phase 200 — Body v11 FMDL Material Family Grouping

## Scope
Read-only grouping of every FMDL material instance in the supplied `New.Body.Global.Model.v11.zip` archive. Group keys are the exact embedded shader and technique strings. Slot names are reported exactly as stored in FMDL. This is an inventory only: it does not infer shader math, channel packing, blend state, tangent basis, or Filament material parameters.

## Input and validation
- Archive: `New.Body.Global.Model.v11.zip`
- FMDL files found in archive: 127
- FMDL files parsed for material references: 127
- Material instances: 156
- Parse failures: 0
- Distinct (shader, technique) keys: 24, including one instance with both strings empty
- Each material instance's texture slot labels were collected from FMDL assignment references.

## Material families

| Shader | Technique | Instances | Files | Slot labels and counts |
|---|---|---:|---:|---|
| `pes_3ddf_sleeve` | `pes3DDF_Sleeve_NC` | 25 | 25 | Pattern_Tex_LIN 25; BadgeL_Tex_LIN 25; BadgeR_Tex_LIN 25; NormalMap_Tex_NRM 10; SpecularMap_Tex_LIN 4 |
| `pes_3ddf_basic_color` | `pes3DDF_Blin` | 22 | 21 | Base_Tex_SRGB 22; NormalMap_Tex_NRM 22; SpecularMap_Tex_LIN 22 |
| `pes_3ddf_pants_nb` | `pes3DDF_Pants_NB_NC` | 20 | 20 | NormalMap_Tex_NRM 20; Pattern_Tex_LIN 20; Number_Tex_LIN 20 |
| `pes_3ddf_skin_occ` | `pes3DDF_Skin_Occ` | 14 | 14 | NormalMap_Tex_NRM 14; SpecularMap_Tex_LIN 14; Translucent_Tex_LIN 14 |
| `pes_3ddf_uniform` | `pes3DDF_Uniform` | 14 | 14 | NormalMap_Tex_NRM 14; SpecularMap_Tex_LIN 14; Pattern_Tex_LIN 10; Base_Tex_SRGB 10; DetailMaterial_Tex_LIN 4; DetailNormal_Tex_NRM 4 |
| `pes_3ddf_shirt_nb` | `pes3DDF_Shirt_NB_NC` | 10 | 10 | Pattern_Tex_LIN 10; NormalMap_Tex_NRM 4 |
| `pes_3ddf_sleeve_inner` | `pes3DDF_SleeveInner_NrmUV_NC` | 8 | 8 | Base_Tex_SRGB 8; NormalMap_Tex_NRM 8; SpecularMap_Tex_LIN 8 |
| `fox_3dfw_glass` | `fox3DFW_Glass_LNM` | 7 | 7 | Base_Tex_LIN 7; NormalMap_Tex_NRM 7; GlassReflection_Tex_SRGB 7 |
| `pes_3ddf_basic_color` | `pes3DDF_Blin_LNM` | 7 | 7 | Base_Tex_SRGB 7; NormalMap_Tex_NRM 7; SpecularMap_Tex_LIN 7 |
| `pes_3ddf_basic_color_nrmuv` | `pes3DDF_Blin_NrmUV` | 6 | 6 | Base_Tex_SRGB 6; NormalMap_Tex_NRM 6; SpecularMap_Tex_LIN 6 |
| `pes_3ddf_collar` | `pes3DDF_Collar` | 4 | 4 | Base_Tex_SRGB 4; NormalMap_Tex_NRM 4; SpecularMap_Tex_LIN 4; DetailMaterial_Tex_LIN 4; DetailNormal_Tex_NRM 4 |
| `pes_3ddf_shirt_nb` | `pes3DDF_Shirt_NB` | 4 | 4 | Base_Tex_SRGB 4; NormalMap_Tex_NRM 4; SpecularMap_Tex_LIN 4; DetailMaterial_Tex_LIN 4; DetailNormal_Tex_NRM 4 |
| `fox_3ddc_basic` | `fox3DDC_Blin` | 2 | 2 | Base_Tex_SRGB 2; NormalMap_Tex_NRM 2; SpecularMap_Tex_LIN 2 |
| `fox_3ddf_basic_nrmuv` | `fox3DDF_Blin_LNM` | 2 | 2 | Base_Tex_SRGB 2; NormalMap_Tex_NRM 2; SpecularMap_Tex_LIN 2 |
| `pes_3ddf_eye` | `pes3DDF_Eye` | 2 | 2 | Base_Tex_SRGB 2; NormalMap_Tex_NRM 2; SpecularMap_Tex_LIN 2; Translucent_Tex_LIN 2; ViewReflection_Tex_LIN 2; LensHeight_Tex_LIN 2; Base_Tex2_SRGB 2; CubeMap_Tex_LIN 2; NormalMap2_Tex_NRM 2 |
| `(empty)` | `(empty)` | 1 | 1 | No texture slots |
| `fox_3ddc_basic` | `fox3DDC_Blin_LNM` | 1 | 1 | Base_Tex_SRGB 1; NormalMap_Tex_NRM 1; SpecularMap_Tex_LIN 1 |
| `fox_3ddf_translucent` | `fox3DDF_Blin_Translucent_LNM` | 1 | 1 | Base_Tex_SRGB 1; NormalMap_Tex_NRM 1; SpecularMap_Tex_LIN 1; Translucent_Tex_LIN 1 |
| `pes_3ddc_adjust` | `pes3DDC_Adjust` | 1 | 1 | Base_Tex_SRGB 1; NormalMap_Tex_NRM 1; SpecularMap_Tex_LIN 1 |
| `pes_3ddf_basic_color_translucent` | `pes3DDF_Blin_Translucent_NC` | 1 | 1 | Base_Tex_SRGB 1; NormalMap_Tex_NRM 1; SpecularMap_Tex_LIN 1; Translucent_Tex_LIN 1 |
| `pes_3ddf_skin` | `pes3DDF_Skin` | 1 | 1 | Base_Tex_SRGB 1; NormalMap_Tex_NRM 1; SpecularMap_Tex_LIN 1 |
| `pes_3ddf_skin_montage` | `pes3DDF_Skin_Montage_LNM` | 1 | 1 | Base_Tex_SRGB 1; NormalMap_Tex_NRM 1; SpecularMap_Tex_LIN 1; Translucent_Tex_LIN 1 |
| `pes_3dfw_constant_color_ndr` | `pes3DFW_Constant_Color_NDR` | 1 | 1 | Base_Tex_LIN 1 |
| `pes_3dfw_eyeocclusion` | `pes3DFW_EyeOcclusion` | 1 | 1 | Base_Tex_SRGB 1 |

## Findings
1. The largest recurring families are sleeve (25 instances), basic color (22), pants (20), skin occlusion (14), and uniform (14).
2. Slot labels provide useful semantic hints (for example, `Base_Tex_SRGB`, `NormalMap_Tex_NRM`, and `SpecularMap_Tex_LIN`), but labels alone do not prove channel layout, color-space handling, normal convention, alpha meaning, or the actual shader equations.
3. Family names with `NC`, `LNM`, `NrmUV`, or `Translucent` remain opaque identifiers until verified against the corresponding shader implementation or a trusted render.
4. Some families expose additional slots (badge, pattern, number, detail, glass reflection, eye/cubemap). These should be retained as distinct inputs during any future material implementation; they must not be silently dropped.
5. Phase 194's 76 unique referenced texture stems and eight exact supplied-FTEX basename matches remain a separate texture-file cross-reference. This grouping does not resolve the unmatched stems or identify which material instances consume each supplied FTEX semantically.

## Next evidence gate
- Find a trustworthy PES shader/material definition or reference renderer for the exact shader/technique identifiers above.
- Cross-reference per-instance slot labels and texture paths against that source.
- Decode representative texture channels and compare with a known-good rendered sample.
- Only then implement a matching Filament material family and validate it with controlled render tests.

## Explicit non-claims
No shader source was found in the KeeyX repository during Phase 199. This phase does not claim that any texture suffix or slot name proves channel packing, and it does not create or modify runtime materials, player models, GLB files, or saves.
