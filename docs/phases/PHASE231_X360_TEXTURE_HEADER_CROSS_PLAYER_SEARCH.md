# PHASE231 — Cross-Player Texture Header and Shared-Asset Search

## Scope
Read-only scan of the extracted 29-player CPK face folders under `/mnt/data/x360audit/extracted`. No transforms, replacement textures, or production decoder changes were made.

## Cross-player results
The scan found exactly 29 `face_normal.dds` files and 29 `eye_occlusion.dds` files.

### face_normal.dds
- All 29 files have distinct file sizes and distinct first-16-byte sequences.
- None of the 29 starts with the previously recognized 16-byte WESYS wrapper signature.
- None starts with the ordinary DDS magic at byte zero.
- The 3214/881 files previously identified as WESYS-wrapped in PHASE230 should therefore be treated as a specific observed variant, not a universal rule for the whole extracted set. This scan of the current extracted files reports their actual on-disk prefixes and supersedes any blanket interpretation.
- No common prefix/container signature emerged from the 29 samples.

### eye_occlusion.dds
- All 29 files have distinct first-16-byte sequences and distinct file sizes.
- None starts with the known WESYS wrapper signature or ordinary DDS magic.
- No stable shared header was identified from the first 16 bytes.

The observed high-entropy-looking prefixes are not sufficient evidence to call the files encrypted. They may reflect an additional container/compression layer or extraction interpretation, but this remains unproven.

## Shared eyelash asset search
A recursive filename search across the extracted CPK face tree found no file named `face_eyelash.dds`. The material reference points to `model/character/face/common/face_eyelash.dds`, which is outside the per-player `face/real/<id>/` folders scanned here. The shared asset is therefore not present in this extracted subset; this does not prove it is absent from the original release or other CPK archives.

## Correction and evidence boundary
This phase relies only on the extracted files' observed bytes, sizes, and paths. It does not infer encryption, corruption, or a decoder algorithm from header entropy.

## Next gate
Inspect the CPK TOC records for the exact paths of these texture entries and compare their file-level flags, stored sizes, extract sizes, and offsets against successfully decoded `face.dds`/specular files. Separately inspect the release's common-face directory or other CPK TOCs for the shared eyelash path. Do not attempt speculative transforms.
