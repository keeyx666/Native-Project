# PHASE400 — PES18 X360 Player 100117 FACE Palette to DT13 Face ASK/FRIG Crosswalk

Date: 25 December 2026 (Asia/Jakarta)  
Repository: `keeyx666/Native-Project`  
Working branch: `KeeyX-Update` (selectively integrated from `KeeyX-Claude`)  
Parent implementation checkpoint: `e2045ee4a4b40e4ef7454e533a7df6a85f92a374`

## Outcome

**Exact name-and-index crosswalk: PASS (29/31 ASK names). Transform binding and production skinning: BLOCKED.**

This phase joins the hash-verified PES18 X360 player 100117 `face_high_x360.model` palette to the committed Phase399 DT13 Face FRIG-to-ASK channel map. It preserves the original MODEL palette order and distinguishes exact name matches from unmatched ASK controls, Face-only weighted names, body-skeleton anchors, and root motion.

The implementation does not infer aliases, invent bone indices, substitute the animation ASK for the render ASK, or authorize a production asset.

## Pinned source evidence

### X360 player 100117 Face MODEL

- Source: `dt36_x36.cpk`, pinned size 1,720,875,070 bytes; SHA-256 `182b30bb61f809f7ba70878afb45dbde122b8b177bf4d92b4ccee172bceac347`.
- Face path: `100117/face_high_x360.model`.
- WESYS wrapper SHA-256: `c33bfb9ba6da6796343df14ae53f6cc4b177b7ec06bcea1b10ddd37f322afa29`.
- Decoded MODEL SHA-256: `a529184c1d0b1c6952424307c2476e8a752db57cc3261f8b84f5855a363917f7`.
- Structural audit: 38 palette entries; 36 are active weighted-bone names; four geometry records.
- The palette index in this report is the original zero-based MODEL file order, not an alphabetical sort.

### DT13 Face ASK and FRIG evidence

- `dt13_x36.cpk`: 25,397,832 bytes; SHA-256 `83b1d65d8d36508f925846d25a0f696b8354e63b0f86b8de55e77a00b07eb766`.
- `face_anim_skel.ask`: 1,827 bytes; SHA-256 `742d55c3c467bfc5c618e071b307e73745435c6277d00561a8027f419d4499ad`; 31 ASK bones.
- `face_render_skel.ask`: 1,827 bytes; SHA-256 `81db41cc0197328492c9d79a25a44728240da631475158cb9536f5e1b02714c1`; 31 ASK bones.
- `face_skel.frig`: 2,200 bytes; SHA-256 `d06de8db39fa6e7e7b2692341edb5bfada7d060dcd7e32acd0f560c6f22a214a`; 32 units and 59 channels.
- Crosswalk source CSV SHA-256: `1cd4d3f527b89dbfd34adf9d36d738d5001135fa7058a1cc0994ccf704420f52`.

Phase399 maps FRIG units to ASK bones using explicit per-unit bone-index and channel-index arrays. A channel index is never treated as a bone index. This phase uses that explicit channel map and the pinned Phase399 summary snapshot; its crosswalk run is not represented as a fresh raw-DT13 ASK/FRIG semantic decode. The separate direct-DT13 payload workflow checks the pinned source CPK and selected payload hashes.

## Crosswalk result

| Classification | Count | Meaning |
|---|---:|---|
| Face MODEL palette | 38 | Original MODEL palette entries |
| Active weighted Face bones | 36 | Names observed in active influence slots |
| DT13 Face ASK bones | 31 | Explicit ASK bone records |
| FRIG units / channels | 32 / 59 | Root unit plus 31 facial units |
| Exact ASK-to-Face palette name matches | 29 | Exact names, with both indices retained |
| ASK-only names without exact Face palette name | 2 | `skf_head`, `NMdriverB` |
| Face-only weighted names without an ASK track | 2 | `skf_lip_volume`, `skf_doublechin` |
| Body-skeleton anchors in Face palette | 7 | Not classified as facial ASK tracks |

### Exact name matches

All pairs below preserve the ASK index, zero-based Face MODEL palette index, and explicit FRIG channel IDs. The table records name correspondence only, not a proven bind-transform or runtime skinning join.

