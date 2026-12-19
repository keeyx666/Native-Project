# PHASE265 — Thigh Metadata Exact-Byte Validation (CI #34)

## CI evidence
- CPK Inventory #34: https://github.com/keeyx666/Native-Project/actions/runs/50488891608
- CPK inventory job: success
- Artifact ID: 17309409963
- Native Unit Tests #332: https://github.com/keeyx666/Native-Project/actions/runs/50488891673
- Native JVM unit tests: success
- Cloud `.Xsave` backend validation: success

## Artifact validation
The downloaded CI #34 artifact contains `reports/thigh-metadata-probe.json` with top-level `validated: true` and three model entries.

All three 112-byte candidate ranges pass exact byte checks:
- `thigh_long.model`: [52352, 52464)
- `thigh_middle.model`: [84344, 84456)
- `thigh_short.model`: [142064, 142176)

All report the same SHA-256:
`54da826c1d2693ccaa9afb30f4dfa0b01628b9b6d20f3e15273c2eb3700e608b`.

## Exact null-terminated name bytes
Each model contains the following exact byte sequences at the listed relative offsets:
- 64: `dsk_hip\0`
- 72: `sk_thigh_l\0`
- 83: `sk_leg_l\0`
- 92: `sk_thigh_r\0`
- 103: `sk_leg_r\0`

The generic printable run begins at byte 63 and reads `cdsk_hip`; byte 63 is the final byte of the preceding big-endian integer (99). The exact name starts at byte 64. The validator deliberately checks the exact byte sequences rather than inferring boundaries from printable runs.

## Interpretation boundary
The first 16 big-endian words are preserved as raw values. Their field meanings and any offset base are still unknown. This evidence supports a repeated thigh rig-name metadata block, not a decoded vertex format, skin-weight table, or vertex-to-bone influence map.

## Decision
- Exact byte validation: passed for all three thigh models.
- Shared block equality: passed.
- `.Xsave` backend validation: passed in CI #332.
- GLB export / renderer integration: not approved by this evidence alone.
