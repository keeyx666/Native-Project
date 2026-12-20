# PHASE306 — DT CPK FACE v19 Section-1 Target Payload Byte Classification

## Scope and samples

Re-opened the original extracted model files and independently decompressed the WESYS streams for CPK 068/player 3214 and CPK 094/player 881. Both produce exactly 188,848 decoded bytes and reach zlib EOF. The analysis is restricted to the 12 candidate targets resolved from the four 20-byte section-1 records using the common candidate base 0x7F0.

## Section-1 record verification

The section-1 array header is at 0xAF4 and its four 20-byte records begin at 0xB00. The four records match byte-for-byte between both models:

- record 0: (1, 0x1A0, 0x250, 0, 0x5C)
- record 1: (1, 0x274, 0x2E8, 0, 0xB0)
- record 2: (1, 0x30C, 0x380, 0, 0x100)
- record 3: (1, 0x3A4, 0x454, 0, 0x150)

The candidate base word at 0x270 is 0x7F0 in both samples. Applying that base to the three non-zero relative fields yields the 12 targets documented in PHASE304. All 12 target starts and the inspected 64-byte windows are within both decoded payloads.

## Target byte classification

| Record | Candidate A | Candidate B | Candidate C |
|---:|---:|---:|---:|
| 0 | 0x990 | 0xA40 | 0x84C |
| 1 | 0xA64 | 0xAD8 | 0x8A0 |
| 2 | 0xAFC | 0xB70 | 0x8F0 |
| 3 | 0xB94 | 0xC44 | 0x940 |

Direct inspection shows three different byte-pattern families:

1. **A targets** contain aligned 32-bit values that decode as finite big-endian float32 values over the inspected windows. Many values vary between player 3214 and player 881. This is consistent with numeric model data, but does not identify a particular attribute or record stride.
2. **B targets** begin with recurring constants and contain many 16-bit-sized values. At 0xA40, for example, the sequence after the leading constants is represented as big-endian 16-bit values. This is a candidate packed-integer/index-like region, but no index topology or mesh association has been established.
3. **C targets** contain recurring finite float32-looking values, including repeated 1.0 and -1.0 constants, mixed with player-dependent numeric values and zero words. The pattern is consistent with structured numeric data, but does not establish whether these are normals, tangents, UVs, transforms, or another stream.

The same broad byte-pattern families occur at corresponding targets in both models. Player-specific numeric values differ, while many constants and structural bytes remain shared.

## Bounds and reproducibility

- 12/12 target starts resolve inside the 188,848-byte decoded payload.
- 12/12 64-byte inspection windows are in-bounds.
- Section-1 records and candidate base are identical across both samples.
- Candidate A/B/C offsets are identical across both samples.
- Target contents show both shared structural constants and player-dependent data.
- No candidate region was modified or normalized.

## Geometry interpretation gate

This phase strengthens the distinction between three payload families but does not prove vertex/index semantics. Specifically, it does not establish:
- a vertex count or stride for candidate A or C;
- the integer width, signedness, or topology of candidate B;
- whether A, B, and C belong to one mesh or to separate structures;
- mesh-to-material mapping;
- skin weights, bone indices, normals, UVs, or tangent layout.

A valid geometry decoder still requires count/stride arithmetic that exactly tiles bounded spans, index-range checks, and consistency across further complete FACE models. The current evidence population remains two complete face-high models.

## Outcome

Section-1 pointer targets are now classified by their observed byte patterns, not by guessed semantic names. The strongest current hypothesis is that the A/C targets are structured float-like numeric data and B contains packed integer data; that hypothesis is not yet sufficient for GLB conversion.

Original assets unchanged. CI not run (local byte-level audit only). GLB export remains **BLOCKED**. PR #3 untouched and unmerged.
