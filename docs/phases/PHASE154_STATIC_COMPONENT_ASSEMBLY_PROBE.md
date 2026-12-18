# Phase 154 — Static Component Assembly Probe

## Completed
- Combined the 13 previously validated static component GLBs into one GLB scene while preserving each component's source-space coordinates.
- Reopened the combined GLB with `trimesh` and checked geometry, vertex, and triangle counts.
- Added `reference_component_assembly.report.json` alongside the GLB.

## Validation
- Source components: 13
- Scene geometries after export: 21
- Vertices: 16,640
- Triangles: 29,220
- Round-trip geometries: 21
- Round-trip vertices: 16,640
- Round-trip triangles: 29,220
- GLB bytes: 563,340

## Important limitations
- This is a static multi-component reference assembly, not a complete player model.
- No verified torso/core body, boots/feet, or all required body parts are guaranteed in this subset.
- Source-space coordinates were preserved; no unverified transforms were guessed.
- No SKL hierarchy, skin weights, inverse bind matrices, animation, FTEX texture decode, or FMDL material/shader reconstruction is included.
- Do not register this asset as a finished player model. It is for pipeline and viewer smoke-testing only.
- No Android APK build or device test was run; the runtime lacks a verified Android SDK/Gradle build environment.

## Next work
1. Finish a complete source asset set including body core, head, both arms/hands, legs, boots, and kit.
2. Decode SKL hierarchy and bind transforms, then export skin joints/weights and inverse bind matrices.
3. Decode FTEX and map FMDL material/shader references.
4. Implement and wire the Android Filament viewer, then validate rotation and appearance updates on devices.
