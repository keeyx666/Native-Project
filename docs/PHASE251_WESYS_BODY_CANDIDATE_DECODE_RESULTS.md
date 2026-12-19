# PHASE251 — WESYS Body Candidate Decode Results

## Source
- Release inventory workflow #13: https://github.com/keeyx666/Native-Project/actions/runs/50487189065
- Artifact ID: 17309378075
- Extracted source family: `common/character1/model/character/body/`
- Decode method: WESYS marker at bytes 3–7; zlib stream begins at byte 16.
- The decoding was independently reproduced against the downloaded workflow artifact.

## Decode results
All 11 candidate files in the artifact decoded successfully:
- `arm.model`: 99,824 bytes; decoded magic `MODEL`
- `arm_cap.model`: 99,824 bytes; decoded magic `MODEL`
- `arm_half.model`: 63,216 bytes; decoded magic `MODEL`
- `thigh_long.model`: 52,624 bytes; decoded magic `MODEL`
- `thigh_middle.model`: 84,624 bytes; decoded magic `MODEL`
- `thigh_short.model`: 142,336 bytes; decoded magic `MODEL`
- `body.mtl`: 204 bytes; readable material XML, shader `Skin`, references `model/character/body/skin_nrm.dds`
- `body.skl`: 5,240 bytes; skeleton candidate
- `facebonepoint.bin`: 19,456 bytes
- `facial.model`: 143,856 bytes; decoded magic `MODEL`
- `facial2d.model`: 55,216 bytes; decoded magic `MODEL`

## Evidence and limits
- All 11 files had valid zlib streams after the 16-byte WESYS header.
- The decoded body model files share a 56-byte header layout marker in the raw header words; this is only an observed byte-level pattern, not a fully understood schema.
- The arm and arm_cap files have equal decoded lengths but different SHA-256 hashes; they are not assumed interchangeable.
- The material XML references a normal map asset not included in this small extraction.
- No vertex/index buffers, submesh layout, vertex attribute schema, skin weights, bone-index encoding, or transform semantics have yet been decoded.
- Therefore these files are successfully decompressed, but are not yet ready for GLB conversion or runtime integration.

## Next gate
Reverse-engineer the MODEL header and section offsets with bounds checks, identify vertex/index/submesh sections, then validate vertex bone indices and weights against the 76-bone skeleton. Do not modify the production player renderer until those checks and an asset preview pass.
