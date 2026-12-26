# PHASE403 — PES18 X360 Face Word16-BE local-delta skinning candidate

Date: 26 December 2026 (Asia/Jakarta)  
Repository: keeyx666/Native-Project  
Branch: KeeyX-PES-New  
Base HEAD: c39a8c1f8dccc578cf8aa8e64907343010b22003

## Result

**Word16-BE quaternion and Vector3 streams: PASS across all 181 source clips. Candidate render-hierarchy rotation-only CPU skin: PLAUSIBLE, NOT ACCEPTED FOR PRODUCTION. Vector-to-render transform mapping: UNRESOLVED. The app playback gate remains closed.**

This phase corrects the invalid CPU-deformation figures previously recorded in PHASE402. Those figures used the old LSB-per-byte quaternion reader and remain withdrawn. The current decoder reads low-to-high bits within consecutive big-endian 16-bit words.

## Source pinning

| Input | Size | SHA-256 |
|---|---:|---|
| PHASE400 restored Face source archive | 1,993,562 bytes | 3b2e8e390dd6f122b5a7bbaae1b55ecda6189ac090a8a3c7b52812d168ad3e32 |
| face_anim_skel.ask | 1,827 bytes | 742d55c3c467bfc5c618e071b307e73745435c6277d00561a8027f419d4499ad |
| face_render_skel.ask | 1,827 bytes | 81db41cc0197328492c9d79a25a44728240da631475158cb9536f5e1b02714c1 |
| face_skel.frig | 2,200 bytes | d06de8db39fa6e7e7b2692341edb5bfada7d060dcd7e32acd0f560c6f22a214a |
| FACE v19 player 100013 decoded model | 194,928 bytes | e30a5f06f374115eb9fb6bd4b4c416a82a2b620ec6cace98b38b683da6b3ceb5 |

## Word16-BE quaternion stream validation

The current pose decoder successfully decoded every quaternion track in the restored source:

- 181/181 clips.
- 5,792 quaternion channels: 4,871 dynamic and 921 static.
- 134,437 quaternion keys.
- All 4,871 dynamic tracks end exactly at their declared frameCount.
- Zero decode failures.
- Maximum unit-quaternion norm error: 1.11e-16.
- Clip frameCount range: 1–1,065.

This validates the bitstream reader and dynamic-key termination. It does not, by itself, prove how the engine composes those quaternions with model bind transforms.

## Candidate CPU skinning method

The test used the FACE v19 100013 model's 40 inverse-bind matrices, original four-lane vertex indices and weights, and the existing candidate render hierarchy at:

assets/pes18-x360-model-audit/face-hybrid-render-hierarchy-candidate.json

The four mesh groups contain 1,374, 134, 40 and 710 vertices (2,258 total), with palettes of 33, 9, 9 and 10 bones. Every position and weight sample was finite; maximum weight-sum error was 2.02e-7. The inverse-bind identity residual was 1.48e-7; candidate render-local recomposition residual was 6.52e-8.

The best-behaved candidate tested so far was:

1. Resolve a GANI quaternion channel through FRIG unit index to its assigned ASK bone.
2. Map skf_head to FACE v19 body bone sk_head.
3. Build the candidate model render hierarchy and derive local bind transforms from the model's inverse-bind matrices.
4. Compose each animated face bone as bind_local multiplied by the decoded quaternion matrix, then run weighted CPU skinning.
5. Do not apply any vector channel, the ASK 32×4 opaque block, or the unmatched NMdriverB helper.

This is a candidate local-delta interpretation. It is not proven to match the PES2018 runtime's multiplication order. Applying the decoded quaternion as a complete replacement for each bind-local orientation instead caused gross displacement (about 389.7 mm on base_normal), which argues against absolute replacement but is not standalone proof of the correct delta convention.

An alternate pre-multiplication order also produced modest displacement (about 5–27 mm on sampled clips). The post-multiplication order is retained as the bone-local candidate, but pre/post order remains unresolved by source-only evidence.

## Full-frame sample results

All frames from 0 through the declared final frame were evaluated for dynamic clips. base_normal.gani has one static pose and was evaluated at frame 0.

| Clip | Evaluated frames | Worst frame | Maximum displacement from bind | Peak RMS displacement |
|---|---:|---:|---:|---:|
| base_normal.gani | 1 | 0 | 5.403 mm | 1.355 mm |
| neut.gani | 101 | 0 | 4.722 mm | 0.564 mm |
| add_eyeblink_single.gani | 9 | 0 | 5.427 mm | 0.743 mm |
| base_g_head_kutiake.gani | 49 | 29 | 26.696 mm | 6.133 mm |
| bitter_brwnit_talk_blink.gani | 196 | 152 | 17.012 mm | 3.374 mm |

