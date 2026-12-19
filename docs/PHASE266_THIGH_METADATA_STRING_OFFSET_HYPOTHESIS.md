# PHASE266 — Thigh Metadata String-Offset Table Hypothesis

## Source evidence
The CI #34 decoded model artifact was inspected directly. Its three thigh model candidates share the same 112-byte block:
- `thigh_long.model`: block start 52352
- `thigh_middle.model`: block start 84344
- `thigh_short.model`: block start 142064

The block SHA-256 is `54da826c1d2693ccaa9afb30f4dfa0b01628b9b6d20f3e15273c2eb3700e608b`.

## Candidate offset array
Seven consecutive big-endian uint32 values at block-relative byte offsets 36 through 60 are:
`[40, 48, 59, 68, 79, 88, 99]`.

## Base-24 hypothesis
For each value `v`, the candidate target is `block_start + 24 + v`. On all three decoded thigh models, these seven targets resolve exactly to the following NUL-terminated ASCII strings:
1. `dsk_hip`
2. `sk_thigh_l`
3. `sk_leg_l`
4. `sk_thigh_r`
5. `sk_leg_r`
6. `dsk_knee_l`
7. `dsk_knee_r`

The same offset sequence and same resolved name order occur in all three files. This is strong evidence that the seven values form a string-offset table whose base is 24 bytes from the beginning of the 112-byte metadata block.

## Validation performed
The values were checked against the actual decoded files from artifact #34, not only against copied JSON. All 21 target strings (seven per model) matched exact ASCII bytes and NUL terminators. The check was repeated across all three models.

The probe `tools/pes_model/pes2018_thigh_metadata_probe.py` now records the raw offset values, compares candidate bases, and validates the base-24 target strings. Script commit: `4bb741571607cf864771edc595d01c5f61bd9263`.

## CI status
- The source artifact used for independent validation is CPK Inventory #34: https://github.com/keeyx666/Native-Project/actions/runs/50488891608
- The updated probe's CPK Inventory #36 is queued: https://github.com/keeyx666/Native-Project/actions/runs/50489183982
- Native Unit Tests #336 is queued: https://github.com/keeyx666/Native-Project/actions/runs/50489184005

The base-24 result is locally verified against artifact #34; CI #36 has not yet confirmed the revised probe output.

## Interpretation boundary
This identifies a likely string-offset table for seven rig/bone names. It does not identify vertex buffers, index buffers, skin weights, bind poses, or a renderer-ready mesh format. GLB export and renderer integration remain blocked pending independent geometry and influence-data decoding.
