# PHASE249 — X360 Face/Hair Model Family Comparison

## Scope
Read-only comparison of model files extracted by Face CPK Extraction Probe run #6. The inventory contains 29 player folders and 89 model files across the face-high, hair-high, hair-d, and oral families. This phase compares file-level signatures only; it does not attempt speculative decoding or modify source assets.

## Observed family distribution

| Model family | Files | Known WESYS 16-byte marker | Other prefixes |
|---|---:|---:|---:|
| `face_high_x360.model` | 29 | 4 | 25 |
| `hair_high_x360.model` | 29 | 29 | 0 |
| `hair_d_x360.model` | 29 | 4 | 25 |
| `oral_x360.model` | 2 | 0 | 2 |
| **Total** | **89** | **37** | **52** |

The four WESYS face-high files are player IDs 1080, 2137, 3214, and 881, consistent with PHASE248. The 29 hair-high files all begin with the same known WESYS marker. The hair-d family has the same 4/29 marker count as face-high. Two oral model files are present and neither begins with the known marker.

## What this establishes
- WESYS is a working, observed wrapper for every sampled hair-high model in this extraction.
- The same player folders contain model families with sharply different leading-byte distributions.
- The 25 non-WESYS face-high files cannot be assumed to share the hair-high wrapper merely because they are adjacent assets or have the same extension.
- CPK extraction produced distinct file bytes for these model families; this comparison is performed after extraction.

## What it does not establish
- No alternate wrapper, cipher, compression scheme, or encryption method is identified for the 25 non-WESYS face-high files.
- The matching 4/29 WESYS counts in face-high and hair-d do not establish that their non-WESYS members use the same format.
- No face geometry, skeleton, skinning, or material data has been decoded from the 25 unrecognised face-high files in this phase.
- The two oral files are too small a sample to infer a general family format.

## Next validation
1. Compare corresponding player-level hair-high and face-high metadata only where both are independently decoded and structurally valid.
2. Inspect CPK TOC entries for the exact model paths, retaining per-entry compression flags and sizes alongside extracted file lengths.
3. Use independent known-good format references before attempting any alternate parser.
4. Preserve source bytes; do not apply guessed XOR, key, decompression, or byte-order transforms.

## Gate status
- 89 extracted model files classified by family: CONFIRMED.
- All 29 hair-high files carry the known WESYS marker: CONFIRMED.
- Face-high distribution remains 4 WESYS / 25 unrecognised: CONFIRMED.
- Alternate face-high format identified: NO.
- Production decoder changes justified: NO.
