# PHASE327 — DT CPK FACE DIF Known Eye/Mouth Offset Crosscheck

## Scope and safeguards

FACE-only, read-only audit of the 29 per-player face.xml DIF payloads in keeyx-face-cpk-probe.zip. This phase cross-references the X360 FACE v5 bytes with an independent PES Face Modifier implementation that reads and writes eye and mouth placement fields.

- Body Global is excluded.
- No source CPK, XML, DIF, MODEL, MTL, or DDS bytes were changed.
- No byte-order conversion, prefix repair, or model-stream recovery was attempted.
- No production decoder, runtime path, or GLB asset was changed.
- The external implementation is treated as independent format evidence, not as proof that its host-endian behavior applies to X360.

## Independent reference

The public leus/PesFacemod implementation checks for FACE magic and accesses these fixed offsets in PesFacemod.py:

| Offset | External implementation behavior |
|---:|---|
| 0x08 | Reads a three-float eye-diameter/scale vector; export writes the right-eye diameter here |
| 0x10 | Export writes a second eye-diameter vector here; this write overlaps the preceding 12-byte range by four bytes |
| 0x3C | Reads/writes a three-float mouth position when the oral model is absent |
| 0x150 | Reads/writes a three-float right-eye position |
| 0x160 | Reads/writes a three-float left-eye position |

The importer reads the eye scale from 0x08, mouth position from 0x3C, and eye positions from 0x150/0x160. Its Python struct format is 3f without an explicit endian prefix, so its behavior follows the host's native byte order. It does not validate the X360 WESYS wrapper, DIF version, or a 960-byte payload length.

References:
- https://github.com/leus/PesFacemod/blob/master/PesFacemod/PesFacemod.py
- https://github.com/the4chancup/pes-fmdl-blender/issues/1 — community discussion describes face_diff.bin as data used for unique eye/mouth placement.

This is a fixed-offset implementation reference, not an official Konami format specification.

## X360 FACE v5 population and validation

The archived probe contains 29 face.xml entries. The strict XML wrapper and DIF checks accepted all 29:

- 29/29 XML wrappers reached zlib EOF and matched declared decoded lengths.
- 29/29 embedded DIF payloads are exactly 960 bytes.
- 29/29 have FACE magic and big-endian version 5.
- 29/29 contain 33 records at 0xF0, each 16 bytes: three finite big-endian float32 values followed by a zero uint32.
- No sample was rejected by this phase's DIF checks.

## Offset-to-record crosswalk

The two external eye-position offsets land exactly on repeated-record boundaries:

- (0x150 - 0x0F0) / 16 = 6
- (0x160 - 0x0F0) / 16 = 7

For all 29 samples:

- 0x150 equals the first three big-endian float32 values of repeated record slot 6.
- 0x160 equals the first three big-endian float32 values of repeated record slot 7.
- The trailing uint32 at each corresponding record remains zero.
- Both slots vary across all 29 players.

This is a direct offset/layout cross-reference to the independent right-eye and left-eye position fields. It is materially stronger than the earlier 33-record-count coincidence with the 33-entry face bone palette.

## Big-endian versus native little-endian interpretation

The X360 payload's big-endian interpretation is coherent across all 29 samples:

| Candidate field | Offset | Big-endian component range | Unique triplets |
|---|---:|---:|---:|
| Eye scale | 0x08 | 0.90 to 1.1167403 | 13 |
| Mouth position | 0x3C | -0.0179563 to 0.0173473 | 27 |
| Right-eye position | 0x150 | -0.0195443 to 0.0137330 | 29 |
| Left-eye position | 0x160 | -0.0188201 to 0.0132657 | 29 |

At 0x08, all three big-endian components are equal in 29/29 samples. Reading the same offsets as little-endian produces large-magnitude outliers in multiple components and does not preserve the compact ranges seen in the established big-endian record table. The X360 sample therefore supports big-endian float32 interpretation; the external PC tool's native-endian reads/writes must not be copied verbatim.

The external source's 0x10 eye-diameter write overlaps the 0x08 12-byte range and its importer does not read 0x10 separately. This phase does not attempt to resolve that implementation quirk or assign a second scale field.

## Revised interpretation

1. The external implementation independently identifies 0x3C, 0x150, and 0x160 as mouth and eye-position fields.
2. X360 FACE v5 confirms that the right- and left-eye offsets are repeated-record slots 6 and 7 in the 33-record block.
3. The 33-record block must not be treated as a 33-bone table based only on its count matching the face mesh palette. At least two slots align with eye-placement fields instead.
4. The other 31 repeated records remain semantically unknown. No broad “33 facial bones” or “33 morph targets” interpretation is established.
5. 0x08 is a strong eye-scale candidate based on the external implementation and the equal-component big-endian values, but exact runtime use on X360 still needs independent validation.

## Gate status

- 29/29 DIF v5 payloads structurally accepted: PASS.
- Big-endian float32 interpretation for X360 sample: SUPPORTED.
- Mouth-position candidate at 0x3C: INDEPENDENTLY CROSS-REFERENCED.
- Right-eye position at 0x150 / record slot 6: INDEPENDENTLY CROSS-REFERENCED.
- Left-eye position at 0x160 / record slot 7: INDEPENDENTLY CROSS-REFERENCED.
- Eye-scale candidate at 0x08: STRONGLY SUPPORTED; X360 runtime use NOT YET PROVEN.
- Remaining 31 repeated-record semantics: UNKNOWN.
- Production DIF decoder use: NOT AUTHORIZED.
- GLB export: BLOCKED pending remaining DIF semantics, matrix/hierarchy proof, deformation validation, and final material/visual validation.
- Original source assets: UNCHANGED.
- PR #3: untouched and unmerged.

## Reproducibility

Added:
- tools/pes_model/dt_cpk_face_dif_known_eye_mouth_offset_audit.py
- tools/pes_model/tests/test_dt_cpk_face_dif_known_eye_mouth_offset_audit.py
- .github/workflows/face-dif-known-eye-mouth-offset-tests.yml

The read-only probe against the archived 29-player extraction accepted 29 DIF payloads and rejected zero. The four synthetic regression tests passed in GitHub Actions workflow run #1 (run ID 50573898118): success. These unit tests validate wrapper handling, record-slot alignment, version rejection, and zero-tail enforcement; they do not constitute a game-runtime test.

## Next gate

Continue FACE-only investigation of the remaining 31 records and the X360-specific eye-scale/mouth coordinate conventions. Seek a second independent implementation or original X360 runtime evidence before assigning additional field names. Preserve the exact big-endian source bytes and do not use the PC tool's little-endian writes on X360 assets.
