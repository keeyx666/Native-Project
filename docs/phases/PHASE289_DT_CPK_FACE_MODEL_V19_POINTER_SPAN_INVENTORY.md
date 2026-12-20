# PHASE289 — DT CPK FACE MODEL v19 Pointer-Span and Geometry-Candidate Inventory

## Scope and safety boundary

Read-only byte inventory of the two complete FACE model v19 streams available in the PHASE286 probe artifact: player 3214 (CPK 068) and player 881 (CPK 094). This phase validates candidate pointer values, their bounds, sorted interval spans, and selected byte-range signatures. It does not assign geometry semantics, infer vertex layouts, or map DIF records.

Body Global is out of scope. Original CPK, XML, DIF, MODEL, MTL, and DDS files remain unchanged. No GLB export is performed.

## Source and decode validation

Source: GitHub Actions artifact `keeyx-face-cpk-probe`, ID `17340265341`, workflow run `50562796514`.

Both files use the observed 16-byte WESYS wrapper:
- bytes 0–3: wrapper prefix `01 10 01 57`;
- bytes 4–7: ASCII `WESYS`;
- bytes 8–11: big-endian compressed byte count;
- bytes 12–15: big-endian decoded byte count;
- zlib stream begins at byte 16.

| Sample | File bytes | Declared compressed bytes | Declared decoded bytes | Actual decoded bytes | zlib EOF | Model |
|---|---:|---:|---:|---:|---|---|
| 3214 / CPK 068 | 129,510 | 129,494 | 188,848 | 188,848 | true | `MODEL` v19 |
| 881 / CPK 094 | 132,173 | 132,157 | 188,848 | 188,848 | true | `MODEL` v19 |

The wrapper sizes reconcile exactly for both samples. Both decoded payloads are 188,848 bytes (`0x2E1B0`). The common header prefix through byte `0x27` is byte-identical.

## Header pointer candidates

Ten big-endian words at offsets `0x28–0x4C` contain in-bounds values in both samples. They are retained as observed pointer candidates, not assigned section names:

| Pointer word offset | 3214 value | 881 value | Bounds |
|---|---:|---:|---|
| `0x28` | `0x00000ADC` | `0x00000ADC` | in bounds |
| `0x2C` | `0x0002DB28` | `0x0002DB28` | in bounds |
| `0x30` | `0x0002DBC8` | `0x0002DBB8` | in bounds |
| `0x34` | `0x0002DC7C` | `0x0002DC6C` | in bounds |
| `0x38` | `0x0002DE08` | `0x0002DE08` | in bounds |
| `0x3C` | `0x0002E0D8` | `0x0002E0D8` | in bounds |
| `0x40` | `0x0002E154` | `0x0002E154` | in bounds |
| `0x44` | `0x0002E12C` | `0x0002E12C` | in bounds |
| `0x48` | `0x0002E138` | `0x0002E138` | in bounds |
| `0x4C` | `0x0002E144` | `0x0002E144` | in bounds |

All ten values are below the decoded payload length. Their stored order is not monotonic: the last four pointer words point to locations before the value at `0x40`. Therefore a parser must not assume that the raw directory is a sequential list of adjacent section starts.

## Sorted candidate spans

For bounded inspection only, the unique pointer values were sorted and the next pointer (or decoded EOF) used as a provisional interval end. These are candidate spans, not proven section boundaries:

| Candidate interval | 3214 bytes | 881 bytes | Observation |
|---|---:|---:|---|
| `0x0ADC → 0x2DB28` | 184,396 | 184,396 | same start/end |
| `0x2DB28 → next pointer` | 160 | 144 | player-dependent |
| next pointer → next pointer | 180 | 180 | same length |
| next pointer → `0x2DE08` | 396 | 412 | player-dependent |
| `0x2DE08 → 0x2E0D8` | 720 | 720 | same span |
| `0x2E0D8 → 0x2E12C` | 84 | 84 | same span |
| `0x2E12C → 0x2E138` | 12 | 12 | same span |
| `0x2E138 → 0x2E144` | 12 | 12 | same span |
| `0x2E144 → 0x2E154` | 16 | 16 | same span |
| `0x2E154 → EOF (0x2E1B0)` | 92 | 92 | same tail length |

The pointer values and intervals were checked against both actual decoded byte arrays. No pointer falls outside the decoded payload. Player-dependent span lengths occur in the regions beginning at `0x2DB28` and after the next pointer, so any future parser must read per-sample boundaries rather than hard-code one model's interval sizes.

## Content observations without semantic assignment

- The large candidate span `0x0ADC–0x2DB28` has identical bounds in both samples but different bytes.
- The smaller spans contain mixed binary and NUL-terminated text. Material-name strings occur in the tail regions; this is consistent with the independently recovered material-name list but does not prove that each candidate span is a standalone material section.
- The final 92-byte tail is bounded identically in both samples and contains differing float-like byte patterns. It is not classified as geometry, bounds, transforms, or any other semantic structure.
- No vertex count, index count, vertex stride, attribute layout, or mesh-to-buffer range is yet established from these pointer spans.

## Validation outcome

- Strict WESYS wrapper and zlib EOF: **PASS**, 2/2.
- Declared versus actual decoded length: **PASS**, 2/2.
- MODEL magic/version: **PASS**, 2/2.
- Ten candidate pointer words in bounds: **PASS**, 20/20 values.
- Candidate span construction reaches decoded EOF without overlap after sorting: **PASS**, 2/2.
- Geometry section labels and vertex/index stride/count: **NOT PROVEN**.
- DIF-to-model semantic pairing: **NOT PROVEN**.
- Original asset modification: **NONE**.
- GLB export: **BLOCKED**.
- Branch: `main`; PR #3 remains unmerged.

## Next gate

PHASE290 should examine the descriptor records near the header and the candidate payload spans together. A geometry claim requires independently validated record grammar, count/stride arithmetic, and in-bounds buffer ranges. Cross-sample tests must confirm the same grammar while allowing player-specific values and lengths. The DIF comparison remains a separate gate and must not be inferred from numerical proximity.
