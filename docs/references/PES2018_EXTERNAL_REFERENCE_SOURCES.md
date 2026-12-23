# PES 2018 — External Reference Sources

This document records third-party download links supplied for KeeyX research.
The links are source references only; the repository does not mirror or redistribute
the linked APKs, game data, or patch archives.

## Source list

| # | Reference | User-supplied short URL | Intended research area |
|---:|---|---|---|
| 1 | PES 2018 V22 | https://sfl.gl/ud0E | Base game / version reference |
| 2 | TEXT B INDO | https://sfl.gl/e9Q6K | Indonesian text / localization |
| 3 | FIX CALL NAME | https://sfl.gl/KNXxpO | Player call-name audio or data |
| 4 | MOD MENU GAMEBOX BY ARIES ACENG | https://sfl.gl/V7bU | Mod menu / UI reference |
| 5 | PES 2018 patch 2027 Elite Soccer | https://sfl.gl/zyHfwkC | Season / roster / patch reference |
| 6 | Patch Full Lisensi Season 2018 | https://sfl.gl/pZrRB7aM | Team and competition licensing reference |
| 7 | Patch Lisensi by Kabang | https://sfl.gl/ZeodljvK | Team and competition licensing reference |
| 8 | Patch pitch / rumput lapangan | https://sfl.gl/RPBUx | Pitch and grass assets |
| 9 | Patch conference press | https://sfl.gl/qFM00 | Press / presentation assets |
| 10 | Game PES 2018 | https://sfl.gl/OUBUif | Base game reference |
| 11 | PES 2018 Android APK (com.pes2018.port, filename indicates v1.0-22.12.1905) | https://www.mediafire.com/file/w2kcyrr0upatxw1/PES_2018_P_com.pes2018.port_V_v1.0-22.12.1905.apk/file | Android app / package and version inspection |
| 12 | bahasa_indo.zip | https://www.mediafire.com/file/52xk1o5lwvecy6i/bahasa_indo.zip/file | Indonesian localization assets |
| 13 | pes18_elitevippatch_upd2627_callname.zip | https://www.mediafire.com/file/2in69rm78gka1hq/pes18_elitevippatch_upd2627_callname.zip/file | Call-name patch / player audio or data |
| 14 | content.rar | https://www.mediafire.com/file/yg58ye0u2r4gmr7/content.rar/file | Game content / asset archive (contents unknown) |
| 15 | 0.zip (GitHub Release asset) | https://github.com/keeyx666/Native-Project/releases/download/leeyx-body-v11/0.zip | Technical comparison/reference only; not a PES18 production asset |

## Verification status

- The GitHub Release `leeyx-body-v11` has been checked directly. Its current manifest contains 35 assets, including `0.zip`, the seven `content.rar.part1`–`part7` files, split metadata, the callname ZIP, `bahasa_indo.zip`, and the PES18 port APK.
- GitHub Release asset sizes and SHA-256 digests have been recorded for these files. This confirms release metadata, not semantic contents.
- `0.zip`: 2,798,624 bytes; SHA-256 `04d642ba059d6912b5e0423793b9fcc8fb56e2b6f87938f4fab1c52bbd661699`. It is explicitly reference-only, as are model-v11 sources. Neither may be used as KeeyX production assets.
- `content.rar.split_metadata.json`: its 1,699-byte release asset and SHA-256 were downloaded and verified by the audit workflow. The metadata declares original `content.rar` size 11,761,530,964 bytes and original SHA-256 `da6ed76cc5e195fd83ffea07f60d49c9255abe9b8f1a8e880bd129981788e6ad`.
- All seven `content.rar.part1`–`part7` downloads were eventually verified against release SHA-256 digests. The archive was reassembled in metadata order; its 11,761,530,964-byte size and original SHA-256 `da6ed76cc5e195fd83ffea07f60d49c9255abe9b8f1a8e880bd129981788e6ad` matched the split metadata. 7-Zip identified RAR5 and reported `Everything is Ok` (42 files, 12 folders). Only the archive listing/integrity test were run; the 36 contained CPKs and save/profile files were not semantically extracted.
- `pes18_elitevippatch_upd2627_callname.1.zip` passed ZIP CRC testing and has seven entries, including nested `dt41_eng_all.cpk` (672,639,756 bytes), `dt40_all.cpk` (157,056,090 bytes), and `SAVE DATA/EDIT00000000/data.bin` (5,203,344 bytes). These nested assets are now being inspected separately; no player-ID crosswalk is yet verified.
- `bahasa_indo.zip` passed ZIP CRC testing and contains one nested CPK, `dt20_eng_x36.cpk` (445,191 bytes). Its actual language content has not yet been semantically identified.
- `0.zip` passed ZIP CRC testing and lists 69 reference files (63 `.fmdl`, five `.skl`, one `.bin`). Its body/face/hand/limb assets remain comparison-only; they are not PES18 production assets.
- The PES18 APK passed ZIP-container CRC testing and was structurally inventoried (manifest, DEX, native libraries and bundled language CPK entries). It was not installed, executed, or signature-verified; container metadata alone does not establish signer identity.
- Do not execute downloaded APKs or installers. The APK audit is limited to archive/container inspection; installation or execution is not part of the workflow.
- Public redistribution of proprietary game APKs, original game assets, or patches requires authorization from the relevant rights holders. This document records source references; it is not a redistribution grant.

