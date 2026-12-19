# PHASE222 — X360 Face Parser Failure Root Cause: Endian Mismatch

## Scope

Read-only follow-up comparing the six recovered historical face/hair binaries (players 100117, 100140, 100148) with face models 3214 and 881. Source binaries came from the retained GitHub Actions artifacts:
- historical six-model set: artifact 17178191309
- 29-face CPK extraction set: artifact 17293221323

## Confirmed result

The reference parser failure for IDs 3214 and 881 occurs before mesh, bone, or material parsing.

The parser source `the4chancup/pes-model-blender/pes-model/ModelFile.py` uses little-endian unpacking in its initial model header and record-array reader:
- `parseSections()`: `unpack('< 5s 3x', ...)` and `unpack('< I HH II', ...)`
- `RecordArray.parse()`: `unpack('< 3I', toc)`

The X360 sample decoded headers are big-endian. For both 3214 and 881:
- model magic: `MODEL\0\0\0`
- section-array relative offset: 16 (big-endian)
- format version: 19 (big-endian)
- section-array header: offset 12, count 11, record size 4 (big-endian)
- little-endian interpretation of section-array offset: 268435456, which points far outside the 188,848-byte decoded buffer.

The parser then tries to read its initial 12-byte section-array record at the invalid offset and raises `InvalidModel('Unexpected end of record')`. This exactly matches the captured traceback: `readModelBuffer → parseSections → StructArray.parse → RecordArray.parse → BufferStream.read`.

## Structural comparison

The six historical binaries and the two newer binaries all:
- use the same 16-byte WESYS-style outer wrapper;
- have a valid zlib stream reaching EOF;
- match the declared uncompressed length;
- decode to `MODEL\0\0\0`;
- expose an 11-entry section array with 4-byte section pointers when interpreted big-endian;
- have section records 0–7, 9, and 10 within decoded-buffer bounds.

Section 8 is represented as an empty/zero-offset record-array variant in the samples. It must be handled deliberately by a future format-aware reader; do not silently reinterpret it as corruption.

The newer IDs 3214 and 881 have 40 bone-name pointer records in section 5, while the historical face samples have 38. Their top-level and section layouts otherwise follow the same observed structure. This is a concrete structural difference, not evidence of damage.

## Correct interpretation

The earlier `Unexpected end of record` result is a parser compatibility failure caused by the reference parser's little-endian assumptions when given these big-endian X360 model payloads. It is not evidence that the WESYS decompression failed or that the source face model is truncated.

This finding does not yet prove that every nested record, float array, vertex buffer, index buffer, bone matrix, or material pointer is correctly interpreted under a big-endian decoder. A full endian-aware parser is still required.

## Next safe technical gate

1. Build a separate read-only X360 structural reader with explicit big-endian decoding for the verified header and record-array structures.
2. Validate nested section 0/1/4/5/6 records and all relative offsets against the six known-good binaries.
3. Apply the same reader to 3214 and 881; report each nested record boundary and any unsupported/ambiguous structure.
4. Keep the PC reference parser unchanged; do not globally byte-swap files or mutate source assets.
5. Only after complete record and mesh validation, proceed to geometry/material/texture/skeleton interpretation and GLB export.

## Scope and preservation

- Diagnostic/documentation only.
- No production decoder or Android source changed.
- No model was exported to GLB or registered to a player.
- No APK, UI, player registry, or `.Xsave` changed.
