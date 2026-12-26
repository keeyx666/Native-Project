# PHASE402 — PES18 X360 Face FRIG Parent Graph and GANI Skinning Audit

Date: 26 December 2026 (Asia/Jakarta)  
Repository: `keeyx666/Native-Project`  
Branch: `KeeyX-PES-New`  
Parent HEAD: `a3c95d0432ce1b70996923c59b91a44a968316e8`

## Result

**FRIG unit graph recovery: PASS. Rotation-only source-driven mesh experiment: NOT ACCEPTED. Production playback remains BLOCKED.**

This phase adds the missing explicit FRIG unit hierarchy to the app's bundled source pack. It does not repeat the PHASE399 extraction or PHASE400 parser audit.

## Exact FRIG data recovered

Pinned FRIG source: `face_skel.frig`, 2,200 bytes, SHA-256 `d06de8db39fa6e7e7b2692341edb5bfada7d060dcd7e32acd0f560c6f22a214a`.

- 32 FRIG units.
- 31 ASK bone assignments with indices 0–30 used exactly once.
- 59 channel assignments with indices 0–58 used exactly once.
- Unit types observed: ID 1 = 1 unit; ID 4 = 5 units; ID 5 = 24 units; ID 7 = 2 units. Numeric IDs are preserved; no unverified renaming is applied.
- `parentUnit` graph is acyclic.
- Root unit 0 owns channels 0–1.
- Head unit 1 owns ASK bone 0 (`skf_head`) and channels 2–3.
- Jaw unit 2 is parented to unit 1 and owns ASK bone 1 (`skf_jaw`), channel 4.
- Lower lip units 11–13 are parented to jaw unit 2.
- Eyelid units 15–18 are parented to head unit 1 and own channels 29–32.
- Unit 31 owns ASK bone 30 (NMdriverB) and channels 57–58. Its unit record is exactly 32 bytes at [0x490, 0x4B0), like the other 31 records. The earlier 1,032-byte span was a boundary error: the FRIG header's 0x4B0 points to a separate Face constraint/group block, not an extension of unit 31.

The bundled `pes18-x360-face-animation-frig-units.csv` preserves the parent-unit index, parent ASK bone, assigned ASK bones, channel list, unit byte offset and unit byte length. CI now checks complete coverage, graph acyclicity, high-value jaw/lip/eyelid relationships and agreement with the 59-row channel crosswalk.

## Model compatibility boundary

The FACE v19 sample player 100013 has 31 named `skf_*` model bones. The animation ASK has 29 directly named `skf_*` targets, one `skf_head` alias that maps to body bone `sk_head`, and a nonmatching `NMdriverB` helper. The sample model's `skf_lip_volume` and `skf_doublechin` do not have direct named animation ASK tracks. `NMdriverB` is not guessed to be either missing model bone.

This is why the rig cannot yet be considered a complete one-to-one match.

## Source-GANI-driven CPU skin experiment (rotation only)

**Withdrawal notice:** the displacement figures in the historical experiment below were produced with the rejected LSB-per-byte quaternion reader. That reader did not reproduce exact dynamic frame-count spans; those CPU displacement numbers are invalid and must not be used as evidence of real face motion.


Candidate mesh: FACE v19 player 100013; original four weighted mesh groups; 2,258 vertices. The experiment used raw GANI quaternion tracks joined through the explicit FRIG unit map and candidate FK on the FRIG `parentUnit` graph. Vector tracks were intentionally omitted because vector payload/time/scale semantics remain unresolved.

At raw tick 258:
- `add_eyeblink_single.gani`: 1,294/2,258 vertices moved; maximum displacement 25.362 mm; RMS 5.989 mm. Individual tracks move eyelid/orbicularis regions, but this does not pass a full symmetry/boundary/pose contract.
- `base_g_head_kutiake.gani`: maximum displacement 195.628 mm; jaw-isolated maximum 195.628 mm.
- `bitter_brwnit_talk_blink.gani`: maximum displacement 357.132 mm; jaw-isolated maximum 357.132 mm.

The latter two excursions are not plausible as validated face motion. This falsifies the current jaw transform candidate even though the FRIG parent graph is now explicit. These numbers are diagnostic failures, not a successful animation preview.

Vector payloads are not applied. The BE-half candidate has unresolved large outliers and 14-byte record patterns; no translation scale or timebase is promoted. GANI's raw frame-rate field `0A 00 00 00` is still not interpreted as a verified FPS value.

## App integration

- The explicit FRIG parent graph is bundled under `app/src/main/assets/asset-packs/`.
- The source API exposes `FRIG_UNIT_GRAPH_ASSET`.
- Aset 3D explains that the FRIG graph is available while playback stays locked.
- Python CI checks the 32-unit parent graph, all 59 channels, all 31 bone slots, the crosswalk and the manifest gate.
- Java unit tests pin the graph asset path and keep playback fail-closed.

## Gate decision

