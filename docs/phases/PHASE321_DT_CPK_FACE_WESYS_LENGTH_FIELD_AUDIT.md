# PHASE321 — DT CPK FACE WESYS length-field and segment-boundary audit

## Scope
Read-only audit of WESYS segments for `eye_occlusion.dds` and `face_normal.dds` across the 29 FACE CPK samples. No Body Global data, no source asset changes, and no GLB export.

## Method
For every WESYS segment already identified by the payload-validation inventory:
- Parse the 16-byte wrapper: 8-byte signature, big-endian compressed-length field, and big-endian decoded-length field.
- Compare the declared compressed length with both whole-file size and the physically available bytes after the WESYS header.
- Record the header offset, zlib stream prefix, and leading-region statistics.
- Keep the prior zlib outcome separate from wrapper-boundary arithmetic.

The helper is `tools/pes_model/dt_cpk_face_wesys_length_field_audit.py`; five regression tests are in `tools/pes_model/tests/test_dt_cpk_face_wesys_length_field_audit.py`.

## Verified results

| Family | WESYS segments | Header offsets | Declared = file size − 16 | Declared − available = header offset |
|---|---:|---|---:|---:|
| `eye_occlusion.dds` | 6 | 4096: 6 | 6/6 | 6/6 |
| `face_normal.dds` | 29 | 0: 2; 4096: 20; 8192: 7 | 29/29 | 29/29 |
| **Total** | **35** | | **35/35** | **35/35** |

- All 35 entries have the expected 8-byte WESYS signature.
- All 35 compressed streams begin with a valid zlib header signature (`78 xx`).
- All 35 wrapper compressed-length fields equal `file_size - 16`, regardless of where the WESYS header occurs.
- Consequently, for nonzero header offsets, the declared length exceeds physically available post-header bytes by exactly that offset.
- Existing decode outcomes remain: 28 `incomplete_stream`, 7 `zlib_error`.
- The two offset-zero `face_normal.dds` cases still do not both decode cleanly: one remains incomplete and one has a zlib error. Therefore the offset/length relationship is not a complete explanation for every failure.
- Leading regions for nonzero-offset samples have high byte entropy (about 7.89–7.96 bits/byte in this sample set). This is a statistical observation only; it does not prove encryption or identify the region's purpose.

## Interpretation
The compressed-length field behaves as a whole-file-relative length (`file_size - 16`), not as the number of bytes physically remaining after a WESYS header found at a nonzero offset. The discrepancy is exactly the prefix length. The zlib stream itself begins immediately after the 16-byte WESYS header.

This establishes a consistent structural relationship, but does not prove why the header is displaced, whether the leading region belongs to another container layer, or whether the length field is stale/relative to an earlier representation. No bytes are prepended, reordered, trimmed, or fed into a modified decoder in this phase. The 7 zlib errors and 28 incomplete streams remain unresolved.

## Validation and safety
- Audit run against the PHASE310 probe ZIP: 35/35 wrapper relations pass.
- Local regression tests: 5/5 pass (nonzero offset, zero offset, invalid signature, wrong length, invalid zlib prefix).
- Original CPK and texture assets remain unchanged.
- Body Global was not used.
- GLB export remains blocked pending valid texture decoding, hierarchy/matrix-space semantics, and rendered validation.
