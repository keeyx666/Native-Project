# PHASE271 — Vertex Vector and UV Sanity Checks

## Basis

PHASE270 established that the eight selected release models use a valid MODEL v19 Big Endian section/StructArray layout and that their geometry, face indices, mesh pointers, bone groups, and skinning weights pass structural validation.

The downloaded CI #41 artifact permitted direct inspection of the arm vertex streams. For `arm.model`, field type 2 decodes as finite XYZ positions; field type 3 decodes as unit-length normal vectors; field types 15 and 16 decode as unit-length tangent-space vectors; and field type 7 decodes as finite two-component UV values. Reading these streams as little-endian yields implausible/non-finite values, while big-endian gives coherent ranges and unit vector magnitudes.

## New checks

The probe additionally:
- Requires position/normal/tangent/bitangent vector fields (types 2, 3, 15, 16) to use the observed triple-float32 format.
- Rejects non-finite vector components.
- Checks normal/tangent/bitangent magnitudes within 0.002 of unit length.
- Checks observed UV type 7 / double-float32 data for finite values and records its min/max.
- Reports vector component bounds and magnitude ranges in `model-structarray-probe.json`.

## CI verification

CI CPK Inventory #42 completed successfully on main at commit `3be173fabbd73d7f4c7d621a14e200cc04a49256` (run [50490320133](https://github.com/keeyx666/Native-Project/actions/runs/50490320133)). Its uploaded artifact `pes2018-cpk-inventory` (artifact ID `17310955258`) contains the updated report. The report has top-level `validated: true`; all eight model entries are validated and include per-geometry `vector_stats` and `uv_stats`.

## Scope and remaining work

These results establish format/data-integrity checks only. They are not visual proof that the model is oriented, scaled, textured, or shaded correctly, and they do not establish Android renderer readiness.

The artifact's initial candidate extraction omitted DDS textures because the extraction allowlist covered models, skeletons, and material text only. Cross-checking the dt32 CPK directory inventory found the exact `common/character1/model/character/body/skin_nrm.dds` entry (215,974 bytes), alongside `skin_bsm_1.dds` through `skin_bsm_6.dds`, `skin_normal_detail.dds`, `skin_specular_roughness.dds`, `skin_sweat_mask.dds`, and `sweat_reflection.dds`. The `body.mtl` reference therefore resolves in the CPK inventory; it was not missing from the release archive. The extraction allowlist now includes these eleven body texture candidates. CI #43 successfully extracted all eleven; local inspection of their WESYS payloads confirmed valid DDS headers and these formats: six `skin_bsm` maps are 512×512 DXT1; `skin_nrm.dds` is 512×512 DXT5; `skin_normal_detail.dds` is 1024×512 DXT5; `skin_specular_roughness.dds` is 512×512 DXT1; `skin_sweat_mask.dds` is 512×256 DXT1; and `sweat_reflection.dds` is 384×64 DXT1. The decoder has now been extended to decode `.dds` payloads and report dimensions, mip count, FourCC, and decoded size in its manifest. CI #44 (run [50490796344](https://github.com/keeyx666/Native-Project/actions/runs/50490796344)) passed with this updated decoder; the artifact manifest confirms all eleven DDS files decoded and reports their header metadata. The decoded `body.mtl` currently declares only one sampler: `NormalMap` -> `skin_nrm.dds` with `srgb=0`; it does not explicitly bind the other ten DDS candidates in this material file. Their precise shader roles therefore remain unproven and must not be guessed. Mesh appearance, channel interpretation, UV alignment, and coordinate conventions remain unvalidated.
