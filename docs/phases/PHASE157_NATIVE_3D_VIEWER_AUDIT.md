# Phase 157 — Native 3D Viewer Integration Audit

## Findings
- `app/build.gradle` declares Filament Android, gltfio, and utils 1.56.0.
- The current source tree does not contain `KxGlbViewerActivity.java` or another native GLB viewer activity.
- `AndroidManifest.xml` does not register a GLB viewer activity.
- `KxPlayerAppearancePreview` is an options panel only. Its selected kit, boots, hair, tattoo, and sleeve values are metadata; it does not render a 3D model.
- `KxGlbPlayerRegistry` correctly fails closed for individual player assignments and exposes the static component assembly only with an explicit non-player status.
- The packaged static component manifest explicitly reports missing skeleton hierarchy, joints, inverse bind matrices, skin weights, complete body assembly, and reconstructed materials/textures.

## Safe UI correction
- Updated the player appearance editor copy so it no longer implies an active GLB preview. It now states that 3D preview is not active and appearance options are metadata only.

## Not claimed complete
- No Filament viewer implementation is present or verified.
- No model from release `leeyx-body-v11` has been imported into the app.
- No individual PESDB identity has been assigned to a 3D model.
- No Android build or device runtime test was run.

## Next implementation gate
1. Inspect the authorized Global Body Model v11 archive and inventory its file formats.
2. Identify a complete character mesh and its matching skeleton/material resources.
3. Export one test character to glTF/GLB while preserving rig and material references.
4. Implement and register a lifecycle-safe Filament Activity; load one local test GLB.
5. Verify touch orbit, camera framing, texture/material rendering, memory cleanup, and app background/foreground transitions on Android.
6. Only after validation, connect the viewer to the player editor. Keep PESDB card identity separate from internal player IDs and do not alter `.Xsave` data.

