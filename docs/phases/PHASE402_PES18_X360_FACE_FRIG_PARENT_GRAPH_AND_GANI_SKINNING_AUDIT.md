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
- Unit 31 owns ASK bone 30 (`NMdriverB`) and channels 57–58. Its FRIG record spans 1,032 bytes; the extra 1,000 bytes after the 32-byte common header remain opaque and are not decoded.

The bundled `pes18-x360-face-animation-frig-units.csv` preserves the parent-unit index, parent ASK bone, assigned ASK bones, channel list, unit byte offset and unit byte length. CI now checks complete coverage, graph acyclicity, high-value jaw/lip/eyelid relationships and agreement with the 59-row channel crosswalk.

## Model compatibility boundary

The FACE v19 sample player 100013 has 31 named `skf_*` model bones. The animation ASK has 29 directly named `skf_*` targets, one `skf_head` alias that maps to body bone `sk_head`, and a nonmatching `NMdriverB` helper. The sample model's `skf_lip_volume` and `skf_doublechin` do not have direct named animation ASK tracks. `NMdriverB` is not guessed to be either missing model bone.

This is why the rig cannot yet be considered a complete one-to-one match.

## Source-GANI-driven CPU skin experiment (rotation only)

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
