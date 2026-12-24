# PHASE364 — Native Regression Audit and PES18 Production Gate

Date: 2026-12-24
Repository: keeyx666/Native-Project
Working branch: KeeyX-Update
Audit base: 3338a07ee21d0a41bfbf0469ad7f07cf7b7b81af

## 1. Branch and CI baseline

- The working branch HEAD matched the audit base before this report was written.
- The main branch remained at bdd0a09a88b1a693df15076ee48631c45f6a3367 during the pre-write check.
- Build KeeyX, run 844 (51517199660): completed successfully.
- Native unit tests, run 2371 (51517199607): completed successfully.
- The build run completed APK variant validation, test execution, Release APK build/verification and artifact upload.
- The unit run completed native JVM tests, PESDB Release Data Pack tooling tests, debug APK compilation and cloud .Xsave backend validation.
- These are CI results for the audited commit only. No physical-device or Android instrumentation run is claimed.

## 2. PES asset inventory and production decision

- The audited source inventory reports 127 FMDL, 17 FTEX and 7 SKL source members; the packaged static component directory contains 34 GLBs.
- All 34 GLB assets passed the recorded round-trip validation.
- The GLB registry audit reports zero identity-matched complete players, no packaged glTF skin/joint/inverse-bind data, no original FTEX materials in GLB, and no verified player identity assignment.
- The reference component assembly is static geometry only. It does not establish complete torso/core, boots/feet, proven assembly transforms, skeleton hierarchy, skin weights or original material bindings.
- The FTEX audit confirms headers but not pixel codec, mip layout, decoded texture payload or FMDL material/shader binding.
- PES18 remains the production target. Body Global Model v11 / PES21-reference experiments remain research-only and must not be promoted as PES18 player assets.
- The base CPK and split content.rar work provides source discovery evidence, not a production-ready player. The recorded nested inner-CPK TOC coverage is partial; the torso ranker has not produced a production-approved complete player.
- KxGlbPlayerRegistry must continue to fail closed for individual player assignment until identity, rig, materials and deformation are validated.

Decision: no unvalidated player GLB, guessed player identity, guessed bone parent, unverified texture or static component assembly is promoted into the production player registry.

## 3. Edit Player preview and cosmetic state

- The editor 3D viewport currently loads match/keeyx_native_match.glb, the KeeyX procedural articulated scene. It is a real Filament 3D preview, but not an authentic PES18 player model.
- The live preview supports procedural kit-color, boots-color, hair-style, sleeve, socks and movement-style selections.
- Tattoo and accessory values are saved as appearance metadata. They are not attached to a validated PES mesh/material in the Filament 3D scene. The Canvas fallback draws simplified cosmetic marks; this is not 3D PES asset integration.
- Do not claim tattoo/accessory mesh integration until actual mesh/material attachment, player binding and render validation exist.

## 4. Save and VIP/Non-VIP regression evidence

The current native test tree contains 126 JVM test classes. Relevant coverage includes:

- NativePlayerEditorRepositoryTest: player profile edits, cosmetic metadata, accessory metadata, offline/competitive editor guard, edit-integrity marking and .Xsave round trips.
- SaveFileCodecTest, XsaveSignatureVerifierTest and related save tests: envelope migration, gzip, strict signed-.Xsave acceptance/rejection, wrong-password/tamper rejection, encrypted legacy compatibility and metadata round trips.
- NativeVipFeatureGateTest and NativeVipAccessPolicyTest: Free denial of VIP-only features, verified VIP allowance, save import/export remaining free, and fail-closed entitlement behavior.
- SaveIntegrityTest: player-edit and other save mutation reasons block competitive eligibility.

The CI run for the audit base passed its configured native JVM test step and cloud .Xsave backend validation. This is automated regression evidence; it is not a manual import/export session on a phone.

## 5. UI interaction audit — initial source pass

The static pass counted native listeners in the eight principal UI/controller sources below. Counts are source listener occurrences, not proof that every flow was manually exercised.

| Source | Click | Checked-change | Touch | Long-click |
|---|---:|---:|---:|---:|
| GameScreens.java | 175 | 6 | 0 | 0 |
| CareerScreens.java | 15 | 0 | 0 | 0 |
| GameShell.java | 28 | 0 | 0 | 0 |
| KxMasterLeague.java | 23 | 0 | 1 | 3 |
| KxMlPages.java | 6 | 0 | 0 | 0 |
| MainActivity.java | 60 | 0 | 0 | 0 |
| KxMusicOverlay.java | 33 | 1 | 1 | 0 |
| MusicPlaybackService.java | 0 | 0 | 0 | 0 |

- No TODO, FIXME or UnsupportedOperationException marker was found in these eight sources.
- One empty click callback in KxMusicOverlay deliberately consumes taps inside the overlay card so the scrim does not close the panel; it is not a missing user action.
- The older docs/native-migration/INDEX_FUNCTION_INVENTORY.md still lists 450 source-reference functions and 287 DOM IDs as a parity checklist. It has not been reconciled function-by-function against the current native implementation and tests.
- Therefore this is an initial interaction/source audit, not a completed app-wide button/function audit.

## 6. Orientation and physical-device boundary

- PHASE363 records the editor's persistent 3D viewport, six-tab layout, portrait/landscape adaptation, full-width landscape layout and slogan retention.
- No Android instrumentation test source was present in the inspected tree. Orientation reflow, touch/rotation behavior, .Xsave UI flows and actual VIP/Non-VIP screen states remain device-validation items.
- Do not describe the app as physically tested or declare all buttons fully verified based only on CI.

## 7. Next gates

1. Reconcile every active native screen and callback against the function inventory, recording owner, state mutation, persistence, entitlement rule, error path and test.
2. Continue PES18 candidate work only from hash-verified PES18 sources. Resolve a complete body/torso and matching face/hair/kit/footwear, exact skeleton hierarchy, bone indices, skin weights, bind/inverse-bind transforms, coordinate basis, materials, UVs and decoded textures.
3. Validate neutral pose and real PES18 animated deformation before exporting one complete GLB and assigning any identity.
4. Connect tattoo/accessory selections to validated 3D mesh/material attachments only after the player asset passes the previous gates; add preview and save/reopen tests.
5. Add Android instrumentation/device regression for portrait/landscape rotation, all six editor tabs, save import/export and VIP/Non-VIP entitlement transitions.
6. Preserve all existing features, the navy/black/electric-blue premium visual direction and the official slogan: Your Football Save, Your Control.

## Status

CI for the audit base is green. Save/VIP logic has relevant passing JVM/backend regression coverage. The app-wide interaction audit, physical-device validation, authentic PES18 complete-player integration and 3D tattoo/accessory attachment remain open. No production PES asset was promoted in this phase.
