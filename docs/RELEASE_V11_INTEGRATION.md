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
