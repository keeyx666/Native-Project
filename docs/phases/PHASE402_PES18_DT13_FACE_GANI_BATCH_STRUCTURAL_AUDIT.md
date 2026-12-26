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


## Follow-up — raw non-finite half-float marker preservation

The first source-workflow execution confirmed that all 184 selected payload hashes restore correctly and that PHASE401 ASK comparison completes. PHASE402 then exposed a non-finite scalar while decoding `Animations/Add/add_ago_open.gani`. The decoder now preserves any IEEE-754 non-finite half-float marker only together with its exact little-endian raw bytes and absolute source offset. The first verified source marker is `0xFD36` (source bytes `36 fd`) in `add_ago_open.gani`; the next source clip exposed a distinct marker `0xFF0F` in `add_d_me_mihiraku.gani`.

- JSON numeric value is `null`, never zero.
- The component carries an explicit `non_finite_preserved` status.
- Original raw bytes, raw bit pattern, and component byte offset are retained.
- Other distinct half-float NaN/Inf encodings are preserved as their own markers, not coerced to a common value. Each component remains JSON `null`.
- Batch validation independently re-decodes the raw bytes, checks the marker bits, requires the exact raw-byte/bit agreement, and ensures the source offset is inside that channel's bounded data span.
- Non-finite float32, missing raw bytes, altered bytes, mismatched bit fields, invalid offsets, and unsupported component statuses remain hard errors.
- GANI group channel-ID sets are compared against the corresponding FRIG unit sets; this does not assign track hashes to bone names.

The re-audit also compares clip counts, frame bounds/rate, stream/key totals, type histograms, terminal classifications, overshoot metrics, quaternion candidate norm error, and available FRIG/ASK mapping counts against the PHASE399 JSON snapshot. Newly observed half-float marker occurrences (including `0xFD36` and `0xFF0F`) are emitted as explained historical-snapshot deltas with per-pattern counts; the earlier PHASE399 non-finite count is never silently rewritten.

Production gates remain closed: no bone-name inference, full 3D bind matrix proof, renderer-parent equivalence, real player 100117 vertex/weight deformation, runtime timing proof, or production approval is asserted by this parser.


## Tick-domain decoding correction

The PHASE402 batch run verified all 181 source hashes and all 59 channel/type and 32 group/channel-set cross-checks, but initially decoded only 24,723 keys. The difference was traced to an incorrect parser loop bound: GANI delta values are ticks, while the header's declared frame count is a different unit. The decoder now follows the bounded channel stream until an explicit zero-delta terminal or the bounded payload boundary; it does not stop by comparing accumulated ticks to frame count. This preserves terminal samples, including those beyond the candidate clip end. The candidate 96 ticks/frame is used only for summary reconciliation, not as an unproven parser stop rule.


## Terminal-key boundary correction

PHASE399's terminal counters require that a candidate delta is not read from a short alignment tail. The decoder now interprets a delta only when the bounded channel span contains both the delta byte and enough bits/bytes for a complete following key (8 + packed quaternion key bits, or 1 + vector value bytes). A shorter tail is classified as `static_single_key` when there is no preceding animated key, or `payload_boundary` after an animated key. This prevents the final alignment bits after a one-key packed quaternion (for example, a 48-bit span containing a 39-bit key) from being misread as a zero delta.

The batch's `static_channels` count is now based on that terminal classification, not merely `key_count == 1`: a one-key channel ending at a payload boundary is not automatically described as a static stream. The tick-domain candidate remains only a bounded terminal-bracket candidate (96 ticks/frame); it is not claimed as verified engine timing.


## Seven source-static vector-tail cases

A row-level PHASE399 reconciliation isolated the remaining seven terminal deltas to FRIG unit 31 / channel 58. In each of these seven clips, the channel contains one decoded vector key, a zero delta byte, and a following vector-sized block whose raw bytes are all zero. The bounded stream has no additional non-zero sample there. This exact repeated source pattern is classified as `static_single_key`; the raw tail bytes remain part of the hashed source and the key value is not changed. A regression test covers the pattern. All other zero-delta terminals remain explicit zero terminals, and a non-zero tail is not discarded.


## Final verified batch result — PHASE402 run #21

On commit `9764c677a34f6f6453978767657be6765da89714`, workflow run `51797260442` completed successfully. The JSON and CSV artifacts reconcile all 181 clip rows with PHASE399:

- 181/181 pinned source hashes; 181/181 clips decoded; zero per-clip metric differences.
- 10,679 channel streams and 204,080 decoded keys.
- Channel type totals: 5,611 type-0, 4,706 type-3, 181 type-5 and 181 type-6.
- Terminal classifications: 1,766 static-single-key, 5,888 payload-boundary and 3,025 zero-delta-terminal channels.
- Terminal bracket after the candidate clip end: 167 channels in 68 clips; maximum overshoot 203 ticks; maximum key tick 87,987.
- 9,893 non-finite half-float components are retained as JSON null with explicit status and byte/bit/offset provenance, across 760 distinct raw patterns. The observed occurrences include `0xFD36` (31) and `0xFF0F` (12). The historical PHASE399 zero count is not rewritten; the delta is explicitly explained by the newly retained raw markers.
- Zero non-monotonic key timelines; maximum quaternion candidate unit-norm error (3.3306690738754696 	imes 10^{-16}).

The source and batch structural gates pass. Track-hash-to-bone-name, quaternion convention, full 3D rest/bind transforms, player 100117 production deformation, runtime timing and production approval remain false. See PHASE403 for the separate actual-player candidate-only mesh/weight probe.


## Latest-HEAD replay — run #22

After the PHASE403 integration and checkpoint update, the complete source workflow was rerun on `a864c275f8b9aad5b0a09c41b984330770909a0e`: run `51799670408` (**SUCCESS**). Restore, pinned hashes, Phase401 ASK XYZ, Phase402 GANI parsing, JSON/CSV artifact upload and source cleanup all passed. Artifact `17853764397` (SHA-256 `35187c7f99595a2f8e28744ddf711a8b67b7b2fadf0ec2548d4089335ef6db6d`) was downloaded; it contains189 files. The PHASE402 JSON confirms status `all_181_face_gani_clips_structurally_decoded`, 181/181 hash and summary matches, 10,679 streams, 204,080 keys, 9,893 raw-provenanced null half-float components over760 distinct markers, and reconciliation status `reconciled_with_explicit_raw_half_float_deltas`.
