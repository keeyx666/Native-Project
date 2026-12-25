# PHASE390 — PES18 DT13 Face Animation and Skeleton Source Target Discovery

Date: 2026-12-25  
Repository: keeyx666/Native-Project  
Working branch: KeeyX-PES-New

## Objective

Reassess the still-open PES18 face-skeleton and animation-clip source search after PHASE387. The dt32–dt36 and selected additional CPK scans were useful, but they did not cover the dedicated dt13 animation archive. This phase records dt13 as the next high-priority source target without claiming that PC and Xbox 360 assets are interchangeable.

## Newly identified PC archive evidence

A public PES 2018 file-list reference identifies `dt13_x64.cpk` as containing player animation data and lists the following exact PC paths:

- `common/anime/FoxAnim/Face/CharacterAssets/face_anim_skel.ask`
- `common/anime/FoxAnim/Face/CharacterAssets/face_render_skel.ask`
- `common/anime/FoxAnim/Face/CharacterAssets/face_skel.frig`
- Numerous `.gani` files below `common/anime/FoxAnim/Face/Animations/Add/` and `.../Base/`
- `common/anime/FoxAnim/Body/CharacterAssets/body_anim_skel.ask`
- `common/anime/FoxAnim/Body/CharacterAssets/body_high_skel.ask`
- `common/anime/FoxAnim/Body/CharacterAssets/body_render_skel.ask`
- `common/anime/FoxAnim/Body/CharacterAssets/body_skel.frig`
- Body animation payload families such as `body_anime_file0.mtar` through `body_anime_file9.mtar`
- Animation metadata under `common/anime/Mbinfo/bin/`, including `Animation.bin` and `Animetable.bin`

