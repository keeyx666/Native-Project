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
