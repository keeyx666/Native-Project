# PHASE256 — CI Review: Main Payload Numeric Probe

## CI evidence
- Workflow: PES2018 Release CPK Inventory #25
- Run: https://github.com/keeyx666/Native-Project/actions/runs/50487881425
- Conclusion: success
- Artifact: `pes2018-cpk-inventory` (ID `17310265385`)
- Artifact SHA-256: `a3bc0c7ef0e815c90d914b5beb79f7df9302c49afe05dfeba6c4ee8831a2f421`

## Eight model files
The artifact contains a numeric probe for eight decoded model files:
`arm.model`, `arm_cap.model`, `arm_half.model`, `thigh_long.model`, `thigh_middle.model`, `thigh_short.model`, `facial.model`, and `facial2d.model`.

## Observations from the main payload previews
- Arm and arm_cap have identical payload size (98,160 bytes) and identical first 32 bytes under both BE and LE 16-bit views. Their payload SHA-256 values differ, so the payloads are not identical.
- The first 16-bit BE values in the arm payload begin `4, 5, 14, 15, 12, 6, 11, 13, 7, 8, 9, 10, 0, 12, 0, 1`.
- The thigh_long payload begins with two BE float32 values approximately `-0.01016` and `-0.20516`, followed by values that are largely subnormal when interpreted as BE float32. Its 16-bit BE preview includes a sequence `0, 1, 2, 3, 4, 6, 5`.
- These mixed previews show why a whole-range single-type interpretation is unsafe. They do not establish whether any values represent coordinates, indices, attributes, or another packed structure.

## Cross-reference
The separate rig-name scan in the same artifact finds:
- arm/arm_cap: `dsk_elbow_r`, `dsk_elbow_l`, `skin_limb`
- arm_half: `k_elbow_r`, `dsk_elbow_l`, `skin_limb`
- thigh variants: `dsk_knee_l`, `dsk_knee_r`, `skin_limb`
- facial: `sk_neck`, `sk_head` and material identifiers
- facial2d: `lambert1`

Bone-like identifiers match names in the decoded skeleton, but they do not prove that the payload contains vertex skin weights or that those identifiers are per-vertex influences.

## Decision
No model-to-GLB conversion or production renderer integration is authorized by these observations. Required unknowns remain: vertex record boundaries and attributes, index buffer encoding/topology, submesh segmentation, material-slot mapping, skin-weight format, bone-index mapping, and coordinate/transform convention.

## Test status
Native Unit Tests #305 was cancelled. It is not a passing test run. CPK inventory #25 succeeded; that success only verifies the extraction and diagnostic workflow.
