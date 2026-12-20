# PHASE318 — DT CPK FACE Offset-Aware Texture Segment Audit

## Scope

This phase rechecks all 29 `eye_occlusion.dds` and all 29 `face_normal.dds` entries in the PHASE310 probe archive. It scans the entire file for WESYS markers rather than checking only byte zero, then validates each candidate segment against its declared compressed and decoded sizes, zlib EOF, and trailing-data state.

Archive: `keeyx-face-cpk-probe.zip`  
SHA-256: `6256ae80face6a014e44eff48032033edb21993bbc689241d60c54e3dbcc60f9`

ZIP integrity check passed (`testzip() == None`). The audit covered 58 files with zero read/parse exceptions. No Body Global data was used. No source asset was modified, repaired, or substituted. No GLB was emitted.

## PHASE317 correction

PHASE317 incorrectly treated a missing byte-zero WESYS marker as evidence that `eye_occlusion.dds` had no WESYS wrapper anywhere. The complete-file scan finds six WESYS markers at wrapper offset `0x1000` (4096). The earlier PHASE317 wording is superseded by the offset-aware counts below.

For the two complete-model sample players:
- CPK068/player3214: `eye_occlusion.dds` has no WESYS marker in the extracted file.
- CPK094/player881: `eye_occlusion.dds` has a WESYS candidate at offset 4096, but its stream is incomplete (1,408 compressed bytes available versus 5,504 declared).
- CPK068/player3214 `face_normal.dds`: WESYS wrapper starts at offset 0; zlib fails with `invalid distance too far back`.
- CPK094/player881 `face_normal.dds`: WESYS wrapper starts at offset 0; 349,634 decoded bytes are emitted versus 349,680 declared, and zlib EOF is not reached.

## 29-player population results

| File family | Files | Strict complete | Incomplete | zlib error | No WESYS marker |
|---|---:|---:|---:|---:|---:|
| `eye_occlusion.dds` | 29 | 0 | 6 | 0 | 23 |
| `face_normal.dds` | 29 | 0 | 22 | 7 | 0 |

WESYS wrapper-start offsets for `eye_occlusion.dds`:
- Offset 4096: 6 files.
- No WESYS marker found: 23 files.

WESYS wrapper-start offsets for `face_normal.dds`:
- Offset 0: 2 files.
- Offset 4096: 20 files.
- Offset 8192: 7 files.

No `face_normal.dds` or `eye_occlusion.dds` segment in this 29-file population passes strict completion. A no-marker result is deliberately classified as opaque/unknown, not automatically encrypted, corrupt, or invalid DDS.

## Integrity rules

A candidate WESYS segment is marked strict-complete only when all of the following hold:
1. The complete declared compressed payload is present.
2. zlib reaches EOF.
3. Emitted decoded bytes equal the declared decoded size.
4. No unused or unconsumed trailing data remains.

Incomplete streams and zlib errors remain separate statuses. The helper scans the full file for the observed `01 10 01 WESYS` signature and records the wrapper offset, declared/available compressed lengths, declared decoded length, emitted prefix length, EOF state, and any zlib error.

## Implementation and tests

Added:
- `tools/pes_model/dt_cpk_face_texture_segment_audit.py`
- `tools/pes_model/tests/test_dt_cpk_face_texture_segment_audit.py`

The helper is read-only and processes the supplied ZIP. Five local unit tests pass:
- strict complete WESYS at byte zero;
- strict complete WESYS at nonzero offset;
- truncated stream classification;
- no-marker opaque classification;
- zlib error classification.

Local full-archive result:
- 58 target texture files audited;
- 0 read/parse errors;
- ZIP CRC scan passed;
- 0 strict-complete normal or eye-occlusion texture segments.

## Gate decision

- PHASE317 byte-zero-only eye-occlusion conclusion: CORRECTED.
- Offset-aware WESYS inventory: COMPLETE for all 29 files in each family.
- FACE normal textures: still unavailable as strict-complete decoded DDS payloads.
- Eye-occlusion textures: 6 incomplete WESYS candidates; 23 opaque/no-marker files.
- Missing WESYS marker does not prove encryption or corruption.
- Rendered material parity: BLOCKED.
- Matrix-space, hierarchy, and animated deformation: OPEN (PHASE316).
- GLB export: STILL BLOCKED.
- Original assets: UNCHANGED.
- PR #3: untouched and unmerged.

## Next required evidence

The next step is to obtain a complete authoritative CPK/source copy or another verified extraction of these exact texture entries, then compare source entry sizes and byte hashes against this probe. No speculative decryption, guessed texture replacement, or partial DDS use is authorized.

## PHASE321 correction — WESYS size-field semantics remain open

PHASE321 established that the first WESYS size field equals the whole extracted entry size minus 16 bytes for all 35 inspected FACE texture segments. For nonzero header offsets, that field exceeds the physical payload remaining after the header by exactly the header offset (4096 or 8192 bytes). Therefore the earlier `compressed_bytes` label must be read as a declared WESYS size field, not as a proven physical compressed-payload length. The 35 streams still do not reach zlib EOF; this arithmetic correction does not explain that condition or prove encryption/corruption. See [PHASE321](PHASE321_DT_CPK_FACE_WESYS_SIZE_FIELD_PHYSICAL_PAYLOAD_AUDIT.md).
