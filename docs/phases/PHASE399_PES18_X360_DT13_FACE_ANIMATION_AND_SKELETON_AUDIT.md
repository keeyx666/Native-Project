# PHASE399 — PES18 X360 DT13 Face Animation, Skeleton & Track Audit

Date: 25 December 2026 (Asia/Jakarta)  
Repository: keeyx666/Native-Project  
Original evidence branch: `KeeyX-PES-New`; integration branch: `KeeyX-Update`  
Parent checkpoint: 095d26d362e72e3cfba267eeffb1c085d5772eb1

## Outcome

**DT13 X360 source recovery: PASS. Face ASK/FRIG structure and all 181 Face GANI streams: decoded and cross-checked. Production mesh deformation: BLOCKED pending same-version face mesh/skin-weight binding and full 3D bind-transform validation.**

This phase closes the missing-source question recorded in PHASE390/398. The supplied dt13_x36.cpk is an X360 CPK containing the Face Base/Add clip families, two Face ASK skeleton variants, the Face FRIG track rig, and FHSequence support tables. These are player-face assets, not the earlier MINI.PATCH Audi demo GANI samples. This phase does not authorize a production GLB/APK/model change.

## Integration note — KeeyX-Claude, 25 December 2026

This Phase399 audit record and its evidence files were selectively copied from `KeeyX-PES-New` into `KeeyX-Claude`, then integrated into `KeeyX-Update` with source-hash verification. The direct Release payload workflow independently verifies DT13 archive size/SHA-256, CPK TOC, bounded entry reads, and payload hashes. The Phase399 regression test validates the committed inventory, Face FRIG/ASK channel map, 181-clip summary, keyframe totals, and closed production gates.

**Verification boundary:** the Phase399 evidence test is a snapshot-consistency test; it does not rerun the original ASK/FRIG/GANI semantic decoder against raw CPK bytes. The direct payload workflow hashes GANI/ASK/FRIG/MTAR payloads only and does not reuse the generic demo-GANI parser as a face-animation decoder. Face findings remain pinned Phase399 source evidence, not newly reproduced semantic decoding by that payload workflow.

## 1. Exact source provenance and CPK integrity

| Property | Verified value |
|---|---|
| Source | `dt13_x36.cpk`; SHA-256 also matches direct Release asset `leeyx-body-v11` on `KeeyX-Claude` |
| Size | 25,397,832 bytes |
| SHA-256 | 83b1d65d8d36508f925846d25a0f696b8354e63b0f86b8de55e77a00b07eb766 |
| Header | CPK |
| CPK TOC entries | 376 |
| Payloads in bounds | 376/376 |
| TOC stored size equals extract size | 376/376 |
| Recovered entry hashes | SHA-256 recorded for every inventory row |

The CPK content base was applied to each FileOffset before reading payloads. Every [offset, offset + FileSize) range was checked against archive size. Every row also passed FileSize == ExtractSize. The inventory retains entry path, TOC metadata, absolute payload offset, stored-payload SHA-256 and signature sample.

Scope: header/TOC and payload range/size consistency are validated. A separate CRI per-entry CRC check is not claimed.

## 2. Complete 376-entry classification

| Extension | Count | Classification |
|---|---:|---|
| .gani | 306 | Face 181; Hand 125 |
| .ask | 9 | Face 2; Hand 2; Body 3; mob 2 |
| .frig | 4 | Face 1; Hand 1; Body 1; mob 1 |
| .mtar | 11 | Body 10 (body_anime_file0..9); Eye 1 (eye_anime_file0) |
| .bin | 42 | AnimeTable 11; FHSequence 6; Mbinfo 21; EyesTarget 1; playerID 3 |
| .geom | 4 | goal_hit, goal_l, goal_r, hit_stand_0001; not Face meshes |
| **Total** | **376** | Complete TOC inventory |

Directory-family totals are preserved in the validation summary and the row-level inventory.

### Face-versus-demo classification

common/anime/FoxAnim/Face/Animations/Base/ contains **166** GANI clips and Animations/Add/ contains **15**. Every clip has 32 units and 59 descriptors, and every unit's explicit channel-ID set matches the Face FRIG. The Face Base/Add set is therefore separate from the 125 Hand GANI files and the earlier Audi yell clips under FixDemo.

No Face .mtar, .fmdl, or .model face-mesh payload is listed in this DT13 TOC. The four .geom files are goal/hit assets, not facial skin geometry.

## 3. Face ASK skeletons

