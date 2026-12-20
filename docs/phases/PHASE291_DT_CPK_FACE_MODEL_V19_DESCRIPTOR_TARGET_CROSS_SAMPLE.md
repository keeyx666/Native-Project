# PHASE291 — DT CPK FACE MODEL v19 Descriptor-Target Cross-Sample Verification

## Scope

FACE-only, read-only continuation of PHASE290. This phase rechecks the four descriptor targets in both complete model payloads available in the PHASE286 artifact. No Body Global data, asset edits, parser implementation, or GLB export.

## Samples and decode boundary

- CPK 068 / player 3214 / `face_high_x360.model`
- CPK 094 / player 881 / `face_high_x360.model`

Both source wrappers were decompressed from byte offset 16 using zlib. Both streams reached zlib EOF and produced a 188,848-byte (`0x2E1B0`) payload beginning with `MODE`. The PHASE286 inventory reports only these two complete WESYS model streams among the 29 FACE high-model candidates; therefore this is a two-sample comparison, not broad population validation.

## Descriptor directory

The big-endian words at offsets 0x50–0x6C are identical in both samples:

| Header offset | Value |
|---|---:|
| 0x50 | 0x0C |
| 0x54 | 0x05 |
| 0x58 | 0x04 |
| 0x5C | 0x20 |
| 0x60 | 0x210 |
| 0x64 | 0x22C |
| 0x68 | 0x248 |
| 0x6C | 0x264 |

All four directory targets are within the decoded payload and 4-byte aligned.

## Target records

The 28 bytes beginning at each target are byte-identical between player 3214 and player 881. The observed big-endian 32-bit words are:

| Target | Words at target, in order |
|---|---|
| 0x210 | 0x07, 0x01, 0x8C0, 0x07, 0x01, 0x8F0, 0x07 |
| 0x22C | 0x01, 0x920, 0x07, 0x01, 0x950, 0x07, 0x01 |
| 0x248 | 0x980, 0x07, 0x01, 0x9B0, 0x07, 0x01, 0x10 |
| 0x264 | 0x01, 0x0C, 0x02, 0x7F0, 0x01, 0x21, 0x10 |

Notable repeated numeric sequence across the first three target regions:
`0x8C0, 0x8F0, 0x920, 0x950, 0x980, 0x9B0`.
Each successive value differs by 0x30. This regularity is observed in both payloads. It is not yet proof that these are byte offsets, vertex-buffer locations, or any particular geometry attribute stream.

The target starts are separated by 0x1C bytes (28 bytes). This establishes a fixed spacing between the four directory entries' target locations in these two samples. It does not prove that the records are a complete homogeneous array; the final target's seven-word pattern differs from the first three.

## Validation

- Both target directories resolve to four in-bounds offsets.
- All target offsets are 4-byte aligned.
- All 28-byte windows fit inside each decoded payload.
- The four 28-byte target windows match byte-for-byte between the two samples.
- The repeating 0x30 numeric progression appears in both samples.
- No target field has been assigned a semantic name.
- No vertex/index counts, component formats, vertex stride, mesh ranges, or geometry-buffer mapping have been established.

## Decision

The descriptor directory and its four target windows are now cross-sample reproducible for the two complete models. This is a bounded structural invariant, not a decoded geometry schema. The next step must correlate the 0x8C0–0x9B0 values against actual payload regions and independent complete FACE models before treating them as offsets or counts.

Original assets remain unchanged. CI was not run for this documentation-only phase. GLB export remains **BLOCKED**. PR #3 remains untouched and unmerged.
