# PHASE385 — PES18 DT36 Nested Face MODEL v19 Structural Census

Date: 2026-12-25  
Repository: keeyx666/Native-Project  
Source audit branch: KeeyX-PES-New (selectively integrated into KeeyX-Claude)  
Source release: leeyx-body-v11

## Purpose

Advance from the completed dt36 nested CPK directory and WESYS-prefix inventories to full payload decoding and MODEL v19 structural validation. This phase consumes the two existing reports and does not repeat the old 29-sample face batch or the exact 100117-only audit.

## Reused evidence and implementation

- The outer dt36 source is pinned to 1,720,875,070 bytes and SHA-256 182b30bb61f809f7ba70878afb45dbde122b8b177bf4d92b4ccee172bceac347.
- The prior nested-directory census verified all 1,670 child CPK directories and recorded exact child MODEL TOC ranges.
- The prefix census verified an offset-zero WESYS wrapper and zlib header/length evidence for every one of the 5,019 model entries.
- The new tool tools/pes_model/pes18_dt36_nested_model_structural_census.py reuses cpk_entry_absolute_range, extract_cpk_payload, decode_wesys_payload, and pes2018_model_structarray_probe.inspect.
- WESYS decoding is strict: declared compressed and uncompressed sizes, zlib stream completion, no trailing data, decoded size, and MODEL magic must all agree.
- MODEL v19 validation reuses the existing 11-section parser, including matrix/name counts, vertex and face ranges, finite vector/UV checks, face indices, mesh geometry pointers, bone-group references, and weight/index descriptor checks.
- Child CPK file CRC is checked against the TOC when the child header enables it. A mismatch is fail-closed.
- The census records per-model source path, TOC identity/range, stored and decoded hashes, WESYS metadata, model version, bone palette, geometry/mesh details, active weight bone names, and skinning descriptor state.

## First full strict census result

GitHub Actions run 51706858109 completed SUCCESS on 25 December 2026. It verified the pinned dt36 source, rebuilt the nested directory and prefix reports, decoded all model payloads, ran the strict MODEL v19 parser, uploaded the metadata artifact, and removed the source CPK from the runner.

Artifact: pes18-dt36-nested-cpk-directory-inventory  
Artifact ID: 17816598865

| Measure | Result |
|---|---:|
| MODEL candidates in child CPKs | 5,019 |
| Offset-zero WESYS prefix evidence | 5,019 |
| Strict WESYS/model-v19 structural validation | 3,339 |
| Structural parser rejections | 1,680 |
| Stored payload bytes read | 413,129,426 |
| WESYS decoded model bytes | 636,596,304 |
| Total vertices in strict-valid models | 5,047,470 |
| Total triangles in strict-valid models | 7,789,063 |
| Geometries with complete skinning descriptors | 8,349 |
| Unique face bone names observed | 38 |

The strict-valid family split is:

| MODEL family | Candidates | Strict-valid |
|---|---:|---:|
| face_high_x360.model | 1,670 | 1,670 |
| hair_d_x360.model | 1,670 | 1,660 |
| hair_high_x360.model | 1,670 | 0 |
| oral_x360.model | 9 | 9 |

All 3,339 strict-valid models are MODEL v19. Their parsed palettes contain 38 unique bone names, with 8,349 geometries passing complete skinning descriptors and no unresolved skinning geometry in that strict-valid set.

## Rejection classification from the strict run

The 1,680 strict parser rejections are not one generic failure:

- 1,670 hair_high_x360.model files: incomplete skinning descriptors.
- 10 hair_d_x360.model files: non-unit normal/tangent vector in field 3.

The 10 hair_d outlier parent CPKs are:
103293, 107854, 110578, 3191, 35019, 35496, 4193, 44063, 59596, 60620.

The default strict parser is not weakened to make these rows pass. A diagnostic-only follow-up has been added to invoke the parser's existing allow_incomplete_skinning=True mode only when the strict failure is specifically incomplete skinning descriptors. Any such result remains separately labelled model_v19_geometry_validated_skinning_incomplete, not strict-valid or production-ready. The normal/tangent outliers remain rejected unless independently understood and validated.

## Follow-up diagnostic result — incomplete hair_high skinning

GitHub Actions run 51707246750 completed **SUCCESS** with the parser's explicit incomplete-skinning diagnostic mode enabled only for the exact strict error "incomplete skinning descriptors".

Artifact: pes18-dt36-nested-cpk-directory-inventory  
Artifact ID: 17816673900

