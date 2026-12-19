# Phase 158 — Filament GLB Viewer Smoke-Test Wiring

## Implemented on main
- Added `KxGlbViewerActivity`, a native Android Activity using Filament's `ModelViewer` helper.
- The viewer loads a bundled local GLB through Android assets. Default test input: `players/preflight_arm_reference.glb`.
- Added frame scheduling with Choreographer and stops scheduling while paused; calls ModelViewer cleanup on destroy.
- Registered the Activity as non-exported in AndroidManifest.
- Added a clearly labeled "BUKA MODEL UJI 3D" entry in the player appearance tab.

## Important limitations
- The bundled asset is a preflight arm reference, not a complete player model, not a PESDB identity, and not suitable for assigning to a footballer.
- This is a renderer smoke-test path only. It does not assemble body parts, reconstruct game materials, or add skeleton/skin animation.
- The appearance selections remain metadata and are not yet applied to the GLB.
- No Gradle build, APK build, or Android device runtime test has been performed in this environment. API compatibility and runtime rendering still require verification before this is considered working.
- The release archive `New.Body.Global.Model.v11.zip` has not yet been inspected or imported.

## Next gate
Build the app and resolve any Filament API/compiler mismatches, then verify the test GLB opens and renders on-device. Only after that, inspect an authorized complete model source and validate rig, textures, and identity before linking it to a player. Keep PESDB card IDs separate from internal IDs and preserve `.Xsave`.
