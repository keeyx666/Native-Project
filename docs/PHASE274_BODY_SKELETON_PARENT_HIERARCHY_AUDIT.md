# PHASE274 — Body Skeleton Parent Hierarchy Audit

## Source and record layout
Decoded `body.skl` from PES2018 CPK Inventory CI #44 artifact (run [50490796344](https://github.com/keeyx666/Native-Project/actions/runs/50490796344)).
- Decoded size: 5,240 bytes; Big Endian.
- Header words: record-table offset = 12, bone count = 76, record size = 56, name-table offset = 4,268.
- Records begin at byte 12 and occupy 76 × 56 bytes, ending at byte 4,268.
- Each record: absolute name-string offset (u32), parent index (u32), then 12 float32 values (48 bytes).
- All 76 names resolve and are unique.

## Verified hierarchy facts
- All parent indices are either `0xFFFFFFFF` (root) or within [0, 75].
- 47 records use the root sentinel.
- Walking every parent chain terminates without a cycle.
- The primary articulated chain includes:
  - `dsk_hip` (record 18) -> `sk_thigh_l/r` (1/2)
  - `sk_thigh_l/r` -> `sk_leg_l/r` (4/5) -> `sk_foot_l/r` (9/10)
  - `sk_belly` (0) -> `sk_chest` (3) -> `sk_neck` (6) -> `sk_head` (11)
  - `sk_chest` -> `sk_shoulder_l/r` (7/8) -> `sk_upperarm_l/r` (12/13) -> `sk_forearm_l/r` (15/14) -> `sk_hand_l/r` (16/17)
- Several deformation/helper records are independent roots, while hem and ear helper records form child chains. The 47-root count is therefore not interpreted as 47 independent anatomical roots.

## 12-float record payload
The 12 float32 values are finite for all 76 records. Example records contain values that could resemble basis/translation data, but this alone cannot distinguish row/column order, local versus global transforms, matrix convention, handedness, or units. No transform interpretation is asserted in this phase.

## Important limitations
- This validates the parent-index graph and the record byte layout only. It does not prove the semantic interpretation of the 12 float32 values.
- PHASE273 establishes name overlap between the arm palette and body skeleton, not the exact per-vertex palette-index mapping to body.skl record indices.
- Bind-pose equivalence, inverse-bind generation, and visual skinning remain unverified.

## Gate
Do not generate production inverse-bind matrices or integrate the arm asset into the Android renderer until the 12-float record semantics and arm palette-to-skeleton mapping are independently validated.
