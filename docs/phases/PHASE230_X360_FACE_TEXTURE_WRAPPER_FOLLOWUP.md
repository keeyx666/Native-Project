# PHASE230 — X360 Face Normal and Eye-Occlusion Wrapper Follow-up

## Scope
Read-only byte-level follow-up across the extracted real-player face folders. This phase checks the two unresolved texture classes identified in PHASE229. No decoder/runtime changes were made.

## face_normal.dds findings
For player 3214, the file begins with the known 16-byte WESYS wrapper:
- magic: `01 10 01 57 45 53 59 53`
- declared compressed payload length: 282,899 bytes
- declared decompressed length: 349,680 bytes

The payload begins with a zlib-looking header (`78 da`), but decompression fails with `invalid distance too far back`. The declared compressed length matches the actual bytes after the 16-byte wrapper.

For player 881, the same wrapper is present and the declared sizes are internally consistent. Decompression emits 349,634 bytes but does not reach zlib EOF, 46 bytes short of the declared uncompressed length.

Other extracted players' `face_normal.dds` files generally do not begin with the recognized WESYS wrapper. They are not evidence of a common simple zlib variant. No arbitrary XOR/decryption transform was attempted.

## eye_occlusion.dds findings
Across all 29 extracted player folders, `eye_occlusion.dds` does not begin with the known WESYS wrapper or a normal DDS magic at byte zero. The files are small (roughly 3.7–6.0 KB) and have varied high-entropy prefixes. Direct zlib attempts at common offsets did not identify a valid stream.

The material XML references this as an alpha overlay, but its actual byte/container format remains unidentified. Do not label it encrypted or corrupt without further evidence.

## Shared eyelash texture
The material references the shared path `model/character/face/common/face_eyelash.dds`. The per-player extraction inspected in this phase did not establish the shared common asset's presence, so it remains unverified.

## Important correction to interpretation
The simple WESYS+zlib path is confirmed for face diffuse, specular/roughness, MTL, and XML samples, but it is not a universal texture decoder for every file with a `.dds` extension. Extension alone does not establish that the payload is a directly readable DDS image.

## Gate status
- 3214 normal map: wrapper recognized; zlib stream invalid.
- 881 normal map: wrapper recognized; stream incomplete.
- Other player normal maps: wrapper variants unidentified.
- Eye-occlusion overlays: wrapper/container unidentified across sampled players.
- Shared eyelash texture: not located/verified.
- No texture replacement or fallback generated.

## Next gate
Inspect the source CPK block metadata and extraction path for these specific files to determine whether they use a distinct compression/container flag or whether the CPK reader returned a transformed payload. Search the archive's common-face directory for the shared eyelash texture. Only after identifying the true formats should a decoder be added and the material preview be considered representative.
