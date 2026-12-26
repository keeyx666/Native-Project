# PHASE405 — PES18 X360 Face GANI Full-Key Candidate Crosswalk

Date: 25 December 2026 (Asia/Jakarta)  
Branch: KeeyX-Claude  
Implementation: tools/pes_model/pes18_x360_face_gani_key_candidate_crosswalk.py  
Tests: tools/pes_model/tests/test_pes18_x360_face_gani_key_candidate_crosswalk.py

## Result

**PASS — all 3,765 source GANI keys across 177 channels were decoded; every channel's key count, maximum tick and first/last raw fields agree with the independent Phase400 decoder. All 177 channels join through the exact FRIG unit/channel map to ASK records. OPEN — quaternion axis/sign/runtime convention, animation-to-render retarget, vector basis/scale, and animated mesh deformation.**

## Exact original DT13 sample clips

All three clips were extracted directly from the source-pinned DT13 X360 CPK and individually size/SHA-256 checked:

| Clip | Bytes | SHA-256 | Frames |
|---|---:|---|---:|
| add_eyeblink_single.gani | 1,584 | d44f8b6d8f69dbc1554aefc9ffcf0459a8b0acaac55254ddba72a78313d5c957 | 8 |
| add_kuti.gani | 29,152 | 319f6193a0f3ba777e437e781818ff6b71707143932a5cec37afa25552702cc3 | 424 |
| head_brwup_grit_eyc.gani | 5,792 | 4717e00b037e19e63b9121563d52f298909ad74cfbae82b6eaec99090c098b85 | 31 |

The two ASK variants and FRIG were re-extracted from the same original DT13 source CPK in the same workflow.

## Full-key decoding and rig crosswalk

The full-key layer uses Phase400's big-endian X360 parser as its structural oracle. Before emitting results, it verifies for every channel:
- exact GANI group and channel;
- exact FRIG unit and observed channel type;
- corresponding ASK bone and parent metadata;
- full decoded key count and maximum accumulated tick;
- first and last raw key fields against Phase400.

GANI channel index is never treated as a bone index.

The packed quaternion fields are converted to xyzw only as a PES-family candidate. The revised candidate formula uses field fractions divided by 2^bits (not 2^bits−1), derives the third axis component from 1−y−z, normalizes the axis and uses a half-angle of theta × π/2. This matches the formula documented by the community PES-family decoder at https://github.com/jhnzbdev/pes-gani/blob/master/pes_gani/pesmtar.py. That implementation documents PES2021; it is adjacent evidence for the formula, not proof of the PES2018 X360 renderer's axis/sign convention. The X360 bit layout and endian handling remain independently validated by Phase400 raw-field regression.

| Clip | Total keys | Animated channels | Animated rotation / vector channels |
|---|---:|---:|---:|
| Eyeblink | 75 | 7 | 5 / 2 |
| Mouth add_kuti | 3,127 | 23 | 7 / 16 |
| Brow head_brwup_grit_eyc | 563 | 47 | 23 / 24 |
| **Total** | **3,765** | — | — |

The real channel sets include eyelid/orbicularis tracks for blink; jaw/lips/cheeks/nasolabial folds/nose wings for mouth; and brow/glabella plus other facial channels for brow-up. These are original source tracks, not synthetic fixtures.

## Candidate quaternion versus bind evidence

After changing the denominator to 2^bits, every candidate quaternion remains finite and normalized to floating-point precision (maximum norm error approximately 2.22 × 10⁻¹⁶). That verifies numerical normalization, not the renderer's axis/sign convention.

For each clip's first rotation key:
| Clip | Matching render ASK bind within 0.01° | Matching identity within 0.01° |
|---|---:|---:|
| Eyeblink | 0/27 | 21/27 |
| Mouth add_kuti | 0/27 | 20/27 |
| Brow head_brwup_grit_eyc | 0/27 | 14/27 |

The animation ASK's 27-entry table is identity for all entries, while the render ASK has non-identity rotations. The frequent identity matches and zero direct render-bind matches suggest that GANI may be authored in animation space or as offsets requiring retarget to the render rig. This is a hypothesis, not a proven absolute/delta composition.

## Important unresolved vector issue

Vector channels are decoded as big-endian half/single-precision values and retained in source units. Some facial vector tracks contain large-magnitude raw half values; applying an assumed PES2021 translation scale (for example 0.01) would produce large movements with no independent X360 unit/basis proof. Those candidate CPU deformation results were rejected and are not treated as skinning evidence. No translation scale, coordinate basis, absolute-versus-delta interpretation, or X360 frame timebase is approved. The GANI header's raw rate bytes remain preserved rather than being silently converted to FPS.

## Workflow and CI

The corrected full-key Phase405 workflow run 51803827646 completed **SUCCESS** on commit cf94e32940ae6607f6bee3a5e1a83e89e5282914. It downloaded the verified Phase402 FACE MODEL artifact, re-extracted both ASK files and FRIG from the pinned DT13 CPK, verified and decoded all three selected GANI clips, performed all 177 FRIG/ASK channel joins, and uploaded the JSON/CSV/source evidence. Temporary CPK and extracted working files were removed.

Native unit-test run 51803827604 also completed **SUCCESS**.

Artifact: pes18-x360-face-gani-frig-ask-source-audit, ID 17855543590, ZIP SHA-256 b057140dc34f7d392d0c989259baab36198455fcd61615858266e8564734af2e.

## Gates

| Gate | Status |
|---|---|
| DT13 source archive and three individual GANI hashes | PASS |
| Both ASK and FRIG re-extracted from same DT13 CPK | PASS |
| All 177 GANI channels joined via FRIG to ASK | PASS |
| All 3,765 keys decoded and checked against Phase400 raw endpoints | PASS |
| Candidate quaternion normalized under PES-family formula | PASS — candidate only |
| GANI quaternion axes/sign convention engine-verified | OPEN |
| Animation ASK to render ASK retarget composition proven | OPEN |
| GANI vector basis and translation scale proven | OPEN |
| Frame tick/rate and runtime interpolation matched | OPEN |
| Animation-driven 100117 weighted mesh deformation validated | NOT VALIDATED |
| Production GLB/APK approval | NO |

## Next proof required

1. Resolve the four eyelid quaternion/helper frames and the three lower-lip rotation-versus-position reference discrepancy from source evidence.
2. Determine the GANI-to-animation-rig absolute/delta semantics, then prove how that rig is retargeted to the render ASK and FACE MODEL.
3. Establish vector basis/scale and X360 tick-rate/interpolation without importing PES2021 assumptions.
4. Only after those gates pass, perform controlled CPU deformation on all 2,178 original weighted 100117 vertices for blink, mouth and brow clips. Verify expected deformation per region and preserve every original mesh palette/weight index.

No production GLB, APK, roster, player registry, or save data is generated or modified.