Reference: [Rigged Wiki — Pro Evolution Soccer 2018/File List](https://implyingrigged.info/wiki/Pro_Evolution_Soccer_2018/File_List).

This is a **PC dt13_x64 file-list lead only**. It provides strong direction for a source search, but it is not byte-level evidence for the Xbox 360 build. It does not establish that the X360 release uses the same files, names, binary layouts, skeleton record counts, or animation encoding.

## Why this changes the search order

PHASE387 scanned dt32–dt36 and seven additional CPKs (dt40–dt44, dt70 and dt90). The dt36 nested face CPK tables did not list separate SKL or animation clip files. The selected additional CPK TOCs likewise did not list named `.skl`, `.mot`, `.anim`, `.anm`, `.motion`, `.model`, or `.fmdl` entries.

That result must be scoped to the archives actually scanned. It does **not** mean that PES18 has no facial rig or animation clips. The dt13 archive family was not part of the prior 12-CPK metadata artifact or the dt32–dt36 nested CPK census.

The PC depot manifest independently confirms that a `Data/dt13_x64.cpk` is distributed with the PC game, but PC depot presence does not prove any X360 file size or hash.

## Required Xbox 360 source gate

The next input must be the exact `dt13_x36.cpk` extracted from a legally obtained PES18 Xbox 360 game image or supplied from the user's own game files. Do not substitute `dt13_x64.cpk`, a PES2021 asset, a modded CPK, or an unverified download.

The existing GitHub Release tag `leeyx-body-v11` has no loose `dt13_x36.cpk`. Its seven-part `content.rar.part1`–`part7` archive has now been reassembled from the exact release assets and its original size/SHA-256 and 7-Zip integrity test verified.

### content.rar root TOC search (bounded result)

The verified RAR contains 36 Xbox STFS packages. The first root CPK TOC recovery pass established:
- Outer package size/CRC: 36/36 verified.
- STFS package identity/layout/block hashes: 36/36 verified.
- Inner CPK directory TOCs: 35/36 parsed; package index 3 (`03-ELITTEE_SOOCCER.cpk`, inner CPK SHA-256 `5a9a831b6375e497e9edda846cc8d8c61f11a9f7422f3b71ca5f044cc2f7e604`) remains unresolved with `invalid CRI UTF table in packet b'CPK '`.
- Exact path text search in the 35 usable TOCs: zero `dt13` matches.
- The 145 entries using skeleton/animation extensions are in staff/cameraman/steward/coach stadium-background paths in package index 1, plus one `common/character1/model/character/body/body.skl` in package index 5. No face player `.gani`, `.ask`, `.frig`, or `.skl` path was found in those 35 root TOCs.
- Those 35 TOCs also declare 4,890 nested `.cpk` entries. Package index 16 (`16-ELITTEE_SOOCCER.cpk`, 1,439,908,184 bytes, SHA-256 `526136a125954f63d6e122ad506158cb0ba63e9fd936fb609ac54c781d797571`) contains 983 per-player face CPK paths under `common/character0/model/character/face/real/`.

This is a **partial root-TOC negative**, not proof that `content.rar` has no dt13 or face-animation data: one root CPK is unresolved, and the 983 per-player face child CPK TOCs still need inspection. A bounded nested-face CPK scanner was added to the existing recovery workflow. It uses the parent CPK ContentOffset + FileOffset calculation with bounds checks, and reads through the STFS block hash-verifying range reader. It only reads child CPK headers/TOCs; no child payload is extracted. The corrected run is being validated before its child inventory is treated as evidence.

A separate Release tag, `pes2018-reference-sources`, was also found. Its `PES2018_EXTERNAL_REFERENCE_SOURCES.md` file lists two owner-supplied shortened links labelled `PES 2018 V22` and `Game PES 2018` for base-game/version research. The document explicitly says their destinations, versions, filenames, archive formats, sizes, and hashes have not been independently verified. These are **base-game source leads, not direct CPK files**; neither link is currently evidence that an Xbox 360 `dt13_x36.cpk` is present. The short-link destinations could not be resolved by the current web retrieval path and must be verified before any download or import. Reference: https://github.com/keeyx666/Native-Project/blob/pes2018-reference-sources/docs/references/PES2018_EXTERNAL_REFERENCE_SOURCES.md.

Before any parsing, record:

1. The exact source filename and extraction provenance.
2. Exact byte size and SHA-256.
3. CPK header values, compression codec, and a complete directory-table parse.
4. Any enabled CPK per-entry CRC validation.
5. Exact entry paths and stored/extracted sizes for all `.ask`, `.frig`, `.gani`, `.mtar`, and relevant animation metadata entries.

The source archive must be pinned before extraction or format inference begins.

## Planned bounded investigation after the X360 archive is available

1. Inventory the complete dt13 X360 TOC; do not limit the search only to filenames that match the PC list.
2. Extract and hash the three face character assets if present: `face_anim_skel.ask`, `face_render_skel.ask`, and `face_skel.frig`.
3. Inventory all Face `.gani` clips and identify their exact source names, sizes, headers, and shared skeleton references.
4. Inspect body `.ask`, `.frig`, and `.mtar` assets separately from face assets; retain the rig namespaces as distinct until a crosswalk is proven.
5. Decode at least one facial clip far enough to locate bone/joint tracks, frame/key data and interpolation evidence, then compare its track names or indices with the exact source skeleton.
6. Validate one known facial pose/deformation before considering any export or renderer integration.

If the X360 dt13 TOC differs from PC, follow the X360 inventory and its source evidence rather than forcing the PC path list onto it.

## Outcome and guardrails

The dedicated animation package family has now been identified as the highest-priority next source to obtain and inspect. No X360 dt13 file has yet been source-verified or parsed; no face skeleton or `.gani` clip has been decoded in this phase.

The PC file list is a discovery reference only. It cannot fill the 31 missing `skf_*` names or `dsk_hair` from PHASE386, and it cannot authorize reuse of legacy face.skl records.

No model bytes, skeleton transforms, parent indices, animation channels, GLB, player identity, roster entry, Android runtime asset, or `.Xsave` are changed by this phase.

`face_skeleton_source_found`, `animation_clip_or_track_decoded`, `animation_tracks_mapped`, `posed_deformation_validated`, and `production_asset_approved` remain false for the PES18 Xbox 360 asset pipeline until exact X360 source evidence passes the required gates.
