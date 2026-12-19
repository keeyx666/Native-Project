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

SHA-256 for the shared range:
`54da826c1d2693ccaa9afb30f4dfa0b01628b9b6d20f3e15273c2eb3700e608b`.

## Exact name-byte validation
The prior report described the first name as starting at relative byte 63. That was imprecise: byte 63 is `0x63` (ASCII `c`), the low byte of the final big-endian integer value `99`. The exact `dsk_hip\0` byte sequence starts at relative byte **64**.

Exact null-terminated name sequences:
- byte 64: `dsk_hip\0`
- byte 72: `sk_thigh_l\0`
- byte 83: `sk_leg_l\0`
- byte 92: `sk_thigh_r\0`
- byte 103: `sk_leg_r\0`

A generic printable-run scanner groups byte 63 with the first name and therefore reports `cdsk_hip`. The validator now checks the exact expected bytes at the offsets above, rather than treating printable-run boundaries as authoritative string boundaries.

## Raw 32-bit words
The first 16 big-endian values, with actual byte offsets:
`(0,12), (4,0), (8,16), (12,12), (16,0), (20,4), (24,12), (28,7), (32,4), (36,40), (40,48), (44,59), (48,68), (52,79), (56,88), (60,99)`.

The integer meanings and any offset base remain unassigned. The values are retained as raw evidence only.

## Probe changes
- `b3e2e6770b8858c4404600ad720e59b656f25569`: changed JSON word indices to actual byte offsets.
- `c362eeab16476a1a1c20c86f870c9e1cf8e7bb7b`: added exact byte-sequence and NUL-terminator validation for all five names, plus an explicit distinction between printable runs and name bytes.

The corrected validator has not yet been confirmed by a fresh CPK workflow run; CI evidence above refers to the earlier uncorrected probe artifact.

## Integration gate
This is a repeated rig-name metadata candidate. It is not a skin-weight table and does not prove vertex-to-bone influence data. Renderer integration remains blocked.
