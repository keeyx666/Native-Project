# PHASE405 — PES2018 common FACE MODEL palette and matrix cross-check

**Status: bounded extraction and matrix cross-check verified; common-model evidence only. No production or player100117 parenting gate is opened by common assets.**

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


## First CI run #39 — extraction passed; parser layout correction identified

Face-Hair workflow #39 / `51805140629` completed **SUCCESS** on `8c69b5f0d34c5d0968003e78f31161b43cd3bc82`. The six exact CPK entries were extracted from the pinned dt32 source, with the aggregate decoded size **240,785 bytes**. All six are WESYS wrappers that decompress to MODEL version19. Source extraction hashes and offsets are present in artifact `17856505762`.

The first common-matrix cross-check rejected all six at the same structural point: `array record count mismatch`. The byte-level inspection found the actual layout variation:

| Common model | MODEL decoded bytes | Section 0 pointer count | First Section 0 matrix-record count | Section 5 bone-name count |
|---|---:|---:|---:|---:|
| eye.model | 28,448 | 2 | 2 | 2 |
| eye_new.model | 28,448 | 2 | 2 | 2 |
| faceHi.model | 185,760 | 4 | 33 | 33 |
| headHi.model | 30,528 | 2 | 4 | 4 |
| mouth.model | 26,480 | 2 | 6 | 6 |
| neckHi.model | 56,656 | 2 | 14 | 14 |

The parser used for player100117 had required exactly five Section 0 pointers. That was too specific for the common format-family variants. It is now being generalized to accept a bounded count of 2..5 pointers while still checking the array header, pointer table bounds, matrix record width/type/count and Section 5 name count. The matrix count/name count correspondence is preserved; no palette is inferred from mesh or filenames. The first run's `no_common_model_parsed` status is therefore an explicitly superseded parser limitation, not proof that the source models lack matrices.

All six structures passed the dynamic v19 parser in workflow #42. Common models remain non-player-specific evidence; renderParent and runtime gates remain false.


## Verified results — Face-Hair workflow #42

Workflow `51806164850` completed **SUCCESS** on commit `2c770c95ff3ee85bae66fa97c0ae41600c2e3200`. The configured compile and audit suite completed with **50 tests, 0 failures**. Source downloads, six-model extraction, inverse/centroid audit, common-model cross-check and player100117 candidate CPU audit all passed. Artifact `17856162951`, ZIP SHA-256 `a279b978986de4a06513586c321283fe8c99865e1965a4f9d131744c6184d247`, was downloaded and inspected.

### Common model parsing and crosswalk summary

All six common models parsed as bounded MODEL v19; **6 parsed, 0 rejected**; total extracted bytes remain **240,785**. The parsed palette and overlap counts are:

| Common model | Palette | Same-name player100117 | Same-name BODY SKL | Common matrix vs inverse BODY pairs within 5e-5 |
|---|---:|---:|---:|---:|
| `faceHi.model` | 33 | 33 | 2 | 2/2 |
| `headHi.model` | 4 | 4 | 4 | 4/4 |
| `neckHi.model` | 14 | 8 | 13 | 13/13 |
| `eye.model` | 2 | 0 | 0 | 0 |
| `eye_new.model` | 2 | 0 | 0 | 0 |
| `mouth.model` | 6 | 6 | 1 | 1/1 |

The common name union contains **46 unique names**. Helper matrix candidates found are `skf_eye_l`, `skf_eye_r`, `skf_lip_volume` and `skf_doublechin`. This six-file allowlist did not contain matrices for `sk_belly`, `sk_shoulder_l/r`, `skf_head` or `NMdriverB`.

Raw same-name matrix comparisons to player100117 show:
- `headHi.model`: all four matrices exactly equal to the matching player100117 matrices (`dsk_neckback`, `dsk_scm`, `sk_neck`, `sk_head`).
- `neckHi.model`: seven of eight same-name rows are exactly equal; `skf_jaw` is not.
- `faceHi.model`: the `sk_head` and `sk_neck` matrices are exactly equal; the 31 Face-specific rows differ, with eyelid differences materially larger than the small face-bone deltas.
- `mouth.model`: `sk_head` is exactly equal; the five face-specific rows differ.

For BODY SKL shared names, every supported common matrix compared with the inverse BODY transform passes 5e-5 (20/20 model/name pairings across these common models; some bone names repeat across different files). This corroborates the same inverse-reference numerical convention; it does not prove a player-specific attachment.

### Eye helper inverse-translation control

Both `eye.model` and `eye_new.model` contain matrices for `skf_eye_l` and `skf_eye_r`. The report compares their inverse-matrix translations against the reference positions already present in the external candidate hierarchy. The four measurements are:

| Common model | Helper | Inverse translation to candidate point | Raw fourth column to candidate point |
|---|---|---:|---:|
| `eye.model` | `skf_eye_l` | 4.896658515582292e-6 | 3.4052332062926474 |
| `eye.model` | `skf_eye_r` | 3.691616758458995e-5 | 3.4052048836319484 |
| `eye_new.model` | `skf_eye_l` | 4.896658515582292e-6 | 3.4052332062926474 |
| `eye_new.model` | `skf_eye_r` | 3.691616758458995e-5 | 3.4052048836319484 |

All four inverse translations are closer than the raw fourth-column values. This supports the inverse-matrix convention for those common eye assets. **The reference positions come from the external candidate hierarchy (which uses other player samples/reference material), not from a player100117 runtime capture.** Neither common eye model shares a palette name with the 38-name player100117 FACE palette; this does not prove that the common eye objects are attached to player100117.

### Gate disposition

True: pinned dt32 source verified, player100117/body.skl hashes verified, all six common v19 assets parsed, helper matrices found, both eye helper names present in common assets, and all four external candidate position comparisons favor inverse translation.

Still false: common-model renderParent source present, player100117 renderParent edges verified by common models, full player100117 bind space verified, runtime animated vertex deformation verified, and production skinning approved. The common model audit reports no parent relation and never writes one into the player hierarchy.


## Additional opaque FACE bone-point payload identified

The dt32 inventory contains an exact entry `common/character1/model/character/face/montage/facebonepoint.bin` (directory entry ID 3741, relative CPK offset 225,796,096, stored/extracted size 5,086 bytes). A separate exact-path extractor has been added with the same pinned dt32 CPK SHA-256 and strict entry-ID/offset/size verification. It writes the payload and a hash manifest without interpreting its records. It is intentionally treated as opaque; no bone names, coordinates, transform or parent semantics will be claimed until a bounded format parser is independently established.
