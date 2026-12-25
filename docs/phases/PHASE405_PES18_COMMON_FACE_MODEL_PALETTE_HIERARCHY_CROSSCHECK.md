# PHASE405 — PES2018 common FACE MODEL palette and matrix cross-check

**Status at integration: bounded extraction/cross-check workflow added; common model results await this run. No production or player100117 parenting gate is opened by common assets.**

## Source and allowlist

The source CPK is the existing pinned dt32_x36 release package, size267,567,962 bytes, SHA-256 `4e073f19b0e4faaa34cb87f1dfe5f135b89ba122fb926b5f63383ba7c2f3897b`.

Only six exact common model paths are extracted:

- `common/character1/model/character/face/common/faceHi.model`
- `common/character1/model/character/face/common/headHi.model`
- `common/character1/model/character/face/common/neckHi.model`
- `common/character1/model/character/face/common/eye.model`
- `common/character1/model/character/face/common/eye_new.model`
- `common/character1/model/character/face/common/mouth.model`

Per-file limits are 512 KiB stored and 2 MiB decoded; total decoded limit is 2 MiB. The extractor verifies the CPK SHA/size and exact allowlist entries, rejects missing/duplicate paths, and emits per-entry offsets, codec, stored/decoded byte counts and hashes. It does not unpack the full CPK.

## Cross-check method

Compatible MODEL v19 palette/matrix structures are reported against the original pinned player100117 FACE palette/matrices and the pinned 76-record BODY SKL names/matrices. Potential helper matrix names are inventoried (`sk_belly`, `sk_shoulder_l/r`, `skf_eye_l/r`, `skf_head`, `skf_lip_volume`, `skf_doublechin`, `NMdriverB`).

An output row may report an external candidate render-parent value by name, but no render parent is parsed from or assigned by the common asset. If a file does not match the bounded parser, its exact rejection reason is reported; the common-source phase still succeeds in producing the rejection ledger instead of inventing unsupported mappings.

## Interpretation limits

These are common FACE assets, not player100117-owned geometry or a per-player renderer hierarchy. Same-name palette/matrix presence may corroborate a format-family transform convention or indicate a helper matrix exists elsewhere. It cannot prove that the common model is attached to player100117, that the common palette is the player's active rig, or that a hierarchy edge applies to the player's renderer.

All existing production gates remain closed: independent Face-only render-parent edges, full bind-transform space, coordinate handedness/orientation, runtime animation deformation/timing and production approval are not validated by this cross-check.
