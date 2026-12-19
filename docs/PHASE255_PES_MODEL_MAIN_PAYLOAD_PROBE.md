# PHASE255 — PES MODEL Main Payload Numeric Probe

## Verified source
- CPK Inventory #24: https://github.com/keeyx666/Native-Project/actions/runs/50487775171
- Artifact ID: 17310150095
- Eight decoded model files were inspected directly from the downloaded artifact.

## Confirmed identifiers
The final header-delimited range contains printable rig/material identifiers:
- Arm variants: `dsk_elbow_r`, `dsk_elbow_l`, `skin_limb`
- Thigh variants: `dsk_knee_l`, `dsk_knee_r`, `skin_limb`
- Facial model: `sk_neck`, `sk_head`, plus material identifiers
- Facial2D: `lambert1`, no rig identifier found by the current ASCII scan

The rig identifiers above are present in the decoded skeleton's bone-name list. This confirms naming correspondence only.

## Header observation
All eight models share the same initial header words:
- big-endian words 2–9: `16, 19, 536870912, 0, 12, 11, 4, 56`
- words 10–15 contain monotonically increasing in-file offsets
- body/limb files have word 5 equal to 0; facial model files have word 5 equal to 4

These are recorded as raw observations. No field semantics are assigned.

## Main payload probe
Added `tools/pes_model/pes2018_model_payload_probe.py` to emit:
- first 32 bytes as BE/LE 16-bit and 32-bit values
- competing BE/LE float32 previews and finite-value counts
- payload hashes and exact byte ranges

This is a diagnostic probe, not a geometry decoder. Float-like values alone cannot establish vertex positions; 16-bit sequences alone cannot establish triangle indices.

## Integration decision
Do not convert to GLB or change the production renderer yet. The model format still lacks a verified definition for vertex attributes, index topology, submesh/material assignment, skin weights, bone-index encoding, and transform convention.

## CI
The previous CPK Inventory #24 completed successfully. Native Unit Tests #302 was cancelled before the test steps ran, so it is not counted as a pass. The new payload probe is connected to the inventory workflow in commit `44c4beb4b8d881ccd444dcc31db6fb4e96fd3e16`; its run result is pending/not yet visible at the time this report was written.