These magnitudes are much more plausible than the withdrawn 0.20–0.36 m excursions, and the face/jaw mesh groups respond without the previous catastrophic drift. They remain measurements from a candidate offline CPU skin, not a recorded PES2018 pose.

## Blink curve cross-check

In add_eyeblink_single.gani, upper-right and upper-left eyelid quaternion tracks both close toward approximately 25 degrees from their base-normal values and reopen over the 9 evaluated frames. The maximum right/left curve difference is 2.20 degrees for upper lids and 0.57 degrees for lower lids. This is a useful near-symmetry sanity check for the decoded tracks and FRIG unit mapping.

It does not validate final mesh-space closure or eye-surface contact. The blink clip also has dynamic Vector3 tracks on the two orbicularis units (9 and 10). Their Word16-BE payloads now decode through the exact final frame, but they remain omitted from mesh deformation because the source-to-render coordinate basis and physical scale are not proven; this is therefore still not a complete rendering of the blink clip.

## Exact sample clip hashes

- base_normal.gani: 1,392 bytes, SHA-256 e2b42222c5c7205b55bc289dafbda3a743df70a4be70397f143fda6ca52fe330
- neut.gani: 2,176 bytes, SHA-256 e222637d49a694b97dd8522d297dd730c9c2ecd4203e60b9d1167e93172e71e7
- add_eyeblink_single.gani: 1,584 bytes, SHA-256 d44f8b6d8f69dbc1554aefc9ffcf0459a8b0acaac55254ddba72a78313d5c957
- base_g_head_kutiake.gani: 5,776 bytes, SHA-256 20515e49d47c8df43e6110023f4ecdb463f5184c1e57d2fac6a8509aa1efaec6
- bitter_brwnit_talk_blink.gani: 21,312 bytes, SHA-256 d9597fd23540b809bd8bf5e2b0bb08574a9efa63979390bd6fbe694bebc367c9

## Remaining blockers

1. X360 Face Vector3 layout and frame domain are now decoded: 3×BE16 binary16 components and an 8-bit delta read from the same Word16-BE bitstream. All 4,042 dynamic Vector3 tracks across the 181 source clips end exactly at frameCount. What remains unresolved is their source-to-render axis basis, physical scale, and exact bind/local-space composition. Raw or naively scaled offsets cause large displacement and do not close the seam, so no Vector3 is applied to the candidate skin.
2. The 32×4 ASK block remains opaque and is not used.
3. NMdriverB has no proven matching FACE v19 skin bone. skf_lip_volume and skf_doublechin are model-only bones without direct named GANI tracks.
4. The candidate render hierarchy and the two translation-only eye helper positions are not independently certified as the game's animation-to-render retarget map.
5. Local pre/post quaternion multiplication order has not been distinguished by an independent known pose.
6. No PES2018 in-game frame capture or trusted expected vertex positions are available for visual parity.
7. Mesh-boundary continuity and across-player FACE v19 parity have not been tested.

## Gate decision

**Keep playback_ready=false.** Retain this as corrected candidate evidence only. Do not enable live rendering or promote it to a production asset until vector semantics, local transform composition, helper/driver mapping and in-game pose parity are independently validated.

No production GLB/APK renderer, roster, XSave, or main branch was modified by this phase.


## Word16-BE Vector3 stream validation (2026-12-26)

The earlier byte-aligned vector parser was incorrect and is superseded. Vector3 components and their 8-bit frame deltas are packed into the same LSB-first, big-endian 16-bit word stream as the quaternion keys; a delta is not a byte at a fixed offset after each 6-byte vector. Each Vector3 key consists of three big-endian IEEE-754 binary16 components.

The corrected decoder was added to the bounded pose decoder and is run against the pinned Face source pack in the PHASE400 source workflow. The runner reports:

- 181/181 GANI clips decoded; zero decode errors.
- Rotation: 4,871 dynamic + 921 static tracks; 134,437 keys. Every dynamic rotation track ends exactly at frameCount.
- Vector3: 4,042 dynamic + 845 static tracks; 211,671 keys. Every dynamic Vector3 track ends exactly at frameCount.
- No non-finite Vector3 samples. The raw maximum absolute component is 128.0 and comes from the unmatched helper track; values are source units, not metres.
- Example blink orbicularis Vector3 tracks (FRIG units 9 and 10) each contain two keys over the 8-frame clip. The lower-lip vector in base_g_head_kutiake contains 40 keys over 48 frames.

This closes the stream layout and frame-domain uncertainty. It does not determine whether these values are offsets, absolute local positions, or require an animation-to-render basis conversion. Direct raw-unit offsets into the FACE v19 candidate hierarchy cause large neutral/rest displacement; small arbitrary scales do not consistently close the 31 shared seam vertices. The previous byte-aligned vector outliers and any displacement measurements derived from them are withdrawn.

The Source CI now runs the combined rotation and Vector3 decoder and the FRIG/GANI activity cross-check. Translation application remains explicitly disabled.