| File | Bytes | SHA-256 | Parsed header |
|---|---:|---|---|
| face_anim_skel.ask | 1,827 | 742d55c3c467bfc5c618e071b307e73745435c6277d00561a8027f419d4499ad | version 2, 31 bones |
| face_render_skel.ask | 1,827 | 81db41cc0197328492c9d79a25a44728240da631475158cb9536f5e1b02714c1 | version 2, 31 bones |

The 31 named bones and parent indices are retained in the supplementary bone manifest. skf_head is the root; skf_jaw is parented to skf_head; the three lower-lip bones (skf_lip_b_l/r/c) are parented to skf_jaw; the other facial drivers are parented to skf_head.

Both ASK files have the same 31 bone names and parent relationships in file order. Three lower-lip rest XY values differ materially between animation and render variants:

| Bone | XY distance |
|---|---:|
| skf_lip_b_l | 0.161983 m |
| skf_lip_b_r | 0.161983 m |
| skf_lip_b_c | 0.178907 m |

Do not silently substitute one ASK for the other. The parsed manifest currently exposes XY rest offsets only. Full 3D rest transforms, quaternion/bind matrices, axis convention and the lip-position discrepancy must be resolved before production binding.

## 4. Face FRIG and explicit channel-to-bone mapping

Source: common/anime/FoxAnim/Face/CharacterAssets/face_skel.frig  
Size: 2,200 bytes  
SHA-256: d06de8db39fa6e7e7b2692341edb5bfada7d060dcd7e32acd0f560c6f22a214a

The FRIG header declares 32 units and 59 channels: one RIG_ROOT unit plus 31 bone units. The channel crosswalk was built from explicit per-unit bone_indices and channel_indices arrays, joined to face_anim_skel.ask bone records. ChannelIndex is not interpreted as a bone index.

Every one of the 181 Face GANI files has 32 units and 59 descriptors. For each clip, every unit's descriptor channel-ID set exactly matches its corresponding FRIG unit; global channels 0–58 are covered. Channel payload type is stable across all 181 clips:

- root channel 0: QUAT_DIFF;
- root channel 1: VECTOR_DIFF;
- 31 facial bone tracks: QUAT;
- 26 facial bone tracks: VECTOR3.

Aggregate composition per clip is 31 quaternion tracks, 26 vector tracks, one root quaternion-diff track and one root vector-diff track. This maps 31 source bones plus root; it does **not** create a 40-bone map. Any nine additional joints in another candidate/model rig remain unmapped until a same-version crosswalk is independently proven.

The per-channel mapping is preserved in PHASE399_DT13_X36_FACE_FRIG_CHANNEL_MAP.csv.

## 5. Face GANI decode, keyframe and timing checks

All 181 Face GANI files were parsed with bounded per-channel payload ranges.

| Metric | Result |
|---|---:|
| Face clips | 181 (166 Base + 15 Add) |
| Unit count per clip | 32 |
| Channel descriptors per clip | 59 |
| Total channel streams | 10,679 |
| Decoded keys | 204,080 |
| Clip frame-count range | 1–1,065 |
| Channel types | 5,611 QUAT; 4,706 VECTOR3; 181 QUAT_DIFF; 181 VECTOR_DIFF |
| Non-finite decoded components | 0 |
| Non-monotonic key times | 0 |
| Decoder errors | 0/181 |

Terminal classifications across 10,679 streams:

| Terminal form | Count |
|---|---:|
| Static single-key stream | 1,766 |
| Payload-boundary termination | 5,888 |
| Explicit zero-delta terminal | 3,025 |

### Timing interpretation (candidate, not final engine FPS)

The GANI headers declare frame count and carry a low-byte frame-rate field of 10 in all 181 clips. Key deltas are consistent with a **96-tick-per-frame candidate**. add_eyeblink_single.gani has 8 declared frames and ends at tick 719 (candidate end 768); base_g_head_kutiake.gani has 48 frames and its maximum stream key is tick 4607 (candidate end 4608).

167 of 10,679 channels in 68 clips contain a final sample beyond the candidate clip-end tick. Maximum overshoot is 203 ticks, within one 8-bit delta step (255). This is retained as a terminal sample/bracket condition, not automatically classified as corruption and not yet asserted to be the engine interpolation rule. Exact wall-clock FPS, frame-rate scaling and final interpolation/hold semantics remain open. The low-byte value 10 is not converted into an unverified FPS.

The decoded quaternion values are finite and their numerical norm error is at most approximately 3.34e-16 under the candidate decoder. This is a math/structure check, not independent proof that the quaternion basis matches the render rig.

Every GANI filename, source size, SHA-256, frame count and aggregate stream result is in PHASE399_DT13_X36_FACE_GANI_SUMMARY.csv. Selected full key samples are included in the supplementary audit bundle.

## 6. Face sequence support data

