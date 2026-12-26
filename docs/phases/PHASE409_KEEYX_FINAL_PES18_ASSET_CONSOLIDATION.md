# PHASE409 — KeeyX Final PES2018 asset consolidation

Date: 26 December 2026 (Asia/Jakarta)  
Repository: `keeyx666/Native-Project`  
Working branch: `KeeyX-Final`  
Base: `KeeyX-PES-New` at `2ffd2ccfc4fc9f819182d4148550a69cc11841a9`

## Scope

This branch consolidates PES2018 X360 asset and face-animation work from `KeeyX-Claude`, `KeeyX-PES-New`, and `KeeyX-Update`. It selectively ports PES-specific code, evidence, regression tests, and metadata. The other source branches remain unchanged. `main` is not modified.

## Imported

- Existing PES-New DT13 Face source pack, clip inventory, FRIG/ASK crosswalk, Java source reader, and fail-closed runtime guard.
- Claude: bounded DT13 GANI extraction, ASK bind-quaternion candidate, FACE bind/skinning proof, FRIG/ASK full-key crosswalk, and regression suites.
- Update: 181-clip GANI-to-FRIG group/unit/bone audit, common FACE model checks, BODY SKL inverse-reference and facebonepoint diagnostics, plus PHASE407/408 Player Appearance 100117 preview/assembly metadata.
- Static preview/assembly descriptors and a data-only Java source-hash/status contract plus test are included. No SAF screen route is ported.

## UI boundary

No screen, layout, drawable, or navigation file is changed by this consolidation. UI changes from the source branches, including `KxBodyAssetsScreen`, were deliberately excluded. The preview helper is present, but no new screen entry or button was added.

## Asset and runtime status

The 100117 FACE and HAIR sources are represented by a seven-mesh static preview descriptor (4,055 vertices, 6,246 triangles). A separate body+FACE+HAIR diagnostic assembly descriptor reports eight meshes (10,821 vertices, 17,094 triangles). The playersuit body is a generic PES18 X360 candidate, not proven to be the identity-specific 100117 body. FACE/HAIR remain static overlays; their head-parent binding and face skinning are not validated.

The DT13 source pack contains 181 clips, two 31-bone ASK variants, and a 32-unit/59-channel FRIG rig. GANI group-to-FRIG unit-to-ASK bone identity mapping is validated in the audit evidence. This does not prove quaternion composition, vector scale/basis, timebase/interpolation, or renderer skinning.

Therefore:
- Face animation playback remains fail-closed.
- Player 100117 registry assignment remains fail-closed.
- Static GLB outputs remain user-selected preview artifacts; their binary files are not bundled in this source consolidation or APK.
- No production player, roster, or save assignment is approved.

## Validation

At the source-branch checkpoint:
- `KeeyX-PES-New`: native unit tests SUCCESS.
- `KeeyX-Update`: native unit tests SUCCESS.
- `KeeyX-Claude`: PES18 Face-Hair Rig Correspondence Audit SUCCESS; native unit tests were still pending at the time checked.

This branch requires its own CI validation after the selective port. No production-readiness claim is made.
