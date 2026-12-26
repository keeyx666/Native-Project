# PHASE410 — PES2018 st029 stadium + pitch diagnostic assembly

Date: 2026-12-26  
Repository: `keeyx666/Native-Project`  
Branch: `KeeyX-Final`  
Source Release: `leeyx-body-v11`  
Audit run: [GitHub Actions #51905003240](https://github.com/keeyx666/Native-Project/actions/runs/51905003240)

## Result

A static diagnostic GLB was exported from the decoded Xbox 360 PES2018 `dt30_x36.cpk` sources and validated as glTF 2.0.

- Output: `dt30-stadium-static-glb/stadium-st029-assembly-diagnostic.glb`
- SHA-256: `087988729d7c6daebb824a3e0cc18999d3f5cae2e0709ea6fd02700a33720a99`
- Bytes: 5,683,540
- Source MODEL count: 11 (10 stadium structural components + 1 st029 pitch MODEL)
- Geometry / mesh count: 127 / 127
- Vertices: 126,519
- Triangles: 107,002
- MTL material records: 24; mesh material assignments: 127
- Embedded DiffuseMap images: 11 PNGs, including the original `turf_s_color.dds` converted for the pitch preview
- GLB structural validation: passed (version 2, 127 meshes, 411 accessors, 422 bufferViews)

The stadium components preserve their serialized source coordinates. The pitch MODEL uses the same PES coordinate frame and is merged without a guessed transform.

## Sources and material mapping

The assembled geometry uses the original named material libraries:
- `common/bg/model/bg/stadium/st029/st_df.mtl`
- `common/bg/model/bg/pitch/st029/pitch_s_df.mtl`

Every one of the 127 GLB mesh primitives is assigned a source material name resolved from the MODEL v19 material pointer table. Only the MTL `DiffuseMap` is rendered into the diagnostic GLB. Source `LightMap`, `MaskMap`, `DecalMap`, `NormalMap`, `GroundColorMap`, `TurfDetailMap`, `AmbientMap`, and `ShadeMap` references remain attached as metadata; their PES shader composition is not reproduced.

## Explicit production gates

This result is **diagnostic-only** and `runtime_ready=false`.

- All included MODELs are static and unskinned; no stadium/player animation or deformation is provided.
- LightMapG3 lighting and weather composition is not implemented.
- Turf_Day_G3 secondary channels, pitch line/decal blending, normal, ground color, turf detail, ambient and shade maps are not rendered.
- No parity check against PES2018's original renderer has passed.
- No Android Filament physical-device render regression has been performed.
- The app still loads its existing synthetic match blockout at `match/keeyx_native_match.glb`; this diagnostic does not replace it.

Do not change the runtime scene, mark the stadium runtime-ready, or claim a full retail PES2018 scene until the shader channels and Filament scene regression are implemented and pass.

## Next gates

1. Reconstruct the PES LightMapG3 and Turf_Day_G3 material/shader channel behaviour, including pitch decals and weather mask blending.
2. Resolve and convert the remaining referenced textures using their validated source paths and bounded DDS/FTEX decoders.
3. Add scene-level geometry/material regression and Android Filament render validation.
4. Only after those gates pass, prepare a separate runtime integration change; keep UI unchanged and do not build an APK unless requested.
