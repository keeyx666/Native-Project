# PHASE319 — DT CPK FACE texture source/extraction consistency audit

## Scope
FACE DT CPK only. This phase cross-checks the 29 `eye_occlusion.dds` and 29 `face_normal.dds` extracted entries against the source-entry byte-audit manifest bundled in the PHASE310 probe ZIP. It does not use Body Global, alter source assets, decode unknown transforms, or export GLB.

## Method
- Read `dt-cpk-face-asset-entry-byte-audit.json` from the probe ZIP.
- For each target entry, read its exact `extracted/` member and independently recompute SHA-256 and byte length.
- Compare actual length with `file_size`, `extract_size`, and `extracted_size`.
- Require the manifest status `exact_source_bytes_confirmed` and its recorded `file_offset_from_cpk_start` match basis.
- Keep payload decompression status separate from extraction integrity.

The helper is `tools/pes_model/dt_cpk_face_texture_source_consistency_audit.py`; regression tests are in `tools/pes_model/tests/test_dt_cpk_face_texture_source_consistency_audit.py`.

## Verified results
| Family | Entries | Recorded source-range matches | All size comparisons | SHA-256 matches |
|---|---:|---:|---:|---:|
| `eye_occlusion.dds` | 29 | 29/29 | 29/29 | 29/29 |
| `face_normal.dds` | 29 | 29/29 | 29/29 | 29/29 |
| **Total** | **58** | **58/58** | **58/58** | **58/58** |

- All 58 extracted members are present in the ZIP.
- Every extracted member length matches the three recorded size fields.
- Every recomputed SHA-256 matches the extraction manifest.
- The manifest records exact source-byte matches at the `file_offset_from_cpk_start` basis for all 58 entries, across 29 CPK identifiers.
- The payload-validation inventory contains 35 WESYS segment records for these two families: 28 `incomplete_stream` and 7 `zlib_error`.
- For `eye_occlusion.dds`, 6 entries have a WESYS segment and all 6 are incomplete; the other 23 have no aligned WESYS header in the extracted bytes.
- For `face_normal.dds`, 22 segments are incomplete and 7 produce zlib errors.

## Interpretation / limits
This cross-check finds no extraction-stage truncation or hash drift in these 58 probe members relative to the supplied audit manifest. Therefore the incomplete WESYS streams cannot be attributed to a mismatch between the ZIP's extracted member and the recorded entry bytes.

This phase does **not** independently reopen the original 29 CPK binaries: those source CPK files are not present in the active probe bundle/session. The source-range confirmation is inherited from the previously generated entry-byte audit manifest and is revalidated here for consistency, not recomputed from raw CPK files. The findings do not establish whether the remaining stream issue is due to a wrapper, transform, missing external context, or another format rule. No encryption/corruption conclusion is made.

## Validation
- Probe ZIP integrity was previously checked in PHASE318.
- PHASE319 audit helper: all 58 target entries pass.
- Local regression tests: 5/5 pass (exact match, size mismatch, unconfirmed source range, hash mismatch, missing extracted member).
- GitHub Actions status must be checked against the final PHASE319 commit; local tests are not CI evidence.

## Asset safety
No original asset was modified. No Body Global reference was used. No GLB was generated. GLB export remains blocked pending independently established texture decoding, hierarchy/matrix-space semantics, and rendered validation.
