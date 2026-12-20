# PHASE272 — Per-Player Face/Hair MODEL Wrapper Family Cross-Check

## Scope

Compare the outer WESYS header boundaries of three MODEL families co-located in the same nested player CPK packages:

- `face_high_x360.model`
- `hair_d_x360.model`
- `hair_high_x360.model`

This is a byte-boundary comparison only. It does not infer encryption, runtime decoding, material semantics, or model validity from co-location.

## Source sample

The 29 nested CPK packages and extracted files are from the Face CPK Extraction Probe artifact:
https://github.com/keeyx666/Native-Project/actions/runs/50558545493

Raw nested CPK entry bytes were already confirmed byte-for-byte for all 29 face models in PHASE271. The same artifact contains the paired hair model files.

## Observed wrapper-header offsets

Literal `WESYS` markers were located in each family. The aligned 16-byte wrapper header begins three bytes before the marker.

| Model family | Offset 0 | Offset 4096 | Offset 8192 | Sample count |
|---|---:|---:|---:|---:|
| `face_high_x360.model` | 4 | 22 | 3 | 29 |
| `hair_d_x360.model` | 4 | 23 | 2 | 29 |
| `hair_high_x360.model` | 29 | 0 | 0 | 29 |

The face and hair_d wrapper offsets match within 28 of 29 player folders. The only mismatch in this sample is player folder `63614`: face_high wrapper starts at 8192, while hair_d starts at 4096.

All 29 hair_high files have their wrapper at offset 0.

## Decompression status (strict)

| Model family | Complete WESYS/MODEL | Partial MODEL stream | ZLIB error |
|---|---:|---:|---:|
| `face_high_x360.model` | 2 | 25 | 2 |
| `hair_d_x360.model` | 4 | 25 | 0 |
| `hair_high_x360.model` | 24 | 2 | 3 |

A partial buffer beginning with MODEL magic is not considered a valid decoded model. The strict status requires zlib EOF and exact declared output length.

## Interpretation

The 28/29 same-folder offset match between face_high and hair_d is evidence of a related wrapper-boundary pattern in this sample. It does not prove that the prefix bytes have identical semantics or that the same decoder should be used.

The hair_high family is a useful contrast: its WESYS wrapper begins at byte 0 in all 29 sampled packages, even though some streams are incomplete or fail checksum/decoding.

This pattern narrows the next investigation to the per-file framing used by face_high and hair_d. It does not justify stripping 4096/8192 bytes, repairing compressed streams, or attempting a guessed decoder.

## Automation

The shared wrapper inventory tool has been extended to scan all three model families and report per-family counts plus face_high/hair_d offset-pair comparisons. The updated full workflow is:
https://github.com/keeyx666/Native-Project/actions/runs/50558856801

The workflow must complete before its generated report is treated as CI-verified. This document's counts above are the direct offline comparison of the retained artifact sample.

## Integrity

No original model, MTL, DDS, or CPK asset modified. No prefix stripped. No guessed decoder or brute-force transform used. No Body Global reference. No GLB exported.