The follow-up preserved three separate classes:

| MODEL validation class | Count |
|---|---:|
| Strict MODEL v19 validated, complete descriptors | 3,339 |
| Geometry/structure validated, skinning descriptors incomplete | 1,670 |
| Structure rejected | 10 |
| **Geometry/structure validated total** | **5,009** |

All 1,670 hair_high models now pass geometry, section, vertex/index, mesh-pointer and bone-group structural validation in diagnostic mode. They are not strict skinning-valid. Their descriptor breakdown is:

| Skinning descriptor state across the 1,670 hair_high models | Geometry count |
|---|---:|
| complete | 2,795 |
| bone_indices_without_weights | 2,095 |

The incomplete geometry rows carry bone-index groups but do not contain their matching weight descriptors. The other hair_high geometries remain fully skinned and pass the ordinary parser checks. The diagnostic parser does not fabricate weights or assign a default influence; these 2,095 geometries remain unresolved for runtime skinning.

Updated aggregate evidence across all 5,009 geometry-validated models:
- 13,239 geometries.
- 8,174,383 vertices.
- 11,402,718 triangles.
- 11,144 geometries with complete skinning descriptors.
- 2,095 geometries with incomplete skinning descriptors.
- 39 unique bone names, including dsk_hair.

The same 10 hair_d files still fail the normal/tangent field-3 unit-length check. No tolerance was relaxed. Thus all 5,019 model wrappers decode strictly, 5,009 model files have validated MODEL v19 geometry, 3,339 are strict-valid with complete skinning, 1,670 are diagnostic-only for incomplete skinning, and 10 remain structurally rejected.

## Evidence boundary

This census establishes source-wrapper integrity and MODEL v19 structural evidence only. It does not decode PES18 animation tracks, resolve runtime render-parent/helper-bone semantics, prove a real posed deformation, validate all material/texture bindings, or create a complete player. It does not authorize GLB export, roster/identity assignment, or Android renderer integration. animation_tracks_decoded, posed_deformation_validated, and production_asset_approved remain false.

The next work is to inspect the incomplete hair_high descriptor patterns without relaxing strict validation, investigate the 10 normal/tangent outliers, and cross-check the 38-name face palette against the exact PES18 body.skl hierarchy. A validated face asset is not a full-body player and must not be treated as one.

## Integration note — KeeyX-Claude, 25 December 2026

This phase record is selectively integrated from `KeeyX-PES-New` into `KeeyX-Claude`; it is not a branch merge. The executable audit is configured to run against the direct Release assets `dt36_x36.cpk` and `dt32_x36.cpk` only. No `content.rar`, split archive, MINI.PATCH, STFS package, or external patch source is consumed. Source-branch workflow evidence recorded above is retained as provenance; the `KeeyX-Claude` workflow run is tracked separately and must pass before its result is treated as reproduced on this branch.

## KeeyX-Claude verification — 25 December 2026

- Target-branch workflow: [run 51783049871](https://github.com/keeyx666/Native-Project/actions/runs/51783049871) — **SUCCESS** on code commit `4be7868f6317df3a9382a8353e20f5efe207d62d`.
- Artifact `pes18-dt36-nested-cpk-directory-inventory`, ID `17847727643`, contains the actual target-branch reports: 1,670/1,670 nested CPKs parsed; 19,727 child directory entries; 5,019/5,019 model prefixes probed with WESYS at offset 0.
- Strict/diagnostic MODEL v19 result: 3,339 strict-valid; 1,670 geometry-valid but incomplete skinning; 10 rejected. Total 5,009 geometry-validated models, 13,239 geometries, 8,174,383 vertices, 11,402,718 triangles; 11,144 complete-skinning geometries and 2,095 unresolved `bone_indices_without_weights` geometries.
- DT32 `body.skl` extraction/parser: 76 unique bone records, parent chains acyclic and all float payloads finite. Crosswalk: 2,306 models have all model palette/active-weight/group names present by name; 2,703 have missing body.skl names; 10 have no validated palette.
- Family detail: `face_high_x360.model` 0/1,670 name-complete; `hair_d_x360.model` 1,660/1,670; `hair_high_x360.model` 646/1,670; `oral_x360.model` 0/9. Name overlap is not rig equivalence or runtime approval.
- Final gates remain false: full runtime render hierarchy, transform-space equivalence, animation track mapping, posed deformation, and production asset approval. No GLB/APK/player assignment/roster/career save was changed.
