# PHASE387 — PES18 Face-Skeleton Versioned Source Gate

Date: 2026-12-25  
Repository: keeyx666/Native-Project  
Working branch: KeeyX-PES-New

## Why this phase exists

PHASE386 established that 31 distinct face-specific skf_* names used by the dt36 face MODEL palettes are absent from the exact PES18 Xbox 360 dt32 body.skl. The next question is whether those names identify a separate face rig or whether the body skeleton was expected to contain them.

This phase compares the missing names against the existing legacy face.skl audit records. It does not substitute that legacy skeleton into the PES18 model pipeline.

## Exact name-family correspondence

The dt36 batch crosswalk found these 31 missing face-specific names:

- skf_brow_i_l, skf_brow_i_r
- skf_brow_o_l, skf_brow_o_r
- skf_cheek_l, skf_cheek_r
- skf_cheek_s_l, skf_cheek_s_r
- skf_doublechin
- skf_eyelid_b_l, skf_eyelid_b_r
- skf_eyelid_t_l, skf_eyelid_t_r
- skf_glabella, skf_jaw
- skf_lip_b_c, skf_lip_b_l, skf_lip_b_r
- skf_lip_s_l, skf_lip_s_r
- skf_lip_t_c, skf_lip_t_l, skf_lip_t_r
- skf_lip_volume
- skf_nasolabialfold_t_l, skf_nasolabialfold_t_r
- skf_nose, skf_nosewing_l, skf_nosewing_r
- skf_orbicularisoculi_b_l, skf_orbicularisoculi_b_r

All 31 exact strings appear in the supplied Body Global Model v11 face.skl name table recorded by PHASE214. PHASE215 also maps a 33-bone facial.fmdl embedded palette by exact name to that same 49-record face.skl; the other two shared names are sk_neck and sk_head.

The additional dt36 helper dsk_hair is not part of that 31-name face-specific set and is also absent from the PES18 body.skl.

This exact name correspondence strongly suggests that the dt36 facial meshes expect a separate face-bone namespace or a combined face/body rig. It does not prove that the old face.skl is the correct source for these PES18 assets.

## Legacy face.skl evidence — comparison only

The old audited file is:

- Source path: Assets/pes16/model/character/common/face.skl inside the separate New Body Global Model v11 comparison archive.
- Size: 3,409 bytes.
- SHA-256: 869d1c481cd311444734e91764c9713f52fe994db5eb616b416dfe8793e2c11b.
- Header: magic 12, 49 records, 56 bytes per record.
- PHASE214 found all names non-empty, parent indices in range, no parent cycles, and finite 12-float transform payloads.
- Topology: 45 records have parent -1 and four records have non-root parent indices.
- PHASE215 reports 33 facial.fmdl embedded bones, 4 skinned meshes, 1,600 skinned vertices, valid active influence resolution by exact name, and all 33 names occurring exactly once in this 49-record face.skl name table.

Important limitation from PHASE215: the FMDL embedded hierarchy and SKL parent-index table are not identical. The recorded name mapping is not a license to copy parent indices or reuse transform matrices without an independent same-version check.

## Why the legacy face.skl is not promoted

- The file comes from a separate Body Global Model v11 comparison archive, not from the pinned PES18 dt32–dt36 CPK source.
- The archive path contains Assets/pes16, but path labels alone do not establish the version of every member.
- PHASE340 proved that the Body Global v11 archive's body.skl member is byte-identical to a PES21 175-bone body.skl reference despite its legacy PES16 path. This demonstrates why the packaging path cannot be used as version proof.
- PHASE259 describes PES2021 face.skl, face_anim_skel.ask and face_render_skel.ask evidence. Those are useful later-version references, not direct PES18 X360 extraction.

The legacy face.skl therefore remains a name-family comparison reference only. It is not copied, aliased, or used to fabricate missing PES18 joints, parent links, or inverse-bind matrices.

## Current PES18 base-release source coverage

Across the pinned dt32–dt36 base CPK inventory:

- dt32 contains the exact body.skl entry used in PHASE386.
- dt33, dt34 and dt35 do not provide a separate face.skl in their parsed CPK directory inventories.
- The 1,670 nested dt36 face CPKs contain MODEL/MTL/DDS/XML entries but no .skl entries.

This rules out a separately named face.skl inside the scanned dt32–dt36 base-release directory tables. It does not rule out a rig embedded in MODEL payload data, a skeleton/animation resource in an additional PES18 patch CPK, or another same-version archive.

## Additional same-release CPK source audit

To avoid downloading or re-running the old 12-archive inventory, the existing successful 12-CPK metadata artifact from run 50537200594 was re-used. The artifact was a compact 42 MB metadata archive and its TOC reports were read directly. The seven additional release CPKs were independently confirmed against their stored size and SHA-256 values:

| CPK | Bytes | SHA-256 | TOC rows | Observed entry types |
|---|---:|---|---:|---|
| dt40_all.cpk | 156,810,330 | d47885e08f2f356f3397722fa2804fb5694d93975369afc936ba63b5fed61f7b | 39 | 4 ACB, 3 AWB, 30 BIN, 1 XML |
| dt41_eng_all.cpk | 564,536,076 | fb5acc5f17c96b8b23ce0215cbc1ecf62750c4ee7b0c95b1a4c74876aa7b44cb | 10 | 5 ACB, 5 AWB |
| dt42_x36.cpk | 68,122 | caf501f13f72f86cec5be8a56abb70ad5912a5c287b156e8d2cb80bec86a2807 | 6 | 6 BIN |
| dt43_eng_x36.cpk | 264,302 | bfdef6cb5b1bad2bfff78fe3fd348d92e0300daa839ba7da3495442078671629 | 3 | 1 BIN, 2 XML |
| dt44_all.cpk | 881,862,840 | e4ef242f511dab103804ed4e2e62ff464840b8ba402a7e043e748568a6f5e87e | 89 | 67 ACB, 18 AWB, 4 BIN |
| dt70_x36.cpk | 416,431,776 | 6bc70f45d0f3bad14b5b67c86eb5de917ccabbb7e95843944da0da4e62daa095 | 16 | 16 USM |
| dt90_x36.cpk | 1,819,080 | 2900002264f39493102116593be050b882a8099c588d661dee216963ab39b786 | 522 | 8 BIN, 1 DDS, 258 JSON, 253 LUA, 1 PNG, 1 TXT |

No TOC entry in these seven additional CPKs uses .skl, .mot, .anim, .anm, .motion, .model, or .fmdl. The 30 dt40 BINs are localized EditPlayerName/EditTeamName resources. The six dt42 BINs are sound configuration files, dt43 contains rc_config.bin, and dt44 BINs are chant/team-direction lists. The eight dt90 BINs are debug controller/player-icon resources. Thus none of these named binary entries is a separately named PES18 face skeleton or animation clip.

### Focused dt90 Anime debug-reference audit

Rather than bulk-extract dt90, a separate bounded workflow verified its exact size/SHA-256, parsed all 522 TOC entries, and extracted only 48 Lua/JSON Anime debug and user-test files (2 MiB total limit). Run 51710255982 completed SUCCESS on 25 December 2026.

Artifact: pes18-dt90-anime-debug-reference-audit  
Artifact ID: 17817544802  
Artifact SHA-256: 29eaa588dcd225d4c286d63e57b73464dfb5718850d862cce23cdc5a79e3a767

The extracted debug/test content yielded:
- 421 registry entries across the selected Lua debug menus (not all are animation controls).
- 13 manual bone rotation controls in menuDataAddBoneRot.lua; they target hip/belly/chest, upper arms, forearms and hands. Their step is 0.5 degrees; the observed limits are ±45 degrees for torso/upper-arm channels and ±90 degrees for forearm/hand channels. The file also has edit/rotation toggles and reload controls.
- 3 named Anime-mode debug members in menuDataAnime.lua: AnimeMoveMode, useAnimeTrans, and defenceAnimeCheck (plus the separate display-player toggle).
- 88 frame-angle movement test records across animeAutoMove.json (24), animeAutoMoveDribble.json (4), animeAutoMoveGk.json (25), and animeAutoMoveStep.json (35). The records include frame, angle, target XYZ, speed type, move type and move mode.

These are useful engine/debug interface and movement-test parameters. They are not a skeletal animation file format: no clip container, bone-index track table, keyframe transform stream, interpolation mode, or face-skeleton record set was decoded. The workflow records animation_clip_or_track_decoded=false and face_skeleton_source_found=false.

The additional CPK TOCs and dt90 debug files therefore do not close the PES18 face-skeleton source gap. They do provide a concrete list of engine-facing debug controls and movement-test fields for a future runtime animation investigation.

## Next required evidence

1. Search the remaining same-version PES18 base/patch CPKs and legal source packages for face.skl, face animation/render skeleton assets, or an equivalent face-rig container.
2. Verify exact release/platform identity and source hashes before parsing any candidate.
3. Compare all 31 skf_* names, dsk_hair, the body-shared sk_head/sk_neck/sk_chest anchors, record indices and parent tables.
4. Preserve body SKL parentage, face SKL parentage, animation-rig parentage and render hierarchy as separate concepts until same-version evidence links them.
5. Decode at least one PES18 face animation clip and validate a known posed deformation before any skinned GLB/renderer promotion.

No source skeleton, face model, animation asset, GLB, player registry, roster entry, Android runtime asset, or .Xsave is changed by this phase. The face-skeleton and animation gates remain closed.


## Follow-up source-target correction (PHASE390)

A subsequent review identified the dedicated `dt13` animation archive family as an important gap in the prior search coverage. The PC `dt13_x64.cpk` file list contains face `.ask` / `.frig` character assets and numerous `.gani` clips. That evidence is a PC discovery lead only; it does not verify the Xbox 360 archive. Accordingly, the absence findings above apply only to the CPKs enumerated in this phase and must not be read as a claim that PES18 lacks face-rig or facial-animation assets. The X360 `dt13_x36.cpk` source gate and bounded investigation plan are recorded in [PHASE390](PHASE390_PES18_DT13_FACE_ANIMATION_SKELETON_TARGET_DISCOVERY.md).
