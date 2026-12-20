# PHASE307 — DT CPK FACE v19 Pointer Count, Stride, and Bounds Audit

## Scope and source samples

Read-only mathematical audit of the 12 candidate targets from the four section-1 records in the two strictly decoded FACE-high models:

- CPK 068 / player 3214; source model SHA-256: \`5bbc7aaff076ae515dc085ae2e0cac837860a569709171c2f73b03647758e677\`.
- CPK 094 / player 881; source model SHA-256: \`b5c2ea8ce6a703d79b149a654977a62085ab8051932e6462840237227a03dcb9\`.

Both WESYS streams reach zlib EOF and decode to exactly 188,848 bytes. The section-1 header at \`0xAF4\` declares four records of 20 bytes at \`0xB00\`. The candidate base at \`0x270\` is \`0x7F0\`. All 12 candidate targets are in-bounds and their offsets match across both samples.

## Pointer order and nearest-target windows

The next-pointer distances below are only arithmetic windows. They are not declared buffer lengths, because no independent end pointer or count field has yet been tied to these targets.

| Target | Start | Next target | Distance |
|---|---:|---:|---:|
| C0 | 0x084C | C1 0x08A0 | 84 bytes |
| C1 | 0x08A0 | C2 0x08F0 | 80 bytes |
| C2 | 0x08F0 | C3 0x0940 | 80 bytes |
| C3 | 0x0940 | A0 0x0990 | 80 bytes |
| A0 | 0x0990 | B0 0x0A40 | 176 bytes |
| B0 | 0x0A40 | A1 0x0A64 | 36 bytes |
| A1 | 0x0A64 | B1 0x0AD8 | 116 bytes |
| B1 | 0x0AD8 | A2 0x0AFC | 36 bytes |
| A2 | 0x0AFC | B2 0x0B70 | 116 bytes |
| B2 | 0x0B70 | A3 0x0B94 | 36 bytes |
| A3 | 0x0B94 | B3 0x0C44 | 176 bytes |
| B3 | 0x0C44 | — | no next-target bound |

The distances do not form one common stride. For example, A windows are 176, 116, 116, and 176 bytes; B windows before B3 are 36 bytes each; C windows are 84, 80, 80, and 80 bytes. The last B3 target has no safe end bound from this pointer set.

## Candidate C: exact tiling candidate, not a proven record layout

The C pointers are \`0x84C, 0x8A0, 0x8F0, 0x940\`. Their nearest-target gaps are 84, 80, 80, and 80 bytes (the last ends at A0, \`0x990\`).

A mathematically uniform alternative partition exists if the first C target is advanced by four bytes:

- start: \`0x850\`;
- four blocks;
- 80 bytes per block;
- 20 big-endian float32 values per block;
- final exclusive end: \`0x990\`.

All four blocks contain 20 finite float32 values and exactly tile the 320-byte interval in both models. This is a repeatable arithmetic candidate. However, the four-byte prefix at \`0x84C\` has not been identified as a header, and the same 80-byte block can be partitioned as 5 × 16-byte, 4 × 20-byte, 2 × 40-byte, or 1 × 80-byte records. No independent count or stride field selects one interpretation. Therefore, this does not prove a vertex count, vector width, matrix layout, or attribute semantic.

## Candidate B1 and section-1 header overlap

B1 begins at \`0xAD8\`. The known section-1 header begins at \`0xAF4\`, so only 28 bytes remain before that header:

- bounded pre-header bytes: \`0xAD8–0xAF3\` = 28 bytes = 14 big-endian u16 values;
- observed values: \`0, 0, 0, 0, 9, 3, 4, 7, 1, 2, 8, 0, 5, 6\`;
- the following eight bytes \`0xAF4–0xAFB\` are the section-1 marker and count words, not part of a B1 buffer.

A2 points to \`0xAFC\`, exactly the section-1 record-width word (20) in the same 12-byte header. Thus B1's 36-byte nearest-target window crosses into a known root header, and A2 is itself inside that header. These two pointers cannot be treated as independent geometry-buffer starts. The 14 u16 values before the header are not enough to establish an index count, topology, or valid index range because no associated vertex count has been proven.

## Count, stride, and bounds result

- Strict decode: 2/2 complete samples.
- Payload bounds: 12/12 candidate target starts in-bounds in both samples.
- Candidate C alternative tiling: 4 × 80-byte blocks, 20 finite float32 values each, passes in both samples.
- Candidate B1: 28 bytes before the known section-1 header; its following eight bytes overlap that header.
- Candidate A2: points into the section-1 header at the record-width field.
- Candidate B3: no end bound from the current target set.
- No unique count/stride is selected by independent metadata.
- No vertex count exists yet to validate the candidate u16 values as indices.
- Only two complete FACE-high models currently satisfy the strict decode and section-1 grammar.

## Full sampled FACE-high scan and reproducibility

The new audit script was run against all 29 extracted `face_high_x360.model` files in the available FACE CPK probe artifact:

- 29 model files discovered.
- 2 strictly decoded and accepted by the exact section-1 grammar.
- 27 rejected as unsupported/incomplete by the strict byte-zero WESYS/EOF/size checks; no partial output was promoted to a complete sample.
- Both accepted models have the same 12 target offsets and the same B1/A2 header overlap.
- Candidate C's alternative 4 × 80-byte finite-float partition passes in 2/2 accepted models.

Decoded payload SHA-256 values:
- player 3214: `7b15af4c06c7a4dd0bfe10a71adac5763978edc4f72a83a2a4a12b3f4e07e2a1`.
- player 881: `7fda26bc86b63a8c88f515e7b2c56b35068582429eb8d8a3845bc3b76f427f79`.

The six regression tests pass locally, including strict wrapper validation, compressed-size rejection, section-1 target resolution, candidate C tiling, header-overlap reporting, out-of-bounds rejection, and mixed complete/rejected workflow reporting. GitHub Actions execution for this phase has not yet been observed, so this is not labelled CI-verified.

## Implementation gate

Added a read-only audit script and six regression tests. The script validates the wrapper, exact decoded size, section-1 header/count/record width, candidate base, all target bounds, nearest-target windows, C's alternative 80-byte tiling, and the B1/A2 root-header overlap. It deliberately reports incomplete/unsupported samples rather than treating partial WESYS streams as valid geometry.

This phase does not authorize a geometry decoder or GLB export. The next implementation step requires an independently verified buffer-end/count source and a cross-checkable vertex/index relationship. Original model and CPK assets remain unchanged. PR #3 remains untouched and unmerged.


## PHASE308 refinement to Candidate C window boundaries

PHASE308 cross-referenced the section-4 records against the C targets and refines the alternative partition above. The four section-1 C targets themselves each begin an 80-byte window containing 20 finite big-endian float32 values:

- C0: 0x084C–0x089B
- C1: 0x08A0–0x08EF
- C2: 0x08F0–0x093F
- C3: 0x0940–0x098F

The inter-window gaps are 4, 0, and 0 bytes. Section-4 field 1 points to 0x085C, 0x086C, 0x087C, and 0x088C, exactly four contiguous 16-byte windows at C0 + 16, +32, +48, and +64. This direct cross-reference supports retaining 0x084C as the C0 window start; the earlier 0x0850 shifted partition is not adopted as the record boundary. See PHASE308 for the full section-4/5/6 crosswalk. No geometry semantic is inferred.
