# PHASE274 — Body Skeleton Parent Hierarchy Audit

## Source
Decoded `body.skl` from PES2018 CPK Inventory CI #44 artifact (run [50490796344](https://github.com/keeyx666/Native-Project/actions/runs/50490796344)).
- Decoded size: 5,240 bytes.
- Big Endian header: magic 12, bone count 76, record size 56, names table offset 4,268.
- Each record begins with a name-table offset and a parent index; the remaining 48 bytes are retained as 12 float32 values.

## Verified hierarchy facts
- All 76 record names resolve and are unique.
- All parent indices are either `0xFFFFFFFF` (root) or within [0, 75].
- 47 records use the root sentinel.
- Walking every parent chain terminates without a cycle.
- The primary articulated chain includes:
  - `dsk_hip` (record 18) -> `sk_thigh_l/r` (1/2)
  - `sk_thigh_l/r` -> `sk_leg_l/r` (4/5) -> `sk_foot_l/r` (9/10)
  - `sk_belly` (0) -> `sk_chest` (3) -> `sk_neck` (6) -> `sk_head` (11)
  - `sk_chest` -> `sk_shoulder_l/r` (7/8) -> `sk_upperarm_l/r` (12/13) -> `sk_forearm_l/r` (15/14) -> `sk_hand_l/r` (16/17)
- Several deformation/helper records are independent roots, while hem and ear helper records form child chains. The 47-root count is therefore not interpreted as 47 independent anatomical roots.

## Important limitations
- This validates the parent-index graph only. It does not prove the semantic interpretation of the 12 float32 values per record (matrix layout, local/global transform, basis vectors, translation, handedness, or units).
- The arm palette name cross-check from PHASE273 establishes name overlap, not the exact per-vertex palette-index mapping to body.skl record indices.
- Bind-pose equivalence, inverse-bind generation, and visual skinning remain unverified.

## Gate
Do not generate production inverse-bind matrices or integrate the arm asset into the Android renderer until the 12-float record semantics and arm palette-to-skeleton mapping are independently validated.
