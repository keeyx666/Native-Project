# PHASE203 — BODY V11 UV MESH CENSUS & SKIN BASE BINDING GATE

Date: 2026-12-19
Branch: main
Scope: read-only audit of supplied Body v11 FMDL assets. No runtime, APK, GLB, or save changes.

## Result

- 127 FMDL files were inventoried in the preceding archive pass.
- This mesh/format pass decoded 79 mesh records across the FMDL files that expose mesh records.
- 0 parser errors in this pass.
- Vertex datum IDs were interpreted using the PES FMDL reference implementation: UV0=8, UV1=9, UV2=10, UV3=11. The mesh format assignment resolves each mesh to the vertex datum list; this is not inferred from texture names.

## UV distribution by shader/technique

| Shader / technique | Meshes | UV layout |
|---|---:|---|
| pes_3ddf_skin_occ / pes3DDF_Skin_Occ | 14 | UV0 only |
| pes_3ddf_skin_montage / pes3DDF_Skin_Montage_LNM | 2 | UV0 + UV1 |
| pes_3ddf_skin / pes3DDF_Skin | 1 | UV0 + UV1 |
| pes_3ddf_uniform / pes3DDF_Uniform | 4 | UV0 + UV1 |
| pes_3ddf_pants_nb / pes3DDF_Pants_NB_NC | 4 | UV0 + UV1 |
| pes_3ddf_basic_color_nrmuv / pes3DDF_Blin_NrmUV | 6 | UV0 + UV1 |
| pes_3ddf_eye / pes3DDF_Eye | 2 | UV0 + UV1 |
| pes_3ddf_basic_color / pes3DDF_Blin | 21 | UV0 only; 1 mesh has UV0 + UV1 |
| Other shader/technique families | 25 | UV0 only |

Note: totals are mesh records, not unique files or material instances.

## Skin-specific findings

### Limb skin (Skin_Occ)
- arm.fmdl and arm_cap.fmdl: arm_mat; slots are NormalMap_Tex_NRM=arm_nrm.tga, SpecularMap_Tex_LIN=arm_srm.tga, Translucent_Tex_LIN=arm_trm.tga; UV0 only.
- arm_glove.fmdl and arm_glove_cap.fmdl use arm_mat.001 with the same three declared texture roles; UV0 only.
- arm_half.fmdl has the same three roles; UV0 only.
- hand_l.fmdl and hand_r.fmdl use the same arm normal/specular/translucent roles; UV0 only.
- Seven thigh mesh files use thigh_nrm.tga, thigh_srm.tga, thigh_trm.tga; UV0 only.
- In these Skin_Occ material instances, the FMDL declares no Base_Tex_SRGB slot. This is a direct observation from the FMDL material records.

### Face / neck
- facial.fmdl has two skin montage mesh records, each with UV0 + UV1. The material declares Base_Tex_SRGB=dummy_black_bsm.tga plus default/dummy normal, specular, and translucent textures. These are placeholder references in the supplied FMDL, not proof of final live face texture.
- neck.fmdl uses pes3DDF_Skin, UV0 + UV1, and declares Base_Tex_SRGB=zero.dds plus dummy normal/specular textures.

## Base texture binding status

**Unresolved — do not hardcode a limb base texture yet.**

The supplied arm Skin_Occ FMDL instances contain no Base texture role. Earlier external shader research describes a live MaterialModifier2 path that can override the base texture for limb skin, including arm/thigh-specific names. That is external runtime evidence, not a binding proven by this Body v11 package itself.

The current package evidence does not establish:
- which exact base texture is bound to each arm/hand mesh at runtime;
- which of the thigh_1_bsm through thigh_6_bsm variants is selected for each thigh mesh;
- whether the live MaterialModifier2 mapping is identical for this Body v11 asset revision.

The archive's available manifest/material records do not expose a definitive per-mesh runtime binding table. A filename match alone is insufficient to establish the mapping.

## Implementation constraints

1. Preserve UV0 and UV1 independently in the eventual vertex pipeline. Do not collapse UV1 into UV0.
2. Skin_Occ limb meshes currently need only UV0 as encoded in their FMDL vertex formats.
3. Face montage, neck skin, uniform, pants, socks, eye, and NrmUV material families include UV1 and must retain it.
4. Keep Base texture resolution data-driven until the actual runtime override/binding source is verified.
5. Do not treat dummy_black_bsm, zero.dds, or texture suffixes as final semantic truth.
6. No shader/material implementation, model assembly, GLB export, or Android integration is authorized by this audit.

## Next verification gate

Obtain and inspect the exact runtime MaterialModifier2 / character texture binding source for this Body v11 revision, then map each arm/hand/thigh material instance to its actual Base texture. Separately validate UV1 value ranges and channel usage for face, neck, uniforms, pants, socks, eyes, and NrmUV meshes before shader implementation.

## Evidence and method

- Local source: supplied New.Body.Global.Model.v11.zip extraction and FMDL block records.
- Parser: custom read-only FMDL block parser; 79 mesh records, zero parse errors.
- Format semantics cross-check: the4chancup/pes-fmdl-blender FmdlFile.py, including FmdlVertexDatumType and parseMeshFormatAssignments/parseMeshes. The reference enumerates UV0=8, UV1=9, UV2=10, UV3=11 and resolves a mesh format assignment into vertex fields.
- External shader observations are treated as hypotheses for runtime investigation, not as package-local proof.

No project runtime files, .Xsave files, or APK outputs were changed.
