# PHASE384 — PES18 DT36 Nested CPK Directory Inventory

Date: 2026-12-25  
Repository: keeyx666/Native-Project  
Source audit branch: KeeyX-PES-New (selectively integrated into KeeyX-Claude)  
Source release: leeyx-body-v11

## Purpose

Continue the open PES18 binary/animation evidence investigation from PHASE383. The completed outer dt36 inventory found 1,670 directory members whose extension is .cpk. These nested player/face archives were not inspected by the outer .bin payload inventory. This phase scans their CPK headers and directory tables without repeating the targeted face/hair 100117 export or extracting child assets.

## Existing-work comparison

- PHASE381 already extracts and audits the exact 100117 face/high-hair/alternate-hair assets against the PES18 body.skl. That targeted work is retained and is not repeated here.
- tools/pes18_cpk_mapper.py inspects only representative face CPKs and selected face/hair companions. It is not a complete directory census of all dt36 child CPKs.
- tools/pes_model/cpk_nested_sample_inventory.py is a bounded sample probe, not an exhaustive scan; its older direct offset assumptions are not reused.
- tools/pes_model/pes18_release_nested_cpk_inventory.py scans CPKs nested in Release ZIP/APK members, not CPK members nested inside dt36_x36.cpk.
- The new scanner reuses the current sparse CRI UTF reader and the established CPK entry range helper instead of introducing a second CRI UTF parser.

## Implementation

New scanner: tools/pes_model/pes18_nested_cpk_directory_inventory.py  
Focused tests: tools/pes_model/tests/test_pes18_nested_cpk_directory_inventory.py  
Workflow: .github/workflows/pes18-dt36-nested-cpk-inventory.yml

For each .cpk member in the validated dt36 outer TOC, the scanner:

1. Normalizes and validates the TOC path; rejects absolute paths, drive-qualified paths, traversal components and duplicate entries.
2. Resolves the exact byte range using the existing CPK rule: min(ContentOffset, TocOffset) + FileOffset.
3. Validates the stored/extract sizes and checks the child CPK signature.
4. Reuses the verified raw/CRILAYLA entry decoder only when stored and extracted sizes differ.
5. Reads the child CPK header and referenced CRI UTF directory packets through a bounded range reader.
6. Records directory row counts, extension counts, .bin/.model/.skl paths, and names with animation-like extensions. The name/extension results are discovery clues only.
7. Enforces per-child size, per-packet read, total metadata-read and candidate-count limits. Oversized, malformed, unsupported and partial children remain visible in the report.

The scanner does not export nested player meshes, materials, skeletons, textures, database records or animation payloads. Original dt36 is read-only and is removed from the CI runner after the metadata artifact is uploaded.

## Source pin

| Source | Size (bytes) | SHA-256 |
|---|---:|---|
| dt36_x36.cpk | 1,720,875,070 | 182b30bb61f809f7ba70878afb45dbde122b8b177bf4d92b4ccee172bceac347 |

The workflow verifies this exact size and SHA-256 before parsing the outer directory.

## Tests and CI

Focused tests cover:
- Correct nested CPK range resolution when ContentOffset is larger than TocOffset.
- Parsed child-directory extension and path summaries.
- Unsupported nested signatures.
- Per-child size-limit behavior.
- POSIX and Windows-style path traversal/drive-qualified paths.

Workflow artifact: pes18-dt36-nested-cpk-directory-inventory.

The workflow must complete all three stages—focused tests, pinned source verification, and nested-directory inventory—before the artifact is treated as a completed scan. A failed or partial child CPK does not establish that its contents are absent.

The first full nested-directory run completed successfully:

- GitHub Actions run: 51705680123 (SUCCESS).
- Artifact: pes18-dt36-nested-cpk-directory-inventory, ID 17817366455.
- Exact pinned dt36 source size and SHA-256 passed verification before parsing.
- Outer dt36: 1,674 directory entries, including 1,670 child CPK archives.
- Child CPKs parsed: 1,670/1,670; partial/failed/skipped: 0.
- Nested directory entries parsed: 19,727.
- Metadata bytes read from child CPK headers and directory packets: 2,330,888 bytes.
- Child extension totals: 5,019 .model, 9,698 .dds, 3,340 .mtl, and 1,670 .xml.
- No child directory contained .bin or .skl entries, and no .mot/.anim/.anm/.motion filename candidates were found.
- Every child CPK is under common/character0/model/character/face/real/. The outer set contains 1,634 numeric CPK names, 35 referee CPKs, and polo_shirt001.cpk.
- Model names are overwhelmingly face_high_x360.model, hair_d_x360.model, and hair_high_x360.model (1,670 each); oral_x360.model appears in 9 child CPKs.

This confirms that the 1,670 dt36 children are face/appearance asset packages, not an obvious animation-clip collection. It does not prove that no animation bytes are embedded inside MODEL/other payloads; no child model payload has been decoded by this directory-only scan.

The first report did not carry the already-verified outer source digest into its source metadata field. The workflow/scanner follow-up now writes the verified release pin into that field and retains exact TOC metadata (stored size, extract size, file offset, entry ID, CRC) for model/skeleton/binary/animation-named candidates. That enrichment is intended to make the next targeted payload probe reproducible without rescanning or guessing paths.

## Evidence boundary

No nested child CPK is called an animation archive based only on its filename, CPK signature, .bin extension, string token, or directory structure. A plausible animation candidate still requires payload extraction under verified bounds, a format-specific container/track parser, mapping of every track to the exact PES18 body.skl bone namespace, interpolation and transform convention checks, and at least one independently validated non-bind-pose skinning result.

No production GLB, Android renderer, player assignment, roster, PESDB mapping, .Xsave, or main branch is changed by this phase.

## Integration note — KeeyX-Claude, 25 December 2026

This phase record is selectively integrated from `KeeyX-PES-New` into `KeeyX-Claude`; it is not a branch merge. The executable audit is configured to run against the direct Release assets `dt36_x36.cpk` and `dt32_x36.cpk` only. No `content.rar`, split archive, MINI.PATCH, STFS package, or external patch source is consumed. Source-branch workflow evidence recorded above is retained as provenance; the `KeeyX-Claude` workflow run is tracked separately and must pass before its result is treated as reproduced on this branch.

## KeeyX-Claude verification — 25 December 2026

- Target-branch workflow: [run 51783049871](https://github.com/keeyx666/Native-Project/actions/runs/51783049871) — **SUCCESS** on code commit `4be7868f6317df3a9382a8353e20f5efe207d62d`.
- Artifact `pes18-dt36-nested-cpk-directory-inventory`, ID `17847727643`, contains the actual target-branch reports: 1,670/1,670 nested CPKs parsed; 19,727 child directory entries; 5,019/5,019 model prefixes probed with WESYS at offset 0.
- Strict/diagnostic MODEL v19 result: 3,339 strict-valid; 1,670 geometry-valid but incomplete skinning; 10 rejected. Total 5,009 geometry-validated models, 13,239 geometries, 8,174,383 vertices, 11,402,718 triangles; 11,144 complete-skinning geometries and 2,095 unresolved `bone_indices_without_weights` geometries.
- DT32 `body.skl` extraction/parser: 76 unique bone records, parent chains acyclic and all float payloads finite. Crosswalk: 2,306 models have all model palette/active-weight/group names present by name; 2,703 have missing body.skl names; 10 have no validated palette.
- Family detail: `face_high_x360.model` 0/1,670 name-complete; `hair_d_x360.model` 1,660/1,670; `hair_high_x360.model` 646/1,670; `oral_x360.model` 0/9. Name overlap is not rig equivalence or runtime approval.
- Final gates remain false: full runtime render hierarchy, transform-space equivalence, animation track mapping, posed deformation, and production asset approval. No GLB/APK/player assignment/roster/career save was changed.