Keep `playback_ready=false`. Do not wire the current candidate transforms into the live renderer. Remaining proofs are: resolve the jaw rotation basis/order against a matching source/model pair, resolve vector key marker/time/scale semantics, account for `NMdriverB` and the two model-only face bones, and pass full 2,258-vertex pose plus mesh-boundary tests for blink, jaw, lips and brows.

No production GLB, APK renderer, roster, XSave or main branch is modified.

## FRIG region correction and Word16-BE quaternion candidate (2026-12-26)

The exact FRIG header values identify three separate regions: the 32 x 32-byte unit table [176,1200), the Face constraint/group block [1200,1948), and the 31-entry bone table [1948,2200). All 32 unit offsets advance by 32 bytes. Unit 31 is 32 bytes at [1168,1200); the prior 1,032-byte size accidentally included the following constraint block. The 748-byte Face block has a seven-word offset header and five contiguous 144-byte children. The declared header-size field is 0x20, while the first child starts at 0x1c: the first child's 4-byte hash occupies the final word of the declared header region. That word is the `Eye` child hash, not a separate group hash or separate table record. Child offsets are [0x1c, 0xac, 0x13c, 0x1cc, 0x25c]; each child contains a 4-byte name hash, a 12-byte name field and 32 big-endian float32 membership values. All 160 membership values are exactly 0 or 1. The five child memberships are: `Eye` = units 3, 4, 5, 6, 9, 10, 14, 15, 16, 17, 18; `Eyelid` = units 9, 10, 15–18; `Mouth` = units 2, 11–13, 19–30; `MirrorL` = units 3, 5, 7, 10, 11, 16, 18, 20, 22, 24, 26, 29; `MirrorR` = units 4, 6, 8, 9, 12, 15, 17, 21, 23, 25, 28, 30. The names cross-check to the verified 32-unit FRIG/ASK order. This establishes five binary unit-membership groups; whether the engine uses them for constraint solving, blending or mirror dispatch remains unproven.

The Word16-BE quaternion candidate reads bits LSB-first within big-endian 16-bit words. Across 181 pinned Face clips it decodes 4,871 dynamic and 921 static quaternion channels (134,437 keys); all dynamic tracks terminate exactly at frameCount. Static base_normal values are not identity: jaw 1.495 degrees, upper lids 25.011 degrees, lower lids 5.011 degrees, and NMdriverB 120 degrees. The jaw-opening sample peaks at 7.473 degrees and the blink upper-right eyelid peaks at 25.011 degrees. These are strong stream-semantic observations, not engine-parity proof.

The earlier 25.362/195.628/357.132 mm CPU displacement figures are superseded because their quaternion bit order was wrong. No vector payloads are applied, no translation scale or FPS is promoted, and production playback remains blocked.

## Face group-mask decode (2026-12-26)

A bounded parser now decodes all five 32-wide float child groups in the FRIG Face block and pins the 748-byte block hash. Fixture regressions cover the header-boundary Eye child, all child hashes and memberships, binary values, and malformed or truncated inputs. The source-restore workflow also parses the pinned FRIG and uploads `phase400-face-frig-constraint-masks.json`. This is structural group decoding only: no group is yet used to alter the GANI pose or solve mesh seams.


## FRIG group ↔ GANI unit-activity cross-check (2026-12-26)

The five binary child memberships were joined to the 181 restored GANI clips using explicit FRIG unit indices, not channel indices. Under the Word16-BE quaternion candidate and 0.5° activity threshold, all changed quaternion units in all 15 Face Add clips fall within the five-group union (excluding root unit 0, head-root unit 1 and NMdriverB unit 31). The 12-unit `MirrorL` and 12-unit `MirrorR` sets are disjoint; `Eyelid` is contained in their combined 24-unit union.

Raw big-endian-half vector deltas from `base_normal` (threshold 0.001 raw units) are also covered by the five-group union, including `skf_glabella` unit 14 through the `Eye` child. This is only a unit-activity/group-membership consistency check. It does not establish the vector record layout, interpolation timebase, physical scale, or runtime meaning of these groups, and it does **not** authorize playback.


## FRIG five-child group-node boundary interpretation (2026-12-26)

A byte-level re-read of the pinned 748-byte FRIG region establishes seven offset-header words: header size 0x20, child count 5, and five child offsets [0x1c, 0xac, 0x13c, 0x1cc, 0x25c]. A naive eight-word unpack reads the first child's hash (0x1e7cbe3d) as word eight; that value belongs to `Eye`, not to a separate group header. The first child begins at absolute FRIG offset 0x4cc and contains active units [3,4,5,6,9,10,14,15,16,17,18], including `skf_glabella` unit 14. The remaining children are `Eyelid`, `Mouth`, `MirrorL` and `MirrorR`.

The corrected parser checks that child zero begins at `header_size - 4`, decodes all five 144-byte children, and verifies each child hash and membership. Runtime operation semantics remain unproven: the five groups are structurally decoded, not yet applied to GANI pose evaluation or mesh constraints.
