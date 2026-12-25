# PHASE405 — PES18 X360 Face GANI Full-Key Candidate Crosswalk

Date: 25 December 2026 (Asia/Jakarta)  
Branch: KeeyX-Claude  
Implementation: tools/pes_model/pes18_x360_face_gani_key_candidate_crosswalk.py  
Tests: tools/pes_model/tests/test_pes18_x360_face_gani_key_candidate_crosswalk.py

## Result

**PASS:** all 3,765 source GANI keys across 177 channels were decoded, and every channel's key count, maximum tick, and first/last raw values agreed with the independent Phase400 decoder. Every channel also passed the exact GANI group/channel → FRIG unit/channel → ASK bone crosswalk.

**OPEN:** candidate quaternion keys do not match the render ASK bind quaternions at the first key. The evidence points to a separate animation-space or delta/retarget contract; it does not yet prove the engine's absolute/delta composition.

## Exact original DT13 sample clips

All three clips were extracted from the source-pinned DT13 X360 CPK in the Phase403 workflow, with their individual size and SHA-256 verified:

| Clip | Bytes | SHA-256 | Frames |
|---|---:|---|---:|
| add_eyeblink_single.gani | 1,584 | d44f8b6d8f69dbc5dca9f | 8 |
| add_kuti.gani | 29,152 | 319f6193a0f3ba777e437e781818ff6b71707143932a5cec37afa25552702cc3 | 424 |
| head_brwup_grit_eyc.gani | 5,792 | 4717e00b037e19e63b9121563d52f298909ad74cfbae82b6eaec99090c098b85 | 31 |

The ASK and FRIG files were re-extracted during the same workflow from the same pinned DT13 source CPK.

## Full-key decoding and channel map

The full-key layer uses the Phase400 big-endian X360 raw-field parser as its structural oracle. It decodes:
- packed quaternion fields bit-by-bit using the pinned LSB-first field layout; the conversion to xyzw remains a PES-family candidate formula;
- vector components as big-endian half- or single-precision values;
- per-key frame/tick deltas and terminal markers.

Before writing any result, each channel must agree with Phase400 on its key count, maximum tick, and first/last raw endpoint fields. All 59 channel indices are checked against their exact FRIG unit index and observed channel type; FRIG channel IDs are never treated as ASK bone indices.

| Clip | Total keys | Animated channels | Animated rotation / vector channels |
|---|---:|---:|---:|
| Eyeblink | 75 | 7 | 5 / 2 |
| Mouth add_kuti | 3,127 | 23 | 7 / 16 |
| Brow head_brwup_grit_eyc | 563 | 47 | 23 / 24 |
| **Total** | **3,765** | — | — |

The animated bone sets establish real source tracks for eyelids/orbicularis, jaw/lips/cheeks/nasolabial folds/nose wings, and brow/glabella groups. This is a real GANI-to-rig mapping result, not a synthetic animation fixture.

## Candidate key-to-bind comparison

The first GANI rotation key was compared against:
1. the 27-entry render ASK candidate table from Phase404; and
2. an identity quaternion, which is the value stored for all 27 entries of the animation ASK fixed table.

| Clip | First keys matching render ASK bind within 0.01° | First keys matching identity within 0.01° |
|---|---:|---:|
| Eyeblink | 0 / 27 | 21 / 27 |
| Mouth add_kuti | 0 / 27 | 20 / 27 |
| Brow head_brwup_grit_eyc | 0 / 27 | 14 / 27 |

The candidate quaternion outputs are finite and normalized to floating-point precision (maximum norm error approximately 2.3 × 10⁻¹⁶). That normalization check alone does not verify axis/sign semantics.

This result is important: GANI first keys are not simply the render ASK's 27 bind rotations. The frequent identity alignment with the animation ASK suggests that GANI is authored in animation space or as offsets that must be retargeted to the render rig. The correct order of matrix/quaternion composition is still unproven. The vector tracks are also not yet classified as absolute positions or local deltas; source values remain labelled in raw source units.

## Workflow and CI

The Phase405 workflow run 51803024244 completed **SUCCESS**. It downloaded the verified Phase402 FACE MODEL artifact, re-extracted both ASK files and FRIG from the pinned DT13 CPK, parsed the original GANI clips, ran all 177 channel joins, and uploaded the complete JSON/CSV evidence. It also removed the temporary CPK and extracted work directory.

The Phase405 Native unit-test run 51803024241 completed **SUCCESS**.

Artifact: pes18-x360-face-gani-frig-ask-source-audit, ID 17854968083, ZIP SHA-256 819ff61b19d2f513da79daddca5bc33b781ca15872c302288a9de4b648655709.

## Gates

| Gate | Status |
|---|---|
| DT13 source archive identity | PASS |
| Three individual Face GANI clip hashes | PASS |
| Both ASK and FRIG re-extracted from same DT13 CPK | PASS |
| All 177 GANI channels joined via FRIG to ASK | PASS |
| All 3,765 full keys decoded | PASS — structural/raw endpoint agreement |
| Candidate quaternion values normalized | PASS — format candidate only |
| GANI quaternion axes/sign convention engine-verified | OPEN |
| GANI vector basis and translation scale proven | OPEN |
| GANI absolute/delta semantics proven | OPEN |
| Animation ASK to render ASK retarget composition proven | OPEN |
| Frame tick/rate and interpolation matched to runtime | OPEN |
| Animation-driven 100117 weighted mesh deformation validated | NOT VALIDATED |
| Production GLB/APK approval | NO |

## Next proof required

1. Determine whether the GANI quaternion keys are animation-space absolute rotations or deltas, using the identity animation ASK table as the neutral reference.
2. Find a source-supported composition from animation local transforms to the render ASK/model local bind transforms; test both multiplication order and coordinate basis without selecting a result merely because the mesh moves.
3. Resolve the seven Phase404 render-quaternion exceptions and the skf_head/helper-parent cases.
4. Establish vector units and frame timebase/interpolation independently.
5. Only then run controlled CPU deformation of the original 2,178 weighted 100117 face vertices for blink, mouth and brow clips, with per-mesh influence validation and plausible motion checks.

Until those gates pass, this phase remains diagnostic. No production GLB, APK, roster, player registry, or save data is generated or modified.
