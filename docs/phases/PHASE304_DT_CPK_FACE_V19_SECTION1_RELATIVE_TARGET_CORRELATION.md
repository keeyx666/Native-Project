# PHASE304 — DT CPK FACE v19 Section-1 Relative Target Correlation

## Scope

Read-only byte audit of the four 20-byte records in root section 1 for the two complete FACE-high model payloads (CPK 068/player 3214 and CPK 094/player 881). The goal is to resolve candidate relative offsets against the same in-payload base and compare the pointed-to bytes. No field is named as a vertex, index, normal, or transform without independent proof.

## Confirmed decode and directory context

Both samples strictly decode to 188,848 bytes with zlib EOF. The root directory has 11 section pointers. Section 1 has four records of 20 bytes at `0xB00–0xB4F` in both payloads. All four records are byte-identical between the two samples.

The big-endian word at `0x270` is `0x7F0` in both samples. Section-1 record offsets are tested relative to this common in-payload base. This base relationship is a candidate pointer rule supported by the exact targets and payload contents; field semantics remain unknown.

## Raw section-1 records and resolved targets

Each record contains five big-endian 32-bit words:

| Record | Raw words |
|---:|---|
| 0 | `1, 0x1A0, 0x250, 0, 0x5C` |
| 1 | `1, 0x274, 0x2E8, 0, 0xB0` |
| 2 | `1, 0x30C, 0x380, 0, 0x100` |
| 3 | `1, 0x3A4, 0x454, 0, 0x150` |

Adding the three non-zero relative fields to candidate base `0x7F0` gives:

| Record | Target A | Target B | Target C |
|---:|---:|---:|---:|
| 0 | 0x990 | 0xA40 | 0x84C |
| 1 | 0xA64 | 0xAD8 | 0x8A0 |
| 2 | 0xAFC | 0xB70 | 0x8F0 |
| 3 | 0xB94 | 0xC44 | 0x940 |

All 12 targets are in-bounds in both decoded payloads. Their first 16 bytes are readable at each target. The target contents are identical between the two samples at some shared structural regions and player-dependent at others. In particular, the bytes at targets A and C include player-specific numeric data, while target B includes recurring structured data and 16-bit-looking sequences.

## Target-spacing observations

The three target columns form separate increasing sequences:

- A: 0x990 → 0xA64 → 0xAFC → 0xB94
- B: 0xA40 → 0xAD8 → 0xB70 → 0xC44
- C: 0x84C → 0x8A0 → 0x8F0 → 0x940

Their step sizes are not constant across all records. No byte-span length can safely be inferred from the next target alone because the three sequences interleave and the underlying section boundaries are not yet proven.

## What this establishes

- Section 1 contains four stable 20-byte records in both complete samples.
- The candidate base word at 0x270 is 0x7F0 in both samples.
- Three relative fields per record resolve to 12 in-bounds payload locations using that base.
- The four records and candidate targets are reproducible across both complete FACE samples.

## What remains unproven

This phase does not establish:
- the semantic names or types of the five record fields;
- that target A is a vertex buffer;
- that target B is an index buffer;
- that target C is a normal, transform, or skinning buffer;
- vertex count, index count, stride, component format, or topology;
- mesh-to-material assignment.

## Outcome

Section-1 pointer arithmetic is now a reproducible candidate map for the two complete FACE samples. This narrows the geometry investigation to three interleaved target families but does not yet provide a safe geometry decoder. Original assets unchanged; CI not run (local byte-level audit only). GLB export remains **BLOCKED**. PR #3 untouched and unmerged.
