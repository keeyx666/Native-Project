# PHASE206 — BODY V11 MATERIAL SLOT ↔ UV CHANNEL EVIDENCE MATRIX

Date: 2026-12-19
Branch: main
Scope: cross-reference FMDL material texture-role declarations with mesh UV channel availability. This is a structural evidence matrix, not a recovered shader binary or proof of runtime sampler indices.

## Source evidence

- Local Body v11 FMDL material census: 78 material instances, 0 parse errors.
- Local mesh/UV census: 79 mesh records, 0 parse errors.
- FMDL mesh records reference a material instance and a mesh-format assignment. The mesh-format assignment resolves vertex datum types, including UV0–UV3.
- Reference implementation: the4chancup/pes-fmdl-blender FmdlFile.py. It parses material instances separately from mesh vertex formats and records UV channel presence per mesh. This confirms that material texture role names and mesh UV availability are distinct data structures; it does not expose shader sampler-to-UV binding.
- Supporting reference: pes-modding/fmdl-tools/fmdl_skel.py documents UV datum IDs 0x8–0xB as UV0–UV3.

## Structural evidence matrix

| Material family | Instances / mesh records | Declared texture roles | UV channels present | What can be concluded |
|---|---:|---|---|---|
| pes3DDF_Skin_Occ | 14 / 14 | NormalMap_Tex_NRM, SpecularMap_Tex_LIN, Translucent_Tex_LIN | UV0 only | All declared skin-limb maps have one available coordinate set in these meshes. Base role is absent from these FMDL instances. |
| pes3DDF_Skin_Montage_LNM | 2 / 2 | Base_Tex_SRGB plus normal/specular/translucent roles | UV0 + UV1 | Both coordinate sets must be preserved; sampler selection is not encoded as a simple role-to-UV mapping in the FMDL record. |
| pes3DDF_Skin | 1 / 1 | Base_Tex_SRGB plus normal/specular roles | UV0 + UV1 | Both sets exist. Do not assume they are interchangeable because their aggregate ranges happen to overlap. |
| pes3DDF_Uniform | 4 / 4 | Base, normal, specular, stain, stain mask, markings, pattern-related roles | UV0 + UV1 | Two coordinate sets are present; exact per-role sampler selection requires shader parameter/source evidence. |
| pes3DDF_Pants_NB_NC | 4 / 4 | Base, normal, specular, stain/mask and pattern-related roles | UV0 + UV1 | Two coordinate sets are present; exact sampler selection unresolved. |
| pes3DDF_Blin_NrmUV | 6 / 6 | Base_Tex_SRGB, NormalMap_Tex_NRM, SpecularMap_Tex_LIN | UV0 + UV1 | The family name and channel availability are not sufficient to assign each role to a specific UV set. |
| pes3DDF_Eye | 2 / 2 | Eye-specific multi-slot material declaration | UV0 + UV1 | Preserve both sets; exact eye sampler mapping requires shader evidence. |
| pes3DDF_Blin | 22 / 22 | Base_Tex_SRGB, NormalMap_Tex_NRM, SpecularMap_Tex_LIN | UV0 on 21 meshes; UV0+UV1 on 1 | Per-mesh channel presence must be respected; do not impose a single family-wide UV count. |

## Important distinction

A material instance contains named texture-role assignments. A mesh contains a vertex-format assignment that determines which UV channels are present. Neither structure alone states which UV channel a particular shader sampler reads.

Therefore this audit does **not** claim:
- Base always samples UV0;
- normal maps always sample UV1;
- all UV1 channels are lightmap/normal-map UVs;
- shader family names fully determine sampler behavior;
- Skin_Occ Base is supplied by one of the nearby texture filenames.

## Implementation rules

1. Retain UV channel identity and per-mesh availability.
2. Retain named material texture roles independently from UV channel data.
3. Resolve sampler-to-UV mapping only from the matching shader source, shader reflection/metadata, or validated runtime capture for this game revision.
4. If shader evidence is unavailable, keep sampler mapping configurable and explicitly unresolved; do not silently default every slot to UV0.
5. Keep Skin_Occ Base as a separate unresolved runtime binding input.
6. Do not change FMDL source assets, model geometry, GLB, Android code, APK, or .Xsave as part of this evidence pass.

## Next gate

Obtain a matching shader source/metadata or runtime capture that exposes sampler-to-UV assignments for the Body v11 shader families. Validate at least Skin_Occ, Skin_Montage, Uniform, Pants_NB_NC, Blin_NrmUV, and Eye before writing renderer material code.
