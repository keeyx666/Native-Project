# Phase 195 — Body v11 Texture Visual Preflight

## Source and method
This phase inspects the existing local FTEX decode report and its generated PNG previews from the supplied `New.Body.Global.Model.v11.zip`. It is a diagnostic preview pass only; it does not bind textures to a model.

## Decode results
- FTEX files in archive: 17
- Full mip-chain PNG decodes completed: 5 files
- Mip levels decoded across those files: 35
- Decoded pixels: 5,259,263
- Successfully decoded formats in this pass: BC3 (5 files)
- The other 12 files did not pass this decoder path. The recorded error includes a chunk-size expectation mismatch; this is a decoder/preflight limitation and is not evidence that the source FTEX assets are corrupt.

The five fully decoded files are:
- `accessory_bsm.ftex` (1024×1024, 1 mip)
- `grlong_bsm.ftex` (1024×1024, 11 mips)
- `grlong_nrm.ftex` (1024×1024, 11 mips)
- `grlong_srm.ftex` (1024×1024, 11 mips)
- `d2_target_alp_nomip.ftex` (128×128, 1 mip)

## Visual observations
- The preview for `grlong_nrm` has the characteristic predominantly blue/purple normal-map appearance.
- `grlong_srm` is mostly light/low-contrast in the preview.
- `grlong_bsm` and `accessory_bsm` show color/albedo-like image content.
- `d2_target_alp_nomip` is predominantly transparent, consistent with an alpha-oriented asset name.

These are visual observations only. They do not establish shader channel packing, color-space settings, UV correctness, or final in-engine appearance. The normal map's tangent-space convention is not established.

## Outstanding work
The 12 failed decode paths require a corrected, independently tested chunk decoder before visual review can be called complete. BC1 and BC7 remain unvalidated by this full-mip decoder pass. Do not substitute the earlier first-mip DDS-reader acceptance check for full mip-chain validation.

## Integration boundary
No texture was assigned to a GLB material or copied into the app. No player model was assembled or assigned to Master League. No APK or `.Xsave` was modified.
