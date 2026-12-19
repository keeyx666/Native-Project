# Phase 190 — Body v11 FTEX Container Validation

## Scope
Read-only validation of the 17 FTEX files in the supplied `New.Body.Global.Model.v11.zip`. This phase adds `tools/pes_model/ftex_container_validator.py` to validate the Fox Engine PES 2019–2021 inline FTEX container and mip payloads. It does not alter source assets or the player registry.

## Format evidence
The layout was cross-checked against the Apache-2.0-licensed GameplayFootball PES 2021 importer at revision `efd50d91c71947ab85974ddccbf224514eeab32f`, especially `tools/pes21_import/ftex.py` and `test_ftex.py`. That implementation documents the 64-byte FTEX header, 16-byte mip descriptors, inline zlib/raw mip payloads, and pixel-format identifiers. Its test covers width/height order and non-square textures.

The supplied Body v11 files were checked directly against that layout. Their versions are 2.03 or 2.04, their sidecar-count byte is zero, and their mip tables begin at byte 64.

## Results
- FTEX files inspected: **17**
- Header and inline mip tables structurally parsed: **17/17**
- Mip payloads expanded and matched to declared uncompressed sizes: **152/152**
- Total expanded mip payload bytes: **38,813,736**
- Pixel-format IDs observed: **2 (DXT1/BC1), 4 (DXT5/BC3), 11 (BC7)**
- No source file was rewritten.

## Validation boundary
This is a container and decompression pass, not a pixel-decoding pass. It does **not** yet prove BC block decoding, channel interpretation, colour space, normal-map conventions, or image appearance. It also does not prove which FMDL material instance references each FTEX file. No PNG/DDS image was promoted into the app, no material was assigned to a GLB, no player model was registered in Master League, and no APK or `.Xsave` was modified.

## Next gate
Decode representative BC1, BC3, and BC7 textures with a verified block decoder, compare output against known reference images, then trace FMDL material/texture references before assembling a textured player GLB.

## Reproducibility
Run:
```sh
python3 tools/pes_model/ftex_container_validator.py "<extracted Body v11 asset root>" --output /tmp/phase190-ftex.json
```
