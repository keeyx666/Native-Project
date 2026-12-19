# PHASE258 — Thigh MODEL Prefix Pattern Review

## CI source
- PES2018 Release CPK Inventory #26
- Run: https://github.com/keeyx666/Native-Project/actions/runs/50488032115
- Conclusion: success
- Artifact ID: 17309319182

## Observed decoded payload prefixes
The candidate main payloads of `thigh_long.model`, `thigh_middle.model`, and `thigh_short.model` share the same first four big-endian 16-bit words:
`48166, 31873, 48722, 5703`.

The next 16-bit values differ slightly in alignment:
- `thigh_long` and `thigh_middle`: `0, 1, 2, 3, 4, 6, 5, 0, ...`
- `thigh_short`: `1, 2, 3, 4, 6, 5, 0, 0, ...`

After these values, all three share a similar sequence of small values and repeated pairs, for example `0, 12, 0, 1, 0, 20, 0, 1, 0, 116, 0, 312`.

## Interpretation limits
This is a repeatable byte-pattern observation, not a decoded record schema. The first four words may be packed values or floating-point bit patterns; the following short sequence may be an index-like or descriptor-like field, but its meaning is unverified. No vertex count, triangle count, or submesh count is inferred.

## New diagnostic
Added `tools/pes_model/pes2018_model_u16_run_scan.py`. It scans the thigh model candidate payloads for long monotonic 16-bit runs in both byte orders and records offsets/counts without assigning semantic labels. The CPK workflow now invokes it and publishes `reports/model-u16-run-scan.json`.

## CI and tests
The scanner is connected to the inventory workflow. A new run for the scanner commit was not yet visible when this report was created. Native Unit Tests #309 was cancelled, so it is not a passing test result.


## Correction after scanner CI #27
The new automated scan in PES2018 Release CPK Inventory #27 found **zero monotonic 16-bit runs meeting the minimum length of 8 elements** in all three thigh payloads, in both byte orders. Therefore the short increasing sequences in the first bytes are too short to qualify as a sustained index-like run. The earlier prefix observation remains a raw byte observation only; it must not be treated as evidence of an index buffer.

CI #27: https://github.com/keeyx666/Native-Project/actions/runs/50488135178
Artifact ID: 17309537161
