# PHASE402 — DT13 Face GANI 181-Clip Structural Batch Audit

Date: 25 December 2026 (Asia/Jakarta)  
Repository: keeyx666/Native-Project  
Working branch: KeeyX-Update

## Objective

Re-decode the 181 hash-pinned Face GANI clip payloads restored by Phase400 and cross-check their 59 channel type IDs against the 59-row Phase399 FRIG channel map. The audit is diagnostic and deliberately does not claim a runtime face rig or production skinning result.

## Bounded inputs

- Phase400 supplies 181 Face .gani files under common/anime/FoxAnim/Face/Animations/{Base,Add}/.
- Each file is checked against its Phase399 byte count and SHA-256 before parsing.
- A per-file size ceiling of 2 MiB is enforced; no unpinned GANI path is accepted.
- The Phase399 FRIG CSV must map all channel indexes 0–58 exactly once.

## Checks performed

- Big-endian X360 GANI header, MOTION node, track-group table and segment descriptors.
- 32 track groups, 59 unique channel indexes, and frame/rate fields against the Phase399 snapshot.
- Decoded key bounds and finite values.
- Per-channel GANI type ID compared with the Phase399 FRIG channel type ID at the same channel index.
- Per-clip source hash, channel histogram, decoded key count and timing summary recorded.

The cross-check proves channel-index/type agreement only. It does not equate track-group order with FRIG unit order or infer a bone name from a GANI track hash.

## Explicitly open gates

The parser's packed quaternion output is a candidate representation, not a proven engine rotation convention. The audit does not verify coordinate basis, handedness, interpolation, ASK 3D rest orientation, bind transforms, renderer parent semantics, actual player 100117 face vertices/weights, runtime animation playback, or production GLB/APK approval.

## Reproducible artifacts

The Phase400 source workflow stores the JSON and CSV Phase402 results beside the 184 pinned Phase400 payloads and Phase401 ASK report. Workflow status and exact counts are recorded here after the target-branch CI run.