| File | Bytes | Record-size observation | SHA-256 |
|---|---:|---:|---|
| FHSequence/bin/Facebase.bin | 44,652 | 3,721 × 12-byte records | 94b9c50df1a56dde220da219fa872189000e5b58e26e5b8b4d6c1784df98f323 |
| FHSequence/bin/Faceadd.bin | 1,596 | 133 × 12-byte records | eefb160301d1447a9172dcf676cbd0c83df4ba38564bd6d53ec128d9fb4d48b9 |
| FHSequence/bin/Sequenceinfo.bin | 23,384 | 2,923 × 8-byte records | 827094ce1dc8554d504dbbb56fec9d8ddf4966c4775846362fc1a7fe4d729016 |

These sizes divide cleanly by the observed record widths. Semantic fields, selection graph and exact relationship to individual loose Face GANI names have not been fully decoded. No sequence-to-clip mapping is fabricated.

## 7. CPU pose simulation and actual deformation gate

A CPU forward-kinematic pose sanity test was run on the 31-bone ASK hierarchy using decoded GANI quaternion tracks joined through FRIG. It checks selected blink/jaw samples and synthetic single-bone weighted probe points. In the blink sample, a 5 mm synthetic probe under skf_eyelid_b_r moves approximately 9.24 mm at tick 258 under the current candidate quaternion interpretation.

This is **not** proof of real face-mesh deformation:

- DT13 contains no source face .fmdl/.model mesh or facial vertex-weight payload;
- the current pose probe uses XY rest offsets with Z=0 because complete 3D ASK rest transforms are not yet decoded;
- synthetic probes are not original player-face vertices;
- quaternion basis and animation-versus-render ASK differences remain unresolved.

production_vertex_skinning_validated=false and production_asset_approved=false remain the correct gates. The full CPU pose diagnostic is included in the supplementary audit bundle.

## 8. Safe KeeyX pipeline boundary

This result is connected to the KeeyX tooling/documentation layer only:

1. Preserve pinned X360 source metadata and entry hashes.
2. Use the explicit FRIG-to-ASK crosswalk as the sole authorized source-track mapping.
3. Keep RIG_ROOT transforms separate from facial bone tracks.
4. Import only the 31 named source bones; leave any additional target bones unresolved rather than generating guessed transforms.
5. Keep clips and sequence tables diagnostic until the 3D bind basis, render ASK lip offsets, source face mesh and weights are validated.

No production GLB, APK, roster, player identity or XSave was changed. No production asset was generated or approved.

## 9. Tests and CI

The Phase399 test checks the committed inventory, source hash, 181-clip count, FRIG mapping coverage, stable per-channel value types, terminal totals and diagnostic-only CPU gate. It is a snapshot-consistency regression test and does not replace a raw CPK decoder rerun against the original binary (the CPK itself is not committed).

Checkpoint Native CI run 51760610255 passed before Phase399 was added, including the existing X360 GANI parser suite. The Phase399 test is added to Native CI and must pass in the new branch run before the audit is considered CI-verified.

## 10. Remaining blockers / production gate

| Gate | Status |
|---|---|
| Exact dt13_x36.cpk hash and 376-entry inventory | **PASS** |
| Face Base/Add clip family identified | **PASS — 181 clips** |
| Face ASK names and 31-bone parent graph | **PASS — partial 3D transform decode** |
| FRIG 32-unit / 59-channel crosswalk | **PASS — explicit FRIG index arrays** |
| GANI descriptor/key decode and structural checks | **PASS — 181/181** |
| Exact engine FPS/interpolation semantics | **OPEN** |
| Full 3D ASK transforms and axis/bind basis | **OPEN** |
| 40-bone target crosswalk | **BLOCKED — DT13 source rig declares 31 bones** |
| Original Face mesh and facial skin weights | **NOT PRESENT IN DT13** |
| Real source-mesh CPU skin deformation | **NOT VALIDATED** |
| Production GLB/APK approval | **NO** |

Production-enabling evidence still needed: exact same-version X360 render face mesh and facial weights/bind data, plus verified 3D interpretation of both ASK variants. Until then this phase remains a source-level animation decoder/data contract only.

## Evidence files

- docs/phases/data/PHASE399_DT13_X36_CPK_INVENTORY.csv
- docs/phases/data/PHASE399_DT13_X36_FACE_GANI_SUMMARY.csv
- docs/phases/data/PHASE399_DT13_X36_FACE_FRIG_CHANNEL_MAP.csv
- docs/phases/data/PHASE399_DT13_X36_FACE_VALIDATION_SUMMARY.json
- Supplementary audit bundle (not committed): contains complete ASK bone manifest, selected decoded GANI key samples, and CPU pose diagnostic.
