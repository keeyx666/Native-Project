# PHASE302 — DT CPK FACE WESYS Strict Inflate Recheck and Decoded-Length Deficit Matrix

## Scope

Directly re-opened and re-decoded all 29 `face_high_x360.model` binaries from the retained PHASE286 artifact. Tested the declared WESYS zlib payload at the actual wrapper boundary, compared actual output length with the declared decoded length, and tested alternate zlib window modes. FACE-only; no Body Global, source edits, synthetic repair, or GLB export.

## Strict re-decode results

| Result | Count |
|---|---:|
| zlib EOF + exact decoded length | 2 |
| zlib returns output but no EOF | 25 |
| zlib error | 2 |
| Total | 29 |

The two complete models remain player 3214 (CPK 068) and player 881 (CPK 094). The 25 partial streams expose MODEL magic but do not reach the zlib end marker. The two error streams fail with invalid DEFLATE block/code-length errors.

## Decoded-length deficit

For the 25 partial streams, declared decoded length minus actual decoded output ranges from 2,262 to 25,145 bytes. Most partial samples cluster around 7.3–7.8 KB short, while several are substantially shorter. This variation is inconsistent with one fixed number of missing decoded bytes across all entries.

Representative exact results:

| Player | Wrapper offset | Declared decoded | Actual decoded | Deficit |
|---:|---:|---:|---:|---:|
| 1080 | 0 | 199,872 | 197,105 | 2,767 |
| 1102 | 4,096 | 194,928 | 187,548 | 7,380 |
| 2120 | 8,192 | 199,872 | 176,516 | 23,356 |
| 2349 | 4,096 | 194,928 | 176,768 | 18,160 |
| 3214 | 0 | 188,848 | 188,848 | 0 |
| 881 | 0 | 188,848 | 188,848 | 0 |
| 63614 | 8,192 | 206,352 | 181,207 | 25,145 |
| 926 | 8,192 | 231,552 | 206,528 | 25,024 |

## Alternate zlib-mode test

For the representative partial stream and the full 29-entry set, zlib-wrapped mode (window bits 15) and auto zlib/gzip mode (47) produce the same partial output and do not reach EOF. Raw DEFLATE mode (-15) fails at the stream start. Gzip-only mode (31) rejects the zlib header. No alternate standard zlib framing mode repairs the incomplete streams.

The two complete samples pass the standard zlib mode and auto mode with identical decoded output. The wrapper's declared compressed-size arithmetic is unchanged by these tests.

## Interpretation

This is not a simple wrong-window-bits problem. For 25 entries the decoder consumes all available input and returns a valid prefix of MODEL data, but no stream end marker; two entries fail inside DEFLATE. The source-entry fidelity audit in PHASE298 confirms that these are the exact extracted CPK entry bytes. Therefore the current artifact cannot establish whether the source assets are themselves incomplete, use an undocumented outer transform, or require additional source bytes outside the extracted entry.

No attempt was made to append bytes, synthesize a DEFLATE trailer, patch Adler-32, or pad the decoded output. Such changes would create unverified model data and could corrupt geometry.

## Outcome

- All 29 FACE-high files re-decoded directly.
- Complete/partial/error counts reconfirmed: 2 / 25 / 2.
- Partial decoded-length deficits quantified.
- Standard alternate zlib framing modes do not recover the streams.
- No additional complete FACE-high sample recovered.
- Original assets unchanged; CI not run (local audit only).
- GLB export remains blocked until a complete model stream and validated geometry grammar are available.
- PR #3 untouched and unmerged.
