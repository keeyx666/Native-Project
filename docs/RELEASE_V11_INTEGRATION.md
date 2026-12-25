# KeeyX Release v11 integration

- Release `leeyx-body-v11`: live Release contains 57 assets. The Android on-demand catalog includes 34 verified assets (27 direct dt*.cpk files plus the existing selected non-DT assets), totaling 8,951,693,503 bytes.
- Manifest records exact byte sizes, SHA-256 digests, GitHub asset IDs, and release download URLs.
- `ReleaseAssetManager` downloads a selected asset to private app storage, resumes with HTTP Range where supported, verifies exact size and SHA-256, then promotes the verified temporary file.
- Existing `DataPackManager` (DATA/KOMENTATOR) is intentionally untouched.
- Assets are not extracted or activated automatically; archive contents and game compatibility must be inventoried before wiring them into gameplay.
- The APK does not bundle the selected 8.95 GB catalog. Downloads must be user-selected and storage-aware.
- This does not certify complete skinned player models or FMDL/CPK runtime compatibility.

## Direct DT source update — 25 December 2026

- Live Release metadata now exposes 27 direct dt*.cpk assets. The on-demand Android catalog and manifest contain all 27, each with the current GitHub asset ID, exact size, SHA-256 digest, and canonical Release download URL.
- The catalog contains 34 selected Release assets in total. It does not list removed/stale New.Body.Global.Model.v11.zip and does not substitute the reference-only 0.zip.
- A metadata-only CPK TOC workflow verifies the 13 newly uploaded DT assets. A separate DT10 workflow downloads only dt10_x36.cpk, extracts the ten exact PESDB entries to ephemeral job storage, and publishes only payload hashes and record-alignment metadata.
- No direct DT CPK is bundled into the APK or automatically extracted/activated. No content.rar volume is part of either workflow.
- DT10's Player/Team/PlayerAssignment identity tables are validated as X360 big-endian at zero-prefix alignment; the remaining seven DT10 tables and full player attribute semantics are still gated.
## DT13 face-animation source audit — 25 December 2026

- Direct Release asset `dt13_x36.cpk` is pinned at 25,397,832 bytes and SHA-256 `83b1d65d8d36508f925846d25a0f696b8354e63b0f86b8de55e77a00b07eb766`. Its 376-entry TOC inventory, stored bounds, and payload hashes are preserved under `docs/phases/data/PHASE399_DT13_X36_*`.
- Phase399 evidence identifies 181 player-face GANI clips (166 Base + 15 Add), separate from 125 Hand clips; the Face rig uses 31 ASK bones, 32 FRIG units, and 59 explicit channel descriptors. Explicit FRIG arrays provide the crosswalk; channel-index-equals-bone-index is not assumed.
- Source-level animation evidence only. Full 3D ASK bind transforms/axis convention, timing semantics, the render/animation lip-offset discrepancy, same-version face mesh/weights, real vertex deformation, and production GLB/APK approval remain open or blocked. No career save, roster, or APK assets changed.
- CI workflow `.github/workflows/pes18-dt13-animation-payload-audit.yml` verifies the direct Release asset and payload hashes and runs the Phase399 snapshot regression test. Its payload pass does not itself reproduce semantic ASK/FRIG/GANI decoding.

## DT36 nested face MODEL and DT32 body.skl audit — 25 December 2026

- Direct Release source pins: `dt36_x36.cpk` 1,720,875,070 bytes / SHA-256 `182b30bb61f809f7ba70878afb45dbde122b8b177bf4d92b4ccee172bceac347`; `dt32_x36.cpk` 267,567,962 bytes / SHA-256 `4e073f19b0e4faaa34cb87f1dfe5f135b89ba122fb926b5f63383ba7c2f3897b`.
- Phase384 source evidence: 1,670/1,670 child CPK directories parsed; 19,727 child directory entries; 5,019 `.model` files. No `.bin`, `.skl`, `.mot`, `.anim`, `.anm`, or `.motion` child entries were found in those child TOCs. Directory names are discovery only.
- Phase385 source evidence: all 5,019 model wrappers had offset-zero WESYS evidence. 3,339 strict MODEL v19 models passed; 1,670 passed geometry/structure only with incomplete skinning descriptors; 10 hair_d files remain rejected by the normal/tangent length gate. Across 5,009 geometry-validated models: 13,239 geometries, 8,174,383 vertices, 11,402,718 triangles, 11,144 complete-skinning geometries and 2,095 unresolved `bone_indices_without_weights` geometries.
- Phase386 source evidence: exact DT32 `body.skl` parses as 76 unique bones. Name-only crosswalk finds 2,306 models with all palette/active-weight/mesh-group names present (1,660 `hair_d` + 646 `hair_high`); 2,703 models have missing names. Thirty-one face `skf_*` names plus `dsk_hair` are absent from body.skl. This does not prove matching face rig hierarchy, matrix semantics, animation, or runtime compatibility.
- The integrated workflow `.github/workflows/pes18-dt36-nested-cpk-inventory.yml` reruns the direct DT36 nested inventory, strict/diagnostic MODEL census, and body.skl crosswalk on `KeeyX-Claude`. Source-branch run results remain provenance until the target-branch CI run passes. No GLB, APK, roster, career save, or production asset was created/modified.

## KeeyX-Claude verification — 25 December 2026

- Target-branch workflow: [run 51783049871](https://github.com/keeyx666/Native-Project/actions/runs/51783049871) — **SUCCESS** on code commit `4be7868f6317df3a9382a8353e20f5efe207d62d`.
- Artifact `pes18-dt36-nested-cpk-directory-inventory`, ID `17847727643`, contains the actual target-branch reports: 1,670/1,670 nested CPKs parsed; 19,727 child directory entries; 5,019/5,019 model prefixes probed with WESYS at offset 0.
- Strict/diagnostic MODEL v19 result: 3,339 strict-valid; 1,670 geometry-valid but incomplete skinning; 10 rejected. Total 5,009 geometry-validated models, 13,239 geometries, 8,174,383 vertices, 11,402,718 triangles; 11,144 complete-skinning geometries and 2,095 unresolved `bone_indices_without_weights` geometries.
- DT32 `body.skl` extraction/parser: 76 unique bone records, parent chains acyclic and all float payloads finite. Crosswalk: 2,306 models have all model palette/active-weight/group names present by name; 2,703 have missing body.skl names; 10 have no validated palette.
- Family detail: `face_high_x360.model` 0/1,670 name-complete; `hair_d_x360.model` 1,660/1,670; `hair_high_x360.model` 646/1,670; `oral_x360.model` 0/9. Name overlap is not rig equivalence or runtime approval.
- Final gates remain false: full runtime render hierarchy, transform-space equivalence, animation track mapping, posed deformation, and production asset approval. No GLB/APK/player assignment/roster/career save was changed.
