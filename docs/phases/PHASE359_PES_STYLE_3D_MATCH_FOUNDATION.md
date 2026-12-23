# PHASE359 — PES-style Native 3D Match Foundation

## Product target

Build an original KeeyX football game with the match feel and feature depth expected from a modern PES-style football title. This is a gameplay and presentation target, not a claim of source-code, branding, or proprietary-asset equivalence.

The production target remains PES2018 source assets where provenance and compatibility are established. The application and runtime remain native Android. Filament is the current renderer foundation; no WebView or browser game layer is introduced.

## Current verified baseline

- `PlayMatch` simulates 22 players at a fixed 60 Hz tick, with touch/gamepad control, AI, passes, shots, tackles, goalkeeper checks, goals, substitutions, stamina, match events and player statistics.
- `PlayMatchView` currently renders that simulation with Android Canvas in 2D. It is not a 3D match view.
- `MatchEngine` and `LiveEngine` are deterministic score / minute-based simulation services. They are not the same as the player-controlled real-time match.
- `KxGlbViewerActivity` is a Filament GLB smoke-test viewer. The bundled default is a static diagnostic arm reference, not an identity-matched footballer.
- Static FMDL component GLBs have geometry but lack a proven complete body assembly, PES18 skeleton, skin weights, bind matrices, and materials. They must not be assembled into fake player identities.
- Current match ball and player simulation are planar. Ball height, spin, robust contacts, and 3D animation-driven movement remain incomplete.
- GitHub Actions on baseline commit `1b826dfeb99d869d44f5535e480c985dc7c8e212` reported native unit tests, debug APK compile, cloud `.Xsave` tests, backend syntax and All Rank contract tests as successful. This does not verify the new 3D renderer or device performance.

## New foundation in this phase

- `PlayerContactSolver` adds deterministic, bounded player-body separation and inward-velocity resolution after the 22 players move each tick.
- `MatchWorldFrame` adds a reusable, allocation-free render snapshot contract. It converts simulation pitch coordinates into explicit world X/Z positions, yaw, locomotion state, goalkeeper/control/possession flags, ball position, score and clock.
- These are integration foundations. They do not yet render player models or provide a full rigid-body physics engine.

## Target gameplay scope

1. Match camera: broadcast, wide, tactical, player-follow, goal replay and camera transitions.
2. 22 identity-matched 3D footballers with LODs, kits, skeletons, skinning and boots.
3. Animation state machine: idle, walk, jog, sprint, turn, stop, acceleration, deceleration, receive, first touch, shield, short/long/through pass, shot, volley, header, tackle, stumble, fall, get-up, goalkeeper dive/catch/parry and celebration.
4. Ball physics: ground roll, flight, gravity, bounce, spin/curve, surface response, player contact, foot strike, head/body collision, goal frame and net.
5. Player controller: analog movement, acceleration, inertia, turn radius, sprint stamina, facing, shielding and contextual actions.
6. Team AI: formation shape, defensive line, pressing, compactness, marking, support runs, offside awareness, goalkeeper positioning, set pieces and substitutions.
7. Match rules: kick-off, half-time, full-time, throw-in, corner, goal kick, free kick, penalty, advantage, offside and referee decisions.
8. Stadium: pitch materials/markings, goals/nets, benches, tunnel, stands, lighting, crowd, weather and time-of-day variants.
9. Broadcast package: score/time HUD, radar, player indicator, replays, goal presentation, commentary, crowd and stadium audio.
10. Performance: LOD, frustum culling, instancing, texture/mesh budgets, render-thread discipline, thermal/FPS governor and device profiling.

## Delivery gates

### Gate 1 — gameplay foundation
- Existing 60 Hz simulation remains deterministic.
- Player contacts are finite, stable and bounded.
- Renderer snapshot covers all 22 players and ball with no per-frame replacement allocations.
- Unit tests cover interpolation, player identity slots, goalkeeper designation and contact edge cases.

### Gate 2 — real 3D prototype
- One complete, provenance-verified PES18 player renders with correct material and rig.
- Camera orbit/zoom and pitch coordinate conversion are correct.
- No diagnostic component assembly is represented as a complete footballer.
- Debug APK builds and the scene is tested on a physical Android device.

### Gate 3 — animation and ball
- At least idle, locomotion, turn, pass, shot and goalkeeper clips are validated from compatible source animation or authored original data.
- Ball height and spin affect both rendering and collision decisions.
- First touch and foot/ball contact are repeatable and testable.

### Gate 4 — 22-player match
- Twenty-two distinct player identities render with animation and LOD.
- Input, camera, AI, referee/rules, set pieces and match presentation run together.
- Performance is measured on the target Android device; no FPS promise is made before that test.

## Non-regression and provenance

- Work only on branch `KeeyX-Update`; never modify `main` without explicit approval.
- Preserve Master League, saves, `.Xsave`, online play, music and all existing non-match features.
- Original PES source assets remain byte-identical. Derived assets require separate manifests and hashes.
- `0.zip` and Body v11 diagnostics remain reference-only, not PES18 production assets.
- No audio cue is assigned from a filename or numeric token alone.
- No player identity, animation, renderer parity or device performance is claimed without a repeatable validation artifact.