# PHASE355 — Native 3D Match Engine Baseline and PES18 Asset Gate

Date: 2026-12-21
Base: main at bdd0a09a88b1a693df15076ee48631c45f6a3367
Branch: phase355-native-3d-engine-baseline

## Objective

Establish the verified starting point for the KeeyX native 3D match engine. Keep the Android application native and use the existing Filament integration as the renderer foundation. Do not promote unverified PES model assets or change original assets.

## Verified current state

- `app/build.gradle` includes Filament Android, gltfio, and utils version 1.56.0.
- `KxGlbViewerActivity` is a native Android Activity using `SurfaceView` and Filament `ModelViewer`.
- The viewer currently loads a static local GLB and runs a render loop. It does not currently expose a verified animation playback path in the implementation inspected for this phase.
- `KxGlbPlayerRegistry` deliberately returns `individual_player_glb_not_yet_verified`; static component assemblies are explicitly not player models.
- Bundled GLBs are static FMDL component references and a preflight arm reference. They are not a complete identity-matched footballer.
- `MatchEngine` is a deterministic Poisson score simulator (`keeyx-poisson-v1`), not a real-time 3D match simulation.
- `PHASE158` and `PHASE38/39` contain historical viewer notes. The current source was checked directly; do not infer current animation capability from the older Phase 39 note.
- The Body Global Model v11 archive audited in PHASE335–349 is not a validated PES18 production source. Its body skeleton was matched to PES21 reference data; the branch notes also identify its package path as PES16. The resulting arm GLBs remain diagnostic-only.
- Release inventory identifies `MINI.PATCH.PES18.V1.zip` (2,074,976,814 bytes) and `PATCH.TURF_PITCH_RUMPUT.zip` as PES18-related source packages. Their full binary contents have not been inspected in this phase.

## Confirmed CI baseline

For main commit `bdd0a09a88b1a693df15076ee48631c45f6a3367`, GitHub Actions reported:
- Native unit tests: success.
- Build KeeyX: success.

These results validate that commit's configured CI jobs only. They do not validate 3D rendering or device performance.

## Architecture decision

Keep the app and game services in native Android Java. Keep the 3D renderer behind a dedicated game-rendering module boundary.

Planned layers:
1. Native game host and lifecycle integration.
2. Filament renderer, camera, lighting, render targets, and asset loading.
3. PES18 asset decoding/import pipeline, with provenance and validation reports.
4. Character assembly and rig/skinning runtime.
5. Animation sampling/retargeting only from validated PES18 animation data.
6. Ball and player movement/physics.
7. Tactical AI and match simulation, separated from rendering.
8. Match presentation: broadcast camera, replay, score HUD, and controls.

Do not couple Master League save logic, VIP, online league, or `.Xsave` serialization to renderer internals.

## PES18 target gate

PES18 is the production target. Before generating or assigning a player GLB:
- Inspect actual PES18 release source assets and establish their game/version provenance.
- Identify matching PES18 FMDL, SKL, textures/materials, and animation sources.
- Prove vertex/index layout, skin influences, bone mapping, render hierarchy, coordinate basis, and bind transforms.
- Validate a neutral pose and at least one real PES18 animated pose against independent reference evidence.
- Preserve original source files byte-for-byte; derived outputs must be separate and clearly identified.
- Reject any asset with missing or ambiguous rig/material provenance.

PES21 Body v11 diagnostics may inform tooling research only; they are not a substitute for PES18 source validation.

## First implementation milestone

Build a controlled native prototype only after a verified PES18 static player asset is available:
- one complete player model;
- local camera orbit/zoom and automatic framing;
- stable rendering on Android 12 / Adreno-class hardware;
- explicit load/error status and lifecycle-safe resource cleanup.

Then add a verified animation clip and one-player movement. Only after those gates pass should the team expand to 22 players, ball physics, tactical AI, stadium environment, replay, and broadcast camera.

## Non-regression requirements

- No WebView/HTML/JavaScript/Capacitor UI.
- Do not modify original files under `app/src/main/assets` or source archives during this phase.
- Do not assign static component GLBs as footballers.
- Do not claim 22-player gameplay, animation parity, or device performance without direct tests.
- Preserve all existing features and `.Xsave` behavior.
- Do not merge this branch into `main` without explicit user approval.

## Status

**Baseline and implementation gates documented.** No renderer code, model asset, player registry, Master League data, or save format was changed. The next blocking input is a directly inspectable PES18 player/animation source package, followed by source-level validation.
