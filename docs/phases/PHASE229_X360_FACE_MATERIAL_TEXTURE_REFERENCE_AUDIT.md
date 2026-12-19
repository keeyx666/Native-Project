# PHASE229 — X360 Face Material and Texture Reference Audit

## Scope
Read-only audit of the extracted 3214 and 881 face packages. No production asset or decoder was changed.

## Confirmed material references (3214)
The WESYS-wrapped `face.mtl` was zlib-decoded and its XML material set inspected. It defines four face materials:

| Material | Shader | Texture references | Render states |
|---|---|---|---|
| face_phong | Wrinkle_Face | `./face.dds`, `./face_normal.dds`, `./face_specular_roughness.dds` | Opaque; depth test/write on |
| head_phong | Wrinkle | Same three face textures | Opaque; depth test/write on |
| eyelash_mat | Constant | Shared `model/character/face/common/face_eyelash.dds` | Alpha blend/test on; two-sided; depth write off |
| eyeocclusion_lambert | Overlay | `./eye_occlusion.dds` | Alpha blend/test on; depth write off; depth bias 0.005 |

The separate `hair.mtl` references `hair_col.dds` and `hair_spe.dds` for `hairTubeShader`, and also references the face textures for `head_phong`.

## Texture container checks (3214)
The following wrapped texture payloads successfully decompressed to DDS data and were recognized by Pillow:
- `face.dds`: 512×512 RGBA.
- `face_specular_roughness.dds`: 512×512 RGBA.
- `hair_col.dds`: 512×256 RGBA.
- `hair_spe.dds`: 256×128 RGBA.

Two files did not pass the same zlib-wrapper path:
- `face_normal.dds`: decompression failed with a zlib distance/stream error.
- `eye_occlusion.dds`: decompression failed with an incorrect zlib header.

These failures do not prove the assets are unusable or corrupt. They indicate that the simple 16-byte WESYS+zlib assumption is not valid for those two files and their container variants require separate inspection. The common eyelash texture is referenced externally and was not present in this per-player folder.

## face.xml note
The WESYS-wrapped `face.xml` decodes to XML with a face model declaration pointing at `face_high_*.model` and `face.mtl`, followed by a `<dif>` block containing a FACE marker and binary payload. Its semantics are not established in this phase; it is not treated as a skeleton hierarchy or bind-pose source.

## Gate status
- Material-to-texture paths and render-state flags: CONFIRMED for the decoded material XML.
- Four texture payloads: DDS decode/recognition PASS.
- Normal and eye-occlusion texture payloads: wrapper/decompression unresolved.
- External eyelash texture: referenced but not locally verified.
- Skeleton hierarchy, bind semantics, and deformed visual match: NOT ESTABLISHED.

## Next gate
Inspect the two nonstandard texture wrappers independently, locate/verify the shared eyelash texture, then build a texture/material preview. Keep skeleton hierarchy and bind-pose validation as separate gates; this phase does not authorize GLB export.