| ASK index | Bone name | Face palette index | FRIG channel IDs |
|---:|---|---:|---|
| 1 | `skf_jaw` | 7 | 4 |
| 2 | `skf_brow_o_l` | 8 | 5, 6 |
| 3 | `skf_brow_o_r` | 11 | 7, 8 |
| 4 | `skf_brow_i_l` | 9 | 9, 10 |
| 5 | `skf_brow_i_r` | 10 | 11, 12 |
| 6 | `skf_nasolabialfold_t_l` | 26 | 13, 14 |
| 7 | `skf_nasolabialfold_t_r` | 27 | 15, 16 |
| 8 | `skf_orbicularisoculi_b_r` | 22 | 17, 18 |
| 9 | `skf_orbicularisoculi_b_l` | 23 | 19, 20 |
| 10 | `skf_lip_b_l` | 34 | 21, 22 |
| 11 | `skf_lip_b_r` | 35 | 23, 24 |
| 12 | `skf_lip_b_c` | 37 | 25, 26 |
| 13 | `skf_glabella` | 12 | 27, 28 |
| 14 | `skf_eyelid_t_r` | 16 | 29 |
| 15 | `skf_eyelid_t_l` | 13 | 30 |
| 16 | `skf_eyelid_b_r` | 15 | 31 |
| 17 | `skf_eyelid_b_l` | 14 | 32 |
| 18 | `skf_nose` | 17 | 33, 34 |
| 19 | `skf_nosewing_l` | 18 | 35, 36 |
| 20 | `skf_nosewing_r` | 19 | 37, 38 |
| 21 | `skf_cheek_l` | 20 | 39, 40 |
| 22 | `skf_cheek_r` | 21 | 41, 42 |
| 23 | `skf_cheek_s_l` | 24 | 43, 44 |
| 24 | `skf_cheek_s_r` | 25 | 45, 46 |
| 25 | `skf_lip_t_l` | 28 | 47, 48 |
| 26 | `skf_lip_t_c` | 29 | 49, 50 |
| 27 | `skf_lip_t_r` | 30 | 51, 52 |
| 28 | `skf_lip_s_l` | 32 | 53, 54 |
| 29 | `skf_lip_s_r` | 33 | 55, 56 |

The eyelid and jaw records carry only their observed QUAT channel; the other exact pairs above carry the observed QUAT and VECTOR3 channel pair. Channel IDs are the FRIG IDs, not ASK indices.

### Unmatched names — kept unresolved

- ASK index 0 `skf_head` has no exact name in the Face palette. `sk_head` at Face palette index 2 is recorded as a **candidate anchor only**. It is not counted as a match and no alias is introduced.
- ASK index 30 `NMdriverB` has no exact Face palette name. Its channels 57/58 remain represented as an unmapped control track.
- Face palette index 31 `skf_lip_volume` and index 36 `skf_doublechin` are active weighted Face names with no exact Phase399 ASK track.
- Seven Face palette entries are body anchors: `sk_chest` (0), `sk_neck` (1), `sk_head` (2), `dsk_clavicle_l` (3), `dsk_clavicle_r` (4), `dsk_neckback` (5), and `dsk_scm` (6). They are not facial ASK tracks.
- FRIG channels 0/1 are `RIG_ROOT` QUAT_DIFF/VECTOR_DIFF root motion. They remain separate from the facial bone palette and are not skinned bones.

The committed row-level result is `docs/phases/data/PHASE400_PLAYER_100117_FACE_DT13_ASK_FRIG_CROSSWALK.csv`.

## Bounded source restoration

The integration branch restores only the 184 Phase399-pinned raw DT13 Face sources from the release CPK. The source workflow verifies the archive size/SHA-256, exact CPK TOC metadata, non-overlapping payload ranges, every stored payload hash, and every decoded payload hash against the independent Phase399 GANI summary plus the three pinned CharacterAssets hashes. Output is bounded to 4 MiB. The successful target-branch run restored 181 GANI, 2 ASK and 1 FRIG (2,464,014 decoded bytes). This proves selected source-byte fidelity, not production rig binding.

## Implementation and CI

The branch adds:

