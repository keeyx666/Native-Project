# PHASE395 — PES2018 FACE Animation Source Gate

Date: 25 December 2026  
Repository: keeyx666/Native-Project  
Working branch: KeeyX-PES-New  
Base commit: 4b97942f2f207d6f55990e2782d9433a73c234a8  
Scope: one-batch source-availability verification and fail-closed animation readiness gate

## Outcome

**BLOCKED — the exact PES2018 Xbox 360 animation source dt13_x36.cpk is not available as a loose asset in the pinned Release leeyx-body-v11.**

This phase closes every check that can be completed from the already-pinned repository evidence. It does not claim that a real X360 facial animation clip has been decoded. The missing source is a hard dependency, not a parser implementation detail that can safely be guessed.

Machine-readable result: assets/pes18-x360-model-audit/face-animation-source-gate.json.

## Source check

The GitHub Release asset manifest for leeyx-body-v11 was checked. Its loose X360 CPK assets include dt32_x36.cpk through dt36_x36.cpk, plus dt42_x36.cpk, dt43_eng_x36.cpk, dt70_x36.cpk, and dt90_x36.cpk. Other CPK assets include dt40_all.cpk, dt41_eng_all.cpk, and dt44_all.cpk.

There is no loose dt13_x36.cpk asset in that Release listing. This check reads Release metadata only. It does **not** reopen the multipart content.rar, inspect the mini-patch ZIP, repeat the root CPK audit, reparse the 983 child CPK TOCs, or re-extract player 100013.

PHASE390's PC file-list lead names these likely face assets:

- common/anime/FoxAnim/Face/CharacterAssets/face_anim_skel.ask
- common/anime/FoxAnim/Face/CharacterAssets/face_render_skel.ask
- common/anime/FoxAnim/Face/CharacterAssets/face_skel.frig
- common/anime/FoxAnim/Face/Animations/Add/*.gani
- common/anime/FoxAnim/Face/Animations/Base/*.gani

These names are useful discovery hints only. A PC dt13_x64.cpk or PC asset sample cannot be used as an X360 source substitute: platform provenance, binary layout, joint namespace, and animation encoding have not been proven equivalent.

## Existing evidence retained

### Binary payload inventory

PHASE383 already inventoried 1,884 .bin entries from the pinned dt32–dt36 CPK sources. A total of 1,883 entries were decoded for bounded header inventory; one WESYS wrapper remained unresolved. The tool deliberately kept payloads classified as unclassified_bin_payload. No entry was promoted to a production animation clip, and no track/keyframe schema was established.

### Face rig candidate

PHASE394 validated the 40-bone FACE candidate and 45-node render hierarchy against the pinned reference. CPU skinning processed 2,258 vertices. A controlled synthetic jaw rotation moved 2,253 vertices, proving that the candidate CPU deformation path responds to a controlled pose.

That result is **not** a recovered PES2018 animation. It does not prove the real clip's track indices, keyframes, interpolation, timing, or engine runtime conventions.

### Latest checkpoint CI

- PHASE394 batch workflow: run [51753728130](https://github.com/keeyx666/Native-Project/actions/runs/51753728130) — **SUCCESS** on 4b97942f2f207d6f55990e2782d9433a73c234a8.
- Evidence artifact: pes18-face-rig-one-batch-validation, ID 17835317652.
- Native unit tests: run [51753728141](https://github.com/keeyx666/Native-Project/actions/runs/51753728141) — **SUCCESS** on the same HEAD.
- main remained at bdd0a09a88b1a693df15076ee48631c45f6a3367 during the source check.

## Fail-closed gates

All of the following remain false until exact X360 source bytes are supplied and verified:

1. X360 dt13 source provenance and CPK TOC validated.
2. Face ASK/FRIG skeleton records decoded.
3. At least one real face GANI/MTAR animation stream decoded.
4. Track namespace mapped to the verified X360 face rig.
5. Keyframes, interpolation, and timing validated.
6. Non-neutral deformation reproduced from a real clip.
7. Production GLB export approved.

The existing pes18_animation_skeleton_asset_inventory.py remains a bounded byte/hash/header/string inventory tool. Its current output does not claim ASK/FRIG skeleton semantics or GANI/MTAR track decoding. This phase does not add a guessed binary parser.

## Required input to resume

Provide the exact dt13_x36.cpk extracted from a legally obtained PES2018 Xbox 360 game image, preserving:

- original source filename and extraction provenance;
- exact byte size;
- SHA-256 of the complete CPK.

Once that source is available, the next batch can pin the archive, parse its complete TOC, extract/hash candidate face skeleton and animation entries, decode one real clip, map tracks to the 45-node candidate rig, and validate an actual animated pose. GLB export remains blocked until those independent gates pass.

## Change boundary

This phase only records the source gate and its machine-readable state. It does not change face model bytes, skeleton transforms, hierarchy data, animation channels, production GLB files, Android runtime assets, APK contents, roster data, or XSave content. No content.rar or child-CPK audit was repeated.
