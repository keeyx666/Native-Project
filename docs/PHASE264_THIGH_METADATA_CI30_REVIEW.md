# PHASE264 — Thigh Metadata Candidate: CI #30 Review

## CI evidence
- CPK Inventory #30: https://github.com/keeyx666/Native-Project/actions/runs/50488530698
- Conclusion: success
- Artifact ID: 17310485753
- Native Unit Tests #325: https://github.com/keeyx666/Native-Project/actions/runs/50488530791
- JVM unit tests: success
- Cloud `.Xsave` backend validation tests: success

## 112-byte repeated range
All three thigh candidates contain the exact same 112-byte range:
- `thigh_long.model`: [52352, 52464)
- `thigh_middle.model`: [84344, 84456)
- `thigh_short.model`: [142064, 142176)

The range bytes are identical across all three files.

## Raw structure
The range contains:
- 16 big-endian 32-bit words in its first 64 bytes
- five null-terminated ASCII strings beginning at relative byte offsets 63, 72, 83, 92, and 103:
  - `dsk_hip`
  - `sk_thigh_l`
  - `sk_leg_l`
  - `sk_thigh_r`
  - `sk_leg_r`

The first 16 big-endian values, listed with their actual byte offsets, are:
`(0,12), (4,0), (8,16), (12,12), (16,0), (20,4), (24,12), (28,7), (32,4), (36,40), (40,48), (44,59), (48,68), (52,79), (56,88), (60,99)`.

These values look consistent with a compact descriptor plus string-offset/name area, but the exact offset base and field meanings are not yet proven. In particular, do not label them as counts, pointers, or bone indices without a validating parser.

## Probe correction
Fixed `pes2018_thigh_metadata_probe.py` so its JSON now reports actual byte offsets (multiples of four), not word ordinals. Fix commit: `b3e2e6770b8858c4404600ad720e59b656f25569`.

## Next validation
Implement a conservative validator that checks candidate string offsets against actual string starts and null terminators, testing plausible bases only as explicit hypotheses. Require all five names to resolve exactly and consistently before assigning offset semantics.

## Integration gate
This range is a shared rig-name metadata candidate. It is not a skin-weight table and does not prove vertex-to-bone influence data. Renderer integration remains blocked.
