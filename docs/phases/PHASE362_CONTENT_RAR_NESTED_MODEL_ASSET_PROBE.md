# PHASE362 — Latest content.rar Nested Model / Rig / Texture Probe

Date: 2026-12-23  
Branch: `KeeyX-Update`  
Prepared against: `bd14102e04512e43373d13cdc76a55888244b6a8`

## Source priority

The seven ordered files `content.rar.part1` through `content.rar.part7` from the live `leeyx-body-v11` Release are the current PES18 archive source. They must be reassembled in the exact order and verified against both each GitHub Release digest and `content.rar.split_metadata.json` before parsing. The outer RAR contains 36 STFS CON/LIVE/PIRS packages; the `00-ELITTEE_SOOCCER.cpk` through `35-ELITTEE_SOOCCER.cpk` names are inner payload entries, not proof that they are raw CRI CPK files until their STFS wrapper has been validated.

## Added bounded payload probe

`content_rar_model_asset_probe.py` reuses the strict STFS reader and the bounded CRI UTF packet reader. It rechecks each outer package CRC and STFS metadata, validates the PES18 title ID and persistent DLC layout, reads each inner CPK TOC, and discovers asset candidates by extension and relevant character/animation path context.

Candidate classes include MODEL/FMDL meshes, SKL skeletons, MTL materials, DDS/FTEX/image textures, motion/animation files, and character-associated binary metadata. It records each candidate's exact archive path, CPK offsets, sizes, prefix bytes, and interpreted prefix class. Payload bytes are read through the STFS block reader, which verifies the STFS block hashes for the touched ranges.

Only entries where stored size equals extract size are eligible for raw extraction. The extraction limits default to 32 MiB per file, 64 MiB per STFS package, 512 MiB across the archive, and 4,000 candidates per package. Compressed CPK entries, invalid offsets, and over-limit assets are recorded with explicit skip reasons. No guessed compression decoder, guessed bone mapping, or player identity join is applied.

## Post-extraction validation

The workflow should run the existing strict WESYS decoder on raw candidates, then batch-validate decoded MODEL v19 files and rank active torso-bone evidence. FTEX headers are inventoried separately; header observations do not claim a texture codec or complete mip interpretation. A candidate torso still requires anatomical visual review, verified material/UV bindings, exact skeleton/weight/inverse-bind correspondence, and a posed deformation check before production integration.

## Safety / production boundary

All extracted files are research evidence under CI reports. Nothing is copied into Android production assets by this probe. The current procedural Filament blockout remains separate until a complete PES18 player asset passes every integration gate.

## Results from the first verified latest-archive run

The first full run of `PES2018 Extra Release Asset Audit` completed its outer archive and STFS gates on 2026-12-23:

- Seven `content.rar.part1`–`part7` files each matched live Release size and SHA-256.
- Reassembled RAR5 size and original SHA-256 matched `content.rar.split_metadata.json`; 7-Zip reported the archive test `Everything is Ok`.
- All 36 RAR CPK-named members passed outer CRC/size validation and STFS package verification (36/36).
- The existing sparse inner CPK reader resolved complete directory TOCs for 19/36 packages. Sixteen were partial; one inner CPK header/UTF parse failed. Therefore the inner-directory coverage status remains `partial`, not a full 36/36 CPK parse.
- CPK 21 and CPK 32 contain large MODEL/MTL/DDS inventories, but the path samples are dominated by stadium, advertising, TV, and background resources. They are not evidence of 252 or 136 player-body models. CPK 11 has pitch/stadium candidates.
- The first save-data step exposed that the RAR member named `DpFileList.bin` is itself a STFS `CON ` container, not the 48-byte record table. The audit now extracts and verifies the inner `DpFileList.bin` from that STFS wrapper before parsing it.

The follow-up workflow step now runs the bounded model/rig/texture candidate extractor over all 36 packages, then performs strict WESYS decoding, MODEL v19 structural checks, torso-bone evidence ranking, FTEX header inventory, and FMDL mesh descriptor inventory. Candidate extraction is capped at 32 MiB/file, 64 MiB/package, and 512 MiB total. It records unresolved TOC packet previews and CPK header bytes to support a later format-specific parser; partial TOCs are not silently promoted to complete results.

No asset from `content.rar` is copied into the Android production asset folder by this audit. A candidate must still pass mesh anatomy, skin-weight/bone palette, inverse-bind, material/UV, texture decode, animation and on-device rendering checks before production use.
