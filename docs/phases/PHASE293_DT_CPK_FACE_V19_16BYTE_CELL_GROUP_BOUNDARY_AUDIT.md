# PHASE293 — DT CPK FACE v19 16-Byte Cell and 48-Byte Group Boundary Audit

## Scope

FACE-only, read-only byte-level follow-up to PHASE292. The two complete samples are CPK 068/player 3214 and CPK 094/player 881. The source model wrappers were decoded again locally; both zlib streams reached EOF and both decoded payloads are 188,848 bytes. No source asset was modified.

## Bounded region

The inspected region is `[0x7F0, 0x9E0)`:

- Start: 0x7F0
- End (exclusive): 0x9E0
- Total: 0x1F0 = 496 bytes
- Exact division: 31 × 16-byte cells
- Every cell begins on a 16-byte boundary.

The bytes at matching offsets differ between the two player samples in model-dependent float-like values, while recurring zero and IEEE-754-looking constants appear at aligned positions. The evidence is consistent with a fixed-width binary record region, but does not prove a particular field schema.

## Relationship to PHASE292 targets

The six descriptor-resolved starts from PHASE292 are:

`0x8C0, 0x8F0, 0x920, 0x950, 0x980, 0x9B0`.

Relative to 0x7F0, their cell indices are:

| Target | Relative byte offset | 16-byte cell index |
|---|---:|---:|
| 0x8C0 | 0xD0 | 13 |
| 0x8F0 | 0x100 | 16 |
| 0x920 | 0x130 | 19 |
| 0x950 | 0x160 | 22 |
| 0x980 | 0x190 | 25 |
| 0x9B0 | 0x1C0 | 28 |
| 0x9E0 (exclusive end) | 0x1F0 | 31 |

Therefore, each successive descriptor target advances by exactly three 16-byte cells, i.e. 48 bytes. The six 48-byte windows are contiguous and cover cells 13 through 30 without gaps or overlap. This independently expresses the PHASE292 0x30 spacing as a 3-cell grouping over a 16-byte-aligned region.

## Hex-level observations

At the six target windows, each 48-byte group consists of three consecutive 16-byte cells. Both samples show player-dependent payload bytes in these cells. The first three groups include recurring aligned constants such as `BF 80 00 00`, `3F 80 00 00`, and zero words alongside changing 32-bit values. Later groups contain more continuously varying 32-bit patterns. These observations are recorded as byte-pattern facts only; no float component is assigned a semantic attribute.

The inspected preceding portion from 0x7F0 to 0x8BF also follows the same 16-byte cell alignment. This shows the target region is embedded in a larger aligned span rather than beginning at the start of the observed 16-byte sequence.

## Validation matrix

| Check | Player 3214 | Player 881 |
|---|---|---|
| Strict wrapper/zlib decode | Pass | Pass |
| Decoded payload length | 188,848 | 188,848 |
| Region 0x7F0–0x9E0 in-bounds | Pass | Pass |
| Region length divisible by 16 | Pass | Pass |
| Six target starts 16-byte aligned | Pass | Pass |
| Six target starts every 3 cells | Pass | Pass |
| Six windows contiguous, no gap/overlap | Pass | Pass |
| Semantic field/geometry mapping | Not established | Not established |

## Interpretation boundary

This phase establishes a 31-cell, 16-byte-aligned byte region and the exact mapping of the six descriptor targets to every third cell boundary. It does **not** prove that:
- a 16-byte cell is a vector, vertex attribute, or any named data type;
- a 48-byte group is a vertex or vertex stride;
- cells 13–30 form one mesh buffer;
- the region contains positions, normals, tangents, UVs, or indices;
- a mesh count or topology can be derived from these bytes.

## Outcome

- The 0x30 target spacing is explained structurally as three 16-byte cells.
- Region bounds and arithmetic were verified locally against both decoded samples.
- Only two complete model samples support this cross-sample claim.
- Original assets unchanged.
- CI not run (documentation-only audit).
- GLB export remains **BLOCKED** pending independent sample coverage and proven geometry semantics.
- PR #3 untouched and unmerged.
