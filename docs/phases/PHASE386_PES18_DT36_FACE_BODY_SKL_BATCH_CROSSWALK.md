# PHASE386 — PES18 DT36 Face/Appearance Bone-Name Crosswalk Against the Exact Release body.skl

Date: 2026-12-25  
Repository: keeyx666/Native-Project  
Source audit branch: KeeyX-PES-New (selectively integrated into KeeyX-Claude)  
Source release: leeyx-body-v11

## Objective

Cross-check the bone palettes, active weighted-bone names, and mesh bone-group names from every geometry-validated MODEL under the 1,670 dt36 nested face CPKs against the exact PES18 Xbox 360 release body.skl extracted from dt32. The purpose is to identify a same-release name correspondence and expose missing face-specific bones without guessing a mapping.

This does not repeat the earlier 100117-only audit. It uses the complete 5,019-model nested dt36 structural census and retains strict, diagnostic-only and rejected model classes separately.

## Exact source provenance

### dt36 nested MODEL source

- File: dt36_x36.cpk
- Size: 1,720,875,070 bytes
- SHA-256: 182b30bb61f809f7ba70878afb45dbde122b8b177bf4d92b4ccee172bceac347
- Nested CPKs: 1,670
- MODEL candidates: 5,019
- Strict WESYS + MODEL v19 valid: 3,339
- Geometry-validated with incomplete skinning descriptors: 1,670
- Structurally rejected: 10

### Exact PES18 body.skl source

Extracted from the pinned dt32 release CPK path:

common/character1/model/character/body/body.skl

- Source CPK: dt32_x36.cpk
- CPK size: 267,567,962 bytes
- CPK SHA-256: 4e073f19b0e4faaa34cb87f1dfe5f135b89ba122fb926b5f63383ba7c2f3897b
- Stored WESYS wrapper: 3,246 bytes
- Stored wrapper SHA-256: 114e3d397e5c381047888627c0ec1fa643059c2f172753c37ae09215933b3e6e
- Strictly decoded payload: 5,240 bytes
- Decoded SHA-256: e9ed0332585e3f150ef7c3282bdb899d1227a89173de6888854374f7ab5cd81a
- Header: big-endian magic 12; 76 records; 56 bytes per record
- Bone names unique; parent indices in range; parent graph acyclic; all float payloads finite
- Root records: 47

No external PES21 or Body Global skeleton is used in this crosswalk.

## Batch crosswalk result

The first complete batch run, GitHub Actions run 51707765704, completed SUCCESS on 25 December 2026. It verified both pinned source CPKs, regenerated the dt36 nested CPK/model census, extracted and parsed the dt32 body.skl, completed the batch crosswalk, uploaded the reports, and removed source CPK files from the runner.

Artifact from the first successful run: pes18-dt36-nested-cpk-directory-inventory, ID 17817848220.

The output labels were subsequently tightened so name correspondence cannot be mistaken for rig equivalence. The final relabelled workflow run 51708172116 completed **SUCCESS** on commit 7b5d25b109e5c465f2b2ea6ba775e5da791c3277. Its final artifact is pes18-dt36-nested-cpk-directory-inventory, ID 17818535829 (SHA-256: a959743522c099a65d4ed38918c0807aee59c2b614fdce55820ef39380a41e2d). The exact counts and per-family results below were re-read from this final artifact.

| Measure | Count |
|---|---:|
| MODEL candidates | 5,019 |
| Models with validated geometry/structure | 5,009 |
| Models without a validated palette (10 strict rejections) | 10 |
| All palette + active weight + mesh group names found in body.skl | 2,306 |
| Models with one or more names missing from body.skl | 2,703 |
| Models whose every body.skl ancestor is also present in that model palette | 0 |
| Models whose palette contains all body.skl parent ancestors for every matched bone | 0 |

The final JSON uses the explicit status names all_model_bone_names_present_in_body_skl, missing_model_bone_names_in_body_skl, and no_validated_model_palette. The 2,306 count is an exact name-overlap gate only.

The phrase "all names present in body.skl" means only that every bone name listed by the model palette, its active-weight histograms, and its mesh bone groups can be found in the 76-record body.skl name table. It does not mean that the model has a complete standalone rig, that the parent/child hierarchy is equivalent, or that matrices are compatible.

## Results by model family

| MODEL family | Candidate models | All palette/weight/group names present | One or more names missing | Structural state |
|---|---:|---:|---:|---|
| face_high_x360.model | 1,670 | 0 | 1,670 | all geometry/model structures validated |
| hair_d_x360.model | 1,670 | 1,660 | 0 among those 1,660 | 10 remain rejected by the strict normal/tangent unit-length gate |
| hair_high_x360.model | 1,670 | 646 | 1,024 | geometry validated diagnostically; skinning incomplete |
| oral_x360.model | 9 | 0 | 9 | all 9 geometry/model structures validated |
| **Total** | **5,019** | **2,306** | **2,703** | **10 have no validated model palette** |

The 2,306 name-complete models are 1,660 hair_d plus 646 hair_high. Their name overlap is not a proof of rendering or animation compatibility.

## Missing name family

The 39 distinct model palette/active-weight/group names split into:

- 7 names present in the body.skl: dsk_clavicle_l, dsk_clavicle_r, dsk_neckback, dsk_scm, sk_chest, sk_head, sk_neck.
- 31 face-specific skf_* names absent from this body.skl.
- 1 additional helper, dsk_hair, absent from this body.skl.

The missing names are therefore concentrated in the facial feature rig rather than indicating a random parser failure. This is consistent with the distinction between a body skeleton and a face-specific rig, but the crosswalk does not establish which PES18 face skeleton or runtime hierarchy should replace the missing names.

Repeated missing-name counts in the JSON report count model-level occurrences across palette, active-weight and mesh-group checks; they are not counts of distinct skeleton bones.

## Parent/ancestor evidence

The crosswalk separately walks each matched bone's stored body.skl parent-index chain and lists ancestors that are not included in the model's own palette. Aggregate occurrences include sk_belly (13,349), sk_chest (3,329), and sk_neck (9).

These values must not be misread as missing records from body.skl. The ancestors are records in the validated 76-bone body.skl; they are absent from the individual model palette. The report found zero models whose palette contains every ancestor encountered for all its matched bones. A renderer may still represent a parent node through a full skeleton hierarchy, but that behavior is not established by this name-only crosswalk.

## Existing face.skl material is not substituted

Earlier repository phases PHASE214/215 audited a 49-record face.skl and its 33-name facial FMDL correspondence from the separate New Body Global Model v11 comparison archive. Those records are useful historical evidence, but no byte/version/pairing proof establishes either as the matching PES18 Xbox 360 face skeleton for these dt36 MODEL files.

PHASE340 further records that a Body Global v11 body.skl member, despite its legacy Assets/pes16 path, is byte-identical to a PES21 175-bone body.skl reference. This is a warning not to infer source game version from archive path labels or use a later-version rig to fill a PES18 gap.

Accordingly, the 49-bone legacy face.skl and PES2021 face-rig notes are not used to manufacture the missing 32 names or their parent links in this crosswalk.

## Gate status and next evidence

Confirmed:
- Exact PES18 dt32 body.skl parsed with 76 unique records and an acyclic parent graph.
- dt36 face/appearance model palettes have been compared against that exact source.
- 2,306 model palettes/active-weight/mesh-group name sets are fully present by name in body.skl.
- 2,703 models have at least one facial/helper name absent from body.skl.
- The crosswalk preserves separate strict-valid, incomplete-skinning diagnostic and rejected model states.

Not established:
- A matching PES18 X360 face.skl or face animation/render skeleton source.
- The relationship between MODEL bone indices, the full body.skl and a face-specific skeleton.
- Runtime render-parent/helper-bone semantics.
- Transform-space, matrix composition or inverse-bind equivalence.
- PES18 animation track mapping, interpolation or non-bind-pose deformation.
- Texture/material pairing, full head/torso attachment or a complete player.
- Android Filament validation or production asset approval.

All gates for animation mapping, posed deformation and production asset approval remain false. No GLB, player assignment, roster entry, Android runtime asset or .Xsave was changed by this phase.

## Integration note — KeeyX-Claude, 25 December 2026

This phase record is selectively integrated from `KeeyX-PES-New` into `KeeyX-Claude`; it is not a branch merge. The executable audit is configured to run against the direct Release assets `dt36_x36.cpk` and `dt32_x36.cpk` only. No `content.rar`, split archive, MINI.PATCH, STFS package, or external patch source is consumed. Source-branch workflow evidence recorded above is retained as provenance; the `KeeyX-Claude` workflow run is tracked separately and must pass before its result is treated as reproduced on this branch.

## KeeyX-Claude verification — 25 December 2026

- Target-branch workflow: [run 51783049871](https://github.com/keeyx666/Native-Project/actions/runs/51783049871) — **SUCCESS** on code commit `4be7868f6317df3a9382a8353e20f5efe207d62d`.
- Artifact `pes18-dt36-nested-cpk-directory-inventory`, ID `17847727643`, contains the actual target-branch reports: 1,670/1,670 nested CPKs parsed; 19,727 child directory entries; 5,019/5,019 model prefixes probed with WESYS at offset 0.
- Strict/diagnostic MODEL v19 result: 3,339 strict-valid; 1,670 geometry-valid but incomplete skinning; 10 rejected. Total 5,009 geometry-validated models, 13,239 geometries, 8,174,383 vertices, 11,402,718 triangles; 11,144 complete-skinning geometries and 2,095 unresolved `bone_indices_without_weights` geometries.
- DT32 `body.skl` extraction/parser: 76 unique bone records, parent chains acyclic and all float payloads finite. Crosswalk: 2,306 models have all model palette/active-weight/group names present by name; 2,703 have missing body.skl names; 10 have no validated palette.
- Family detail: `face_high_x360.model` 0/1,670 name-complete; `hair_d_x360.model` 1,660/1,670; `hair_high_x360.model` 646/1,670; `oral_x360.model` 0/9. Name overlap is not rig equivalence or runtime approval.
- Final gates remain false: full runtime render hierarchy, transform-space equivalence, animation track mapping, posed deformation, and production asset approval. No GLB/APK/player assignment/roster/career save was changed.