## Intended next checks

1. Resolve each short URL and record its final destination and response metadata.
2. Verify archive integrity and inspect file listings without executing binaries.
3. Identify which items contain reusable audio, player data, text, pitch, or UI assets.
4. Compare candidate assets with the existing PES 2018 Release CPK inventory.
5. Import only assets that are technically compatible and authorized for the intended use.


## STFS package-format clarification (2026-12-23)

The first per-member inspection of the reassembled RAR exposed a format-layer distinction: the 36 members whose filenames end in .cpk begin with the STFS content-package magic CON (space), not the CRI CPK magic. Their extracted byte counts and RAR CRC32 values matched the archive listing. This is not evidence that the packages are corrupt; the outer files are Xbox 360 STFS containers that hold inner CPK payloads.

The PES 2018 patch format reference in https://github.com/sharifhidayatulloh/pes2018-recomp/tree/pes2018 documents the expected PES 2018 Europe title ID 0x4A3007D3, STFS CON/LIVE/PIRS packages, inner CPK payloads, and DpFileList.bin. The KeeyX audit implementation uses this only as a technical format reference; no upstream Android code or external game assets are imported into production.

The audit scripts now separate the layers:
1. Verify the outer RAR member size and CRC32.
2. Parse the STFS header, enforce the PES 2018 title ID/content type and supported hash-table layout, and validate the header SHA-1, file table, block chain, and per-block SHA-1 hashes.
3. Read the inner CPK header and referenced CRI UTF directory packets by bounded random access, then record directory paths and extension counts.
4. Retain path-derived audio/voice matches as candidates only. Compressed CPK payload entries are not decoded, and no audio is semantically auditioned by this audit.

The initial direct-CPK assumption failed closed and did not mark any of the 36 files as corrupt. The new STFS-aware workflow must pass its tests and complete all 36 package inventories before this container audit can be marked complete. The separate EDIT00000000 save candidate and DpFileList.bin are tracked independently; neither is treated as a player-ID mapping until its own structure and identifiers are verified.


## Latest PES18 content archive priority — 2026-12-23

The current reference bundle to prioritize for PES18 asset discovery is the **latest `content.rar`** published in Release `leeyx-body-v11`, supplied as the ordered volumes `content.rar.part1` through `content.rar.part7` plus `content.rar.split_metadata.json`.

Live GitHub Release metadata confirms the latest split set was uploaded on 2026-12-23 (UTC): part 1 at 08:28, subsequent parts through part 7 at 08:43, and split metadata at 08:45. The seven volumes total **11,761,530,964 bytes**. The reassembled archive SHA-256 is `da6ed76cc5e195fd83ffea07f60d49c9255abe9b8f1a8e880bd129981788e6ad`.

The archive listing contains 42 files and 12 folders. Its important content includes 36 `00-ELITTEE_SOOCCER.cpk` through `35-ELITTEE_SOOCCER.cpk` entries, `DpFileList.bin`, two title-update files, `ContentCache.pkg`, an `EDIT00000000` save, and a profile file. The 36 `.cpk`-named members are **outer Xbox STFS CON packages**, not raw CRI CPK files. Each wraps an inner CPK payload.

### Audit scope and current evidence boundary

The current read-only audit pipeline is `tools/pes_model/cpk_archive_batch_audit.py` plus `tools/pes_model/stfs_cpk_audit.py` and `tools/pes_model/cpk_sparse_utf_inventory.py`. For each of the 36 packages, it is designed to:
1. Extract one package at a time from the RAR and verify its declared size, archive CRC32, and STFS magic.
2. Validate the STFS header/hash-table layout, PES18 title ID `0x4A3007D3`, DLC content type, file table, block chains, and every inner-package data-block SHA-1.
3. Verify the inner CPK magic and SHA-256/CRC32, then sparse-read bounded CRI UTF packets to inventory CPK directory paths and extension counts.
4. Keep filenames and path-based model/audio matches as candidates only.

A complete pass of this pipeline proves package and directory integrity, **not** that compressed model, texture, animation, or save payloads have been decoded or semantically validated. The CPK payload entries remain a separate extraction/decoder stage. Do not call the archive "fully audited" until the 36-package batch report shows all outer packages verified, all STFS packages verified, and all inner CPK directories parsed. Do not claim a full PES18 player model until its mesh, material, rig weights, bind transforms, and animation have independently passed their validation gates.

The 12 standalone `dt32`–`dt90` release CPK files are a separate reference set. Their previous inventory is useful for comparison but is **not a substitute for the newest `content.rar` bundle**. The newest `content.rar` must be checked first when searching for additional PES18 production candidates. No proprietary archive member is to be copied into Android production assets without compatibility, provenance, and authorization checks.
