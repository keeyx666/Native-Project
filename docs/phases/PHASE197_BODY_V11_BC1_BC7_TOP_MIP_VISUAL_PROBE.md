# Phase 197 — BC1/BC7 Top-Mip Visual Decode Probe

## Scope
A focused read-only visual probe was run against all BC1 and BC7 FTEX files in the supplied Body v11 archive. The probe expanded the top mip, wrapped the payload in a DDS header, and asked Pillow's DDS reader to decode the image to pixels. This is separate from the full mip-chain byte-expansion validation in Phase 196.

## Results
- BC1/BC7 files found: 10
- Top-mip pixel decodes: 10
- Decode failures: 0
- BC1: 9 files
- BC7: 1 file
- Output: local diagnostic contact sheet only; no previews were added to the Android app.

The previews show:
- The six `thigh_*_bsm` textures are skin/albedo-like UV atlas images.
- `thigh_srm` and `thigh_trm` contain low-level packed surface data and should not be treated as color/albedo maps.
- `accessory_srm` is strongly channel-colored, consistent with a packed surface-data texture rather than a display-color image.
- `accessory_trm` contains large dark regions and distinct UV islands.
- `thigh_1_bsm` is the sole BC7 item in this focused set and decoded successfully.

## Limitations
This validates top-mip pixel decoding for the BC1/BC7 set, not the meaning/order of packed channels, sRGB flags, tangent-space normal convention, UV orientation, or final Filament output. The contact sheet is diagnostic and does not prove that a texture belongs to a specific mesh/material beyond the exact basename references documented in Phase 194.

## Integration boundary
No texture was bound to a GLB material or copied into the app. No player model was assembled or assigned to Master League. No APK or `.Xsave` was modified.
