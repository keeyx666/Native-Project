# PHASE320 — DT CPK FACE raw nested-CPK texture byte verification

## Scope
Read-only verification of the 29 nested raw CPK source files carried inside `keeyx-face-cpk-probe.zip`. The target payloads are the 29 `eye_occlusion.dds` and 29 `face_normal.dds` entries. No Body Global data is used, no source asset is modified, and no GLB is exported.

## Method
The prior PHASE319 cross-check proved consistency between extracted members and the PHASE310 byte-audit manifest, but PHASE319 did not independently reopen the source CPK bytes. PHASE320 closes that gap using the raw members under `nested-cpk-source/` in the same probe ZIP.

For every target entry:
1. Read the raw nested CPK file named by `source_cpk`.
2. Recompute its SHA-256 and compare it with `source_cpk_sha256` from the entry manifest.
3. Check `file_offset + file_size` is within the raw CPK byte length.
4. Slice the raw CPK at the recorded `file_offset` for exactly `file_size` bytes.
5. Compare that slice's SHA-256 with `extracted_sha256` and compare the raw bytes directly with the extracted ZIP member.

The implementation is `tools/pes_model/dt_cpk_face_texture_raw_cpk_verification.py`; regression tests are `tools/pes_model/tests/test_dt_cpk_face_texture_raw_cpk_verification.py`.

## Verified results

| Check | Result |
|---|---:|
| Raw nested CPK files present | 29/29 |
| Raw CPK magic `CPK ` | 29/29 |
| Raw CPK SHA-256 matches manifest | 29/29 |
| Target source ranges in bounds | 58/58 |
| Raw range SHA-256 matches extracted SHA-256 | 58/58 |
| Raw range byte-for-byte equals extracted member | 58/58 |

| Texture family | Entries | CPK hash | Bounds | SHA-256 | Byte equality |
|---|---:|---:|---:|---:|---:|
| `eye_occlusion.dds` | 29 | 29/29 | 29/29 | 29/29 | 29/29 |
| `face_normal.dds` | 29 | 29/29 | 29/29 | 29/29 | 29/29 |
| **Total** | **58** | **29 unique CPKs pass** | **58/58** | **58/58** | **58/58** |

The raw nested CPK files are 761,344–1,338,368 bytes each. All 29 begin with the expected `CPK ` signature.

## Interpretation
The source-byte relationship is now independently verified from raw nested CPK files: the manifest's `file_offset` is the correct direct offset from the beginning of each nested CPK for these entries. Adding `content_offset` would point to different bytes, consistent with the PHASE310 candidate-offset comparison.

There is no extraction truncation, wrong CPK identity, hash drift, or byte mismatch for the 58 target texture entries in this probe.

This does **not** resolve the WESYS payload decoding problem. The PHASE318 segment audit still reports incomplete streams and zlib errors. This phase proves the source bytes are faithfully extracted; it does not assign a cause to the payload format or declare the textures encrypted/corrupt.

## Validation and safety
- Direct source verification: 29/29 raw CPK hashes and 58/58 target byte ranges pass.
- Regression suite: 6 tests cover exact match, incorrect source hash, out-of-bounds range, altered extracted payload, missing raw CPK, and missing extracted member. (CI result is tracked separately.)
- Original CPK and texture assets are read-only and unchanged.
- Body Global was not used.
- No GLB was generated; export remains blocked pending correct texture decoding, hierarchy/matrix-space semantics, and rendered validation.
