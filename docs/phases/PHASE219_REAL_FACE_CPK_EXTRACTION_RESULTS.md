# PHASE219 — REAL FACE CPK EXTRACTION RESULTS

Date: 2026-12-19
Branch: main
Source release: `leeyx-body-v11`
Source archive: `MINI.PATCH.PES18.V1.zip`
Nested payload: `PATCH/face`

## Verified extraction result

The GitHub Actions workflow `Face CPK Extraction Probe` completed successfully:
- Run: https://github.com/keeyx666/Native-Project/actions/runs/50447045868
- Artifact: `keeyx-face-cpk-probe`
- Artifact ID: `17293221323`
- Workflow commit: `a429bf5522822e334a2a6cbc626003dcc4e434f3`

The probe found 111 occurrences of the byte marker `CPK ` in the nested payload. The marker count is not the number of valid archives: many occurrences are incidental byte sequences inside other archive data.

The current parser successfully opened and extracted 29 CPK blocks and rejected 82 candidates:
- 81 candidates failed while locating/reading the expected TOC chunk.
- 1 candidate had an out-of-range chunk header.
These failures must not be described as 82 corrupt source archives; the offset scan is a heuristic and can match embedded bytes that are not archive starts.

## Extracted real-player face asset layout

The 29 successfully parsed archives contain player-ID folders under:

`common/character0/model/character/face/real/<id>/`

The extracted folders include combinations of:
- `face_high_x360.model`
- `face.dds`
- `face_normal.dds`
- `face_specular_roughness.dds`
- `eye_occlusion.dds`
- `face.mtl` and `face.xml`
- hair model and texture files (`hair_d_x360.model`, `hair_high_x360.model`, `hair_col.dds`, `hair_spe.dds`, and optional hair-parts assets)

Verified extracted folder IDs:
`1080, 1102, 1628, 1631, 1971, 2120, 2131, 2137, 2311, 2337, 2349, 2379, 2828, 3214, 3800, 4502, 63614, 855, 865, 866, 881, 892, 920, 922, 923, 924, 926, 928, 934`.

## First sample candidate

Use folder `1080` as the first technical conversion candidate because it is the first successfully extracted real-face folder in the probe and includes a face model plus diffuse/normal/specular-roughness and eye-occlusion textures.

This is only a pipeline test candidate. The numeric folder ID has not yet been mapped to a player identity, and the model has not yet been converted or visually validated.

## Conversion gate — still open

The extracted `.model` payload begins with a WESYS-style header and a zlib-like byte sequence, but the initial generic zlib attempt did not produce a complete stream. Do not treat it as plain zlib or feed it directly into a glTF exporter.

Before producing a GLB:
1. Identify and implement the correct WESYS/model decompression and parsing path.
2. Parse vertex/index buffers, material assignments, UVs, and coordinate conventions.
3. Establish skeleton/bind-pose/inverse-bind data from the actual matching source assets.
4. Validate the face mesh and texture orientation visually.
5. Only then produce a diagnostic GLB and compare it against the original game asset.

The Body v11 `facial.fmdl` and `face.skl` remain a separate generic-face/skeleton source. Do not silently substitute their hierarchy or inverse binds for these real-player face models.

## Integrity and scope

Original release assets were only downloaded/read; they were not modified. This phase records an extraction result, not an Android integration or successful 3D conversion.
