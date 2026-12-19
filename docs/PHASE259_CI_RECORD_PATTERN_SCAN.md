# PHASE259 — CI #27 Record-Pattern Scan Results

## CI evidence
- PES2018 Release CPK Inventory #27
- Run: https://github.com/keeyx666/Native-Project/actions/runs/50488135178
- Conclusion: success
- Artifact ID: 17309537161
- Artifact digest: `sha256:3b18c5646104d227470ec7c5abb2059f30556963ce030c9d59b3ebeac83bf989`

## Thigh payload scan
The scanner examined the candidate main payloads of:
- `thigh_long.model` (51,684 bytes)
- `thigh_middle.model` (83,676 bytes)
- `thigh_short.model` (141,396 bytes)

It scanned aligned 16-bit values in both byte orders for monotonic sequences of at least 8 values. Result: **zero qualifying runs in all three files**.

This weakens the hypothesis that the opening short sequence is part of a long, straightforward monotonic 16-bit index stream. It does not rule out indices encoded in another width, byte order, segmented stream, or packed representation.

## Arm variant comparison
For `arm.model` and `arm_cap.model`:
- payload size: 98,160 bytes each
- 16-byte blocks compared: 6,135
- identical blocks: 5,376
- differing blocks: 759
- identical ratio: 87.6284%
- differing bytes occur in many separated runs across the payload

The comparison establishes substantial byte similarity, not shared geometry semantics. It cannot identify which blocks represent positions, normals, UVs, topology, or other data.

## Correction to PHASE258
PHASE258 has been amended: the initial short increasing values are only a byte-pattern observation. The new CI scan found no sustained monotonic 16-bit run of length 8 or more, so those values are not evidence of an index buffer.

## Current technical gate
Still unverified:
- vertex record stride and attribute layout
- index encoding and primitive topology
- submesh boundaries and material slots
- skin-weight and bone-index encoding
- coordinate system and bind-pose convention

No production renderer integration or GLB conversion is made from these results.