- `tools/pes_model/pes18_face_ask_crosswalk.py` — validates the 31-bone/32-unit/59-channel Phase399 contract and writes JSON/CSV crosswalk outputs.
- `tools/pes_model/tests/test_pes18_face_ask_crosswalk.py` — checks exact joins, channel IDs, root separation, file-order preservation, and fail-closed handling of incomplete inputs.
- `tools/pes_model/pes18_face_hair_structural_audit.py` — now preserves `model_palette_bones_in_file_order`.
- The Face-Hair workflow compiles/tests the new crosswalk and includes generated JSON/CSV in its artifact.

Face-Hair workflow run `51785938280` on commit `e2045ee4a4b40e4ef7454e533a7df6a85f92a374`: **SUCCESS**. The run exercised the bounded source downloads, body.skl inventory, 100117 Face/Hair extraction, crosswalk generation, artifact upload, and source cleanup. The Phase400 follow-up Face-Hair run `51786324845` also completed **SUCCESS** after the row-level CSV snapshot and its regression were added. It ran 7 hierarchy tests plus 6 crosswalk/snapshot tests (13 total).

Artifact: `pes18-player-100117-face-hair-rig-correspondence`, ID `17848646956`; ZIP SHA-256 `4bc79b335663b439d3fa4a8b76351f01f58254ebb7eeae69cc9691da7ef0669e`. The row-level CSV is also committed at `docs/phases/data/PHASE400_PLAYER_100117_FACE_DT13_ASK_FRIG_CROSSWALK.csv` and checked by the Phase400 snapshot regression.

The crosswalk output is a derived report from the fresh DT36 Face audit plus the committed Phase399 FRIG/ASK crosswalk and validation summary. The separate DT13 direct payload workflow verifies the pinned DT13 release source and payload hashes; the report does not claim that the Face-Hair workflow independently reparsed the raw DT13 ASK/FRIG bytes.

## Remaining gates

| Gate | Status |
|---|---|
| Face MODEL structure and source identity | PASS |
| MODEL palette file order and zero-based indices | PASS |
| 29 exact ASK-name to Face-palette-name joins | PASS |
| Explicit FRIG channel IDs retained separately from ASK bone indices | PASS |
| `sk_head` MODEL matrix vs inverse same-name body.skl transform | PASS — candidate correspondence for shared BODY anchor; see PHASE404 |
| `skf_head` ASK track semantic/bind relation to `sk_head` | OPEN — names differ; no direct Face MODEL palette match |
| `NMdriverB` runtime role/binding | OPEN |
| `skf_lip_volume` and `skf_doublechin` animation coverage | OPEN |
| Animation ASK vs render ASK 3D-rest equivalence | OPEN |
| Full 3D rest/bind transforms and coordinate basis | OPEN |
| PES renderer parent semantics | OPEN |
| Actual 100117 face-mesh posed skinning | NOT VALIDATED |
| Runtime animation timing/interpolation | OPEN |
| Production GLB/APK approval | NO |

The two ASK variants have identical bone-name/parent relationships. PHASE401 reparsed the exact pinned ASK v2 payloads and extracted all 31 inline XYZ rest-offset vectors. Exactly three lower-lip vectors differ in X/Y, while Z is identical: `skf_lip_b_l` delta length 0.161983313, `skf_lip_b_r` 0.161983321, and `skf_lip_b_c` 0.178907327 source units. The remaining 28 vectors match in XYZ. Do not silently substitute or normalize either variant. The auxiliary per-bone blocks remain bounded and hash-verified only; they are not yet interpreted as rotations or bind matrices. At the PHASE400/401 stage the direct crosswalk did not inspect original 100117 vertices/weights. PHASE403 now parses those original streams and runs a candidate-only algebraic rest-pose probe; this still does not independently validate renderer parenting, bind-transform space, or posed runtime skinning. See `PHASE401_PES18_DT13_FACE_ASK_REST_OFFSET_AUDIT.md`.

## Decision

The name-and-channel mapping is now preserved and reproducible. PHASE404 adds a separate numerical inverse-reference candidate for seven MODEL/body.skl shared names; this is not an ASK track-to-bone bind or a production rig bind. Next, inspect the exact 3D rest/bind transform representation for both ASK variants and establish the `skf_head`/Face `sk_head` anchor from numerical source evidence. Then resolve the two Face-only weighted bones and `NMdriverB`, followed by real source-mesh deformation. Keep production gates closed until those checks pass.
