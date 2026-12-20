# PHASE292 — DT CPK FACE v19 Repeated 0x30-Stride Target Correlation

## Scope and evidence boundary

FACE-only, read-only correlation of the six values referenced by the descriptor records documented in PHASE291. Samples: CPK 068/player 3214 and CPK 094/player 881. Both wrappers decode to 188,848 bytes with zlib EOF. Only two complete FACE model streams are currently available in this probe, so findings are limited to these two samples.

## Exact target resolution

The descriptor words resolve to the following six in-payload offsets in both samples:

`0x8C0, 0x8F0, 0x920, 0x950, 0x980, 0x9B0`

The difference between each adjacent offset is exactly `0x30` (48 decimal). The six 48-byte windows therefore tile the bounded range `[0x8C0, 0x9E0)` with no gaps or overlap:

| Window | Start | End (exclusive) | Length |
|---|---:|---:|---:|
| 1 | 0x8C0 | 0x8F0 | 0x30 |
| 2 | 0x8F0 | 0x920 | 0x30 |
| 3 | 0x920 | 0x950 | 0x30 |
| 4 | 0x950 | 0x980 | 0x30 |
| 5 | 0x980 | 0x9B0 | 0x30 |
| 6 | 0x9B0 | 0x9E0 | 0x30 |

All six windows are in-bounds in both decoded payloads.

## Payload correlation

At each target, the payload contains non-identical bytes between the two player samples. The values are not literal copies of the descriptor words: the descriptor values resolve to regions containing changing binary data. The first bytes of the windows repeatedly include IEEE-754-looking big-endian float patterns and zero-valued words. This is consistent with structured numeric data, but does not by itself prove a vertex-record interpretation.

The six target starts and their 48-byte spacing are identical between samples. The content differs at player-dependent positions, as expected for model-specific data. This distinguishes the descriptor directory (shared) from the referenced payload content (variable).

A further target value `0x7F0` appears in the final descriptor record at 0x270. Its referenced bytes are in-bounds, but this phase does not classify that region or combine it with the six-window sequence.

## What is proven

- Six referenced starts are identical in both complete samples.
- Their adjacent spacing is exactly 48 bytes.
- The six 48-byte windows form a contiguous 288-byte range from 0x8C0 through 0x9DF.
- Each window is in-bounds in both payloads.
- Window content is player-dependent; the directory values themselves are shared.
- The candidate 48-byte stride is a byte-spacing observation only.

## What is not proven

No semantic interpretation is assigned to the six windows. In particular, this audit does not establish:
- that the windows are vertices or vertex records;
- that 48 bytes is a vertex stride;
- attribute count, order, type, or normalization;
- whether the windows are one array or six independent records;
- index data, topology, vertex count, or mesh association;
- whether the 0x7F0 target is related to these six windows.

## Decision

The `0x30` spacing is now correlated to six real, bounded payload windows in both complete samples. It is a reproducible structural fact, not yet a geometry schema. Next work must identify surrounding region boundaries and test the same descriptor-to-payload relationship on additional independently complete FACE models. No decoder or GLB export is authorized.

Original assets unchanged. CI not run (documentation-only audit). GLB export remains **BLOCKED**. PR #3 untouched and unmerged.
