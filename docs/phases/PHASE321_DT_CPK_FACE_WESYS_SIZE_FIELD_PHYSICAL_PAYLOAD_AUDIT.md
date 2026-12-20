# PHASE321 — DT CPK FACE WESYS size-field and physical-payload arithmetic audit

## Scope
Read-only audit of FACE `eye_occlusion.dds` and `face_normal.dds` entries carrying a WESYS header. The audit separates the 32-bit WESYS size field from the number of physical bytes after the header. No Body Global data is used, no source assets are modified, and no GLB is exported.

## Method
For each entry in `dt-cpk-wesys-segment-inventory.json`:
- Read the 16-byte WESYS header at its recorded offset.
- Parse the two big-endian 32-bit fields at header offsets +8 and +12.
- Count physical bytes from header offset +16 to end of extracted entry.
- Compare the declared size field with `file_size - 16`.
- Compare the difference between the declared size field and physical payload bytes with the WESYS header offset.
- Feed the physical payload to zlib in bounded chunks and record EOF/error state. No repair or byte transformation is attempted.

Implementation: `tools/pes_model/dt_cpk_face_wesys_size_field_audit.py`.
Regression tests: `tools/pes_model/tests/test_dt_cpk_face_wesys_size_field_audit.py`.

## Verified results

| Header offset | Entry count |
|---:|---:|
| 0 | 2 |
| 4096 | 26 |
| 8192 | 7 |
| **Total** | **35** |

- 35/35 declared size fields equal the complete entry size minus 16 bytes.
- 35/35 satisfy `declared_size_field - physical_payload_bytes == header_offset`.
- 0/35 zlib streams reached EOF.
- 7/35 produced zlib errors; 28/35 ended without zlib EOF and without a zlib exception.
- The 35 entries comprise 29 `face_normal.dds` and 6 `eye_occlusion.dds`. The other 23 `eye_occlusion.dds` entries have no aligned WESYS header and are not included in this segment arithmetic set.

## Correction to prior interpretation
Earlier inventory labels such as `compressed_bytes` treated the first WESYS size field as if it were the compressed payload length remaining after the header. That interpretation is not valid for nonzero header offsets. In this sample set, the field consistently follows the whole-entry-minus-16 arithmetic, while the physical payload after the header is shorter by exactly the header offset.

Going forward, reports should call this value the **declared WESYS size field**, not assert that it equals the physical compressed payload length. This arithmetic relationship is directly observed; its format-level semantic meaning is still unknown.

## What this does not establish
- It does not explain why the 35 zlib streams fail to reach EOF.
- It does not prove encryption, corruption, an external dictionary, or missing external bytes.
- It does not identify the contents or purpose of the high-entropy prefix before nonzero-offset headers.
- It does not decode or repair any texture.

## Validation and safety
- Actual probe archive inspection: 35 entries; offset arithmetic passed 35/35.
- Synthetic regression checks: 4/4 passed locally (offsets 0, 4096, 8192, and truncated zlib stream). The committed helper's eight-byte WESYS signature check was verified against the probe archive.
- Raw CPK and extracted texture bytes remain unchanged.
- Body Global not used. GLB not generated; export remains blocked pending correct texture decoding, hierarchy/matrix-space semantics, and rendered validation.
