# PHASE359 — AI-vs-AI PES-Style 3D Football Foundation

## Product target

Build an original KeeyX football game aiming to exceed PES in match realism. This is a demanding product target, not a claim that the current build already does so. The goal is realism in ball behaviour, player movement, physical duels, animation transitions, tactical decisions, stadium atmosphere and presentation—not graphics alone.

All 22 footballers are AI-controlled. There is no user-controlled player, joystick, manual pass/shoot action, or player switching during matches. Match interaction is spectator-only: watch, pause, change simulation speed, or skip to the final result.

Native Android remains the runtime. Filament is the 3D renderer foundation. PES2018 assets may be used only where provenance, container integrity, decoding, skeleton/rig compatibility and identity mapping are verified. No WebView replacement and no fabricated player identities.

## Current verified baseline

- Master League `GameScreens` offers a watch path and a skip/results path for the user's weekly fixture.
- Watch uses `MatchEngine` to determine the authoritative score and scorer events, then `LiveMatchSim` stages a deterministic 5,400-tick AI-vs-AI timeline. `LiveMatchView` has pause, 1x/2x/4x/8x speed and Skip-to-result.
- Critical realism gap: `LiveMatchSim` still stages the precomputed goals at scripted times/locations. Most open play is simplified. It is not yet an emergent simulation where 22 agents, ball physics and rules independently generate the authoritative score.
- `LiveMatchView` still renders the pitch and player markers with Android Canvas 2D. It is not yet a 3D match renderer.
- `KxGlbViewerActivity` is a Filament GLB smoke-test viewer. Its default asset is a static diagnostic reference, not a full identity-matched footballer.
- Current FMDL components do not yet prove complete PES18 player assemblies, compatible skeleton, skinning, bind matrices, materials, or animation clips.
- The separate `PlayMatch` / `PlayMatchView` prototype has direct controls. It is not the selected match direction and must not be wired into the watch/skip flow.

## Implemented foundation in this phase

- `SpectatorPlayerContacts` resolves overlapping positions among all 22 AI players in pitch metres, deterministically and with bounded work. It is a positional spacing constraint, not yet a complete body/limb collision solver.
- `LiveMatchSim` provides a simple deterministic parabolic flight-height profile for passes and shots. It makes ball height available to the 3D bridge; it is a kinematic presentation arc, not yet full gravity/Magnus/impact physics.
- `MatchWorldFrame` captures all AI players, pitch-metre coordinates, heading, approximate locomotion state, keeper/possession flags, 3D ball coordinates, score and tick into a reusable snapshot for a renderer.

## Realism pillars and acceptance requirements

1. **Ball physics** — real-time gravity, drag, bounce, rolling resistance, spin/Magnus curve, surface response, foot/head/body impacts, first touch and goalkeeper deflections. Validate trajectories and contacts against repeatable test cases.
2. **Player biomechanics** — acceleration curves, inertia, braking distance, turning radius, centre of mass, balance, foot planting, momentum transfer, contact reactions and recovery. No instant direction changes or sliding feet.
3. **Motion matching and animation** — identity-compatible skeletons, retargeted motion, locomotion blending, foot IK, root motion, action transitions, procedural upper-body aim, anticipation, recovery and goalkeeper motion.
4. **Tactical AI** — formation roles, pressure cover, passing lanes, scanning, off-ball runs, defensive compactness, marking handover, transition phases, pressing triggers, offside line, fatigue and tactical adaptation.
5. **Football intelligence** — contextual first touch, pass risk, preferred foot, body orientation, shielding, aerial timing, shot selection, keeper positioning, set-piece routines and referee rules.
6. **Authentic 3D presentation** — 22 distinct player identities, detailed kits, boots, pitch materials, goal/net deformation, stadium architecture, crowd motion, lighting, weather, camera language, replays and broadcast overlays.
7. **Audio and atmosphere** — spatial crowd bed, stadium reverb, contextual chants, boots/ball contact, referee whistle and verified commentary mapping with no invented player-name crosswalk.
8. **Performance and scale** — LOD, instancing, frustum/occlusion culling, streaming, animation budget, texture memory limits, thermal governor and device profiling.

## Delivery gates

### Gate 1 — stable AI simulation
- 22 AI players remain deterministic for a fixed seed.
- Contact-spacing tests pass for overlaps, coincident positions, pitch boundaries and repeated resolution.
- Skip-to-result reaches full time and preserves the same authoritative score and player events as watch mode.
- No direct player controls are exposed in the match UI.

### Gate 2 — true 3D scene
- Filament renders the pitch, goals, ball and at least one complete verified footballer.
- Camera and world-coordinate mapping are correct.
- A diagnostic body part or static component is never represented as a complete player.
- Debug APK build and physical-device scene validation succeed.

### Gate 3 — physical ball and player motion
- Ball height, speed, spin, bounce and impacts affect both rendering and match decisions.
- Player acceleration, braking, turning, contacts and balance are repeatable and covered by tests.
- First touch, passes, shots, tackles and goalkeeper actions use compatible animations and physical events.

### Gate 4 — emergent 22-player football
- Goals, fouls, offside, corners, throw-ins, free kicks, penalties and saves emerge from the simulation rather than being pre-scripted score events.
- AI decisions account for tactical roles, context, player skill and stamina.
- Watch and skip run the same simulation seed/model and produce the same final result and match facts.

### Gate 5 — realism and performance validation
- Compare against observable football behaviours and reference match footage using explicit criteria; do not claim to exceed PES by subjective wording alone.
- Profile the target Android devices for frame pacing, thermal load, RAM, GPU and sustained play duration.
- Only promote the realism target to a verified achievement when the evidence exists.

## Non-regression and provenance

- Work only on `KeeyX-Update`; do not change `main` without explicit approval.
- Preserve Master League, saves, `.Xsave`, online play, audio and non-match systems.
- Original PES source assets remain byte-identical; derived assets require manifests and hashes.
- `0.zip` and Body v11 remain references, not automatically trusted production assets.
- No asset, identity, animation, match realism or performance is called verified without reproducible evidence.