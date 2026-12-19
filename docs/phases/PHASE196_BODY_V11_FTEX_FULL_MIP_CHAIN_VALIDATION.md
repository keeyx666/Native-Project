# Phase 196 — Body v11 FTEX Full Mip-Chain Validation

## Decoder correction
The previous preview decoder incorrectly treated a zero per-chunk uncompressed-size field as a literal expected output size of zero. Fox Engine FTEX uses zero as an unknown-size sentinel for some chunks. The decoder now uses the dimension-derived mip byte count as the authoritative output bound, expands compressed chunks, respects raw chunks, and validates the final expanded frame length.

The compressed-size field is not required to equal the sum of chunk payload sizes because the supplied files include alignment padding. Chunk payload bounds and exact expanded mip byte counts remain enforced.

## Independent full-chain result on supplied archive
- FTEX files inspected: 17
- Full mip chains validated: 17
- Failed files: 0
- Mip levels validated: 152
- Format distribution: BC1 9 files, BC3 7 files, BC7 1 file

All 17 files passed container/chunk-bound checks and dimension-derived expanded-byte validation for every mip level.

## Scope
This is full mip payload expansion and byte-count validation, not full visual pixel decoding. It does not prove UV orientation, channel meaning, sRGB/linear interpretation, normal-map convention, or final Filament rendering. No PNG visual review is claimed for the 12 files that previously failed the Pillow preview path.

## Integration boundary
No texture was bound to GLB materials or copied into the app. No player model was assembled or assigned to Master League. No APK or `.Xsave` was modified.

## Implementation
Updated `tools/pes_model/ftex_container_validator.py` in commit `756353f`.
