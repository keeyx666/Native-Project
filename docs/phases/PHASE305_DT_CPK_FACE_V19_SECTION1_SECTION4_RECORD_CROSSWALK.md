# PHASE305 — DT CPK FACE v19 Section-1 and Section-4 Record Crosswalk

## Scope

Direct byte-level comparison of the two complete FACE-high v19 payloads (CPK 068/player 3214 and CPK 094/player 881). Re-read the root directory, all four section-1 records, all four section-4 records, and their candidate relative targets. This is a structural crosswalk only; it does not label any target as vertex/index/normal data.

## Strict decode

Both 16-byte WESYS wrappers and zlib streams validate:
- decoded payload: 188,848 bytes (`0x2E1B0`);
- zlib EOF: true;
- MODEL magic: present.

## Section-1 records

Section 1 resolves to four records of 20 bytes at `0xB00–0xB4F`. The four records are byte-identical between both players:

| Record | Five big-endian words |
|---:|---|
| 0 | `1, 0x1A0, 0x250, 0, 0x5C` |
| 1 | `1, 0x274, 0x2E8, 0, 0xB0` |
| 2 | `1, 0x30C, 0x380, 0, 0x100` |
| 3 | `1, 0x3A4, 0x454, 0, 0x150` |

Using `0x7F0` as a candidate base for the three non-zero relative fields yields these in-bounds locations:

| Record | Target A | Target B | Target C |
|---:|---:|---:|---:|
| 0 | 0x990 | 0xA40 | 0x84C |
| 1 | 0xA64 | 0xAD8 | 0x8A0 |
| 2 | 0xAFC | 0xB70 | 0x8F0 |
| 3 | 0xB94 | 0xC44 | 0x940 |

The candidate target windows contain player-dependent binary values. Several aligned 32-bit values decode plausibly as finite float32 values, while the 0xA40/0xAD8/0xB70/0xC44 regions include many 16-bit-sized values. This is only a byte-pattern observation; it does not prove a float attribute array or an index buffer.

## Section-4 records

Section 4 contains four 24-byte records at:
- player 3214: `0x2DCA0–0x2DCFF`;
- player 881: `0x2DC90–0x2DCEF`.

Raw big-endian words:

| Record | Player 3214 | Player 881 |
|---:|---|---|
| 0 | `FFFD2E6C, 6C, AC, 468, 0, 15C` | `FFFD2E7C, 6C, AC, 478, 0, 16C` |
| 1 | `FFFD2E80, 7C, D8, 46C, 0, 168` | `FFFD2E90, 7C, E8, 47C, 0, 178` |
| 2 | `FFFD2E94, 8C, 104, 470, 0, 174` | `FFFD2EA4, 8C, 114, 480, 0, 184` |
| 3 | `FFFD2EA8, 9C, 130, 474, 0, 180` | `FFFD2EB8, 9C, 140, 484, 0, 190` |

The fourth word in each record is related to the per-player section-1 reference values: the player 881 values are exactly +0x10. Other words also vary by sample. The first word has the high bit set and must not be treated as an unsigned absolute file offset without a verified base rule.

## Cross-sample conclusions

- Section-1 records are byte-identical across the two samples.
- The candidate 0x7F0 base resolves 12 section-1 relative targets in-bounds.
- Section-4 record count and width match across samples.
- Section-4 record fourth words track the +0x10 sample delta in section-1 references.
- Section-4 records are not byte-identical; they contain sample-relative values.
- All reads and candidate target starts are within the 188,848-byte payload.

## Geometry gate

No vertex count, index count, stride, component type, topology, mesh range, or semantic attribute mapping has been proven. In particular, float-like values and 16-bit-like values are not enough to identify position and index buffers. The next phase must test candidate pointer bases and span boundaries against independent structural invariants before any geometry labels are assigned.

Original CPK/model assets unchanged. CI not run (local byte-level audit only). GLB export remains **BLOCKED**. PR #3 untouched and unmerged.
