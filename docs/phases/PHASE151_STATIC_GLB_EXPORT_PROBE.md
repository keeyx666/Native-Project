# Phase 151 — Static GLB Export Probe

## Completed
- Added `tools/pes_model/fmdl_static_glb_export.py`, an experimental exporter for FMDL static geometry.
- Exported `source-reference` model component `common/arm.fmdl` to `app/src/main/assets/players/preflight_arm_reference.glb`.
- Reopened the generated GLB with `trimesh` and validated the round-trip geometry.
- Kept the GLB as a preflight/reference asset; it is not mapped to any player identity or normal player registry entry.

## Measured result
- Source FMDL: `common/arm.fmdl`
- Meshes: 1
- Vertices: 1,690
- Triangles: 3,146
- GLB size: 58,820 bytes
- GLB round-trip: 1 geometry, 1,690 vertices, 3,146 faces
- Geometry values and indices passed the source parser's finite/range checks.

## Explicit limitations
- Static geometry only. No external SKL record decoding, joint hierarchy, inverse bind matrices, or glTF skin weights.
- No FMDL material/shader mapping and no FTEX image decoding/conversion; default material only.
- No animation clips or morph targets.
- `arm.fmdl` is one body component, not a complete footballer.
- Repository inspection found `KxGlbPlayerRegistry.java` and Filament dependencies, but no `KxGlbViewerActivity` or Filament renderer implementation in the current Android Java source tree. Existing documentation describing a completed viewer is not proof that the implementation is present in this source snapshot.
- No Gradle wrapper/system Gradle or Android SDK is available in this runtime, so APK compilation/device rendering was not performed.

## Tests
- `node --test test/native-release-contract.test.js`: 9/9 passed.
- Full backend `npm test`: 128/129 passed. One existing assertion in `test/android-release-preflight.test.js` expects hard-coded `KeeyX-1.0.0.apk`, while `.github/workflows/build-native.yml` correctly emits version-variable `KeeyX-${VERSION_FILE}.apk`. This unrelated test/workflow expectation mismatch was left unchanged.

## Next required work before a real 360° player preview
1. Obtain/verify a documented SKL binary parser and bind-pose interpretation.
2. Decode FTEX textures and resolve FMDL materials/shaders.
3. Assemble all required body/head/hands/legs/kit/boots assets into one complete character.
4. Generate glTF skin/joints/inverse-bind matrices and validate deformation.
5. Implement/restore the actual Android Filament viewer and wire appearance editing controls to model materials/parts.
6. Run Gradle build and test on Android devices at multiple screen sizes.
