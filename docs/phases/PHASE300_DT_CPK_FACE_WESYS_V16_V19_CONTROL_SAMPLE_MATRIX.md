# PHASE300 — DT CPK FACE Package WESYS v16/v19 Control-Sample Matrix

## Scope

FACE package only. This phase compares `face_high_x360.model` (the target v19 family) with the separately declared `hair_high_x360.model` and `hair_d_x360.model` control families across the same 29 packages. It tests whether the incomplete FACE-high streams are caused by a general WESYS decoder failure. Source entries are read-only; no Body Global, byte repair, or GLB export.

## Direct re-decode

All 29 extracted `hair_high_x360.model` files were opened from the PHASE286 artifact. The 16-byte WESYS wrapper was located at offset zero in every file, and the zlib stream was decoded directly from byte 16.

| Family | Entries | Complete zlib EOF | Partial stream | zlib error | Model version in complete samples |
|---|---:|---:|---:|---:|---:|
| `face_high_x360.model` | 29 | 2 | 25 | 2 | 19 |
| `hair_high_x360.model` | 29 | 24 | 2 | 3 | 16 |
| `hair_d_x360.model` | 29 | 4 | 25 | 0 | 16 |

For `hair_high_x360.model`, 24 streams reached zlib EOF and exactly matched their declared decoded lengths. Five did not: two produced partial output without EOF and three raised zlib errors. The 24 complete samples all identify MODEL version 16. The three model families are distinct XML-declared assets and are not interchangeable.

## WESYS wrapper control result

The complete `hair_high_x360.model` controls demonstrate that the same 16-byte WESYS wrapper and zlib decoding method can successfully decode many model streams from this FACE package set. This materially weakens the hypothesis that all FACE-package WESYS decoding is broken or that the probe's zlib implementation is generally incorrect.

However, this does not explain the target FACE-high v19 family: its 25 non-complete streams have embedded WESYS headers at offsets 4096 or 8192, and their exact source entry bytes have already been confirmed in PHASE298. The v16 hair controls begin with the WESYS header at offset zero and therefore do not exercise the embedded-prefix size-field variant.

## Same-package controls

The package set contains complete v16 hair models alongside incomplete v19 face-high models in multiple packages. This confirms that package-level extraction and WESYS handling can succeed for a sibling asset while the face-high asset remains incomplete. It does not prove the face-high prefix is encrypted or identify its transform.

## Interpretation boundary

Established:
- WESYS wrapper + zlib decode is operational on 24/29 hair-high v16 samples.
- All 24 complete hair-high samples decode to MODEL version 16.
- Face-high v19 remains 2 complete / 25 partial / 2 zlib-error.
- Hair-d v16 remains a separate family with 4 complete streams in the current artifact.
- The v16 controls are not valid substitutes for v19 face geometry or for v19 section-6 pointer validation.

Not established:
- the meaning or transform of the 4096/8192-byte embedded prefixes;
- whether face-high v19 has an alternate WESYS size-field convention;
- a universal v19 decoder;
- any additional complete v19 face-high sample.

## Outcome

The generic WESYS/zlib implementation is validated by 24 complete v16 hair-high controls. The failure is narrowed to the embedded-prefix FACE-high v19 stream variant or the source payloads themselves, not a blanket decoder failure. No speculative stripping, padding, decryption, or cross-family substitution is permitted.

All source assets unchanged. CI not run (local byte-level audit and documentation only). GLB export remains **BLOCKED**. PR #3 untouched and unmerged.
