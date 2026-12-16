# KeeyX Phase 41E — Filament Render Loop Optimization

## Scope
This phase changes only the native GLB viewer frame scheduling in `KxGlbViewerActivity`.

## Changes
- Render one frame when the surface becomes available, when the activity resumes, and after camera interaction.
- Continue requesting frames only while a GLB animation is actively playing.
- Stop scheduling Choreographer callbacks while the viewer is idle.
- Remove a pending frame callback when the activity pauses.
- Avoid scheduling frames while no swap chain is attached.

## Preserved behavior
- Filament Native renderer and GLB loading remain unchanged.
- Existing player asset allow-list, camera orbit/zoom, and animation controls remain unchanged.
- No WebView, JavaScript, CDN, or network dependency was added.

## Validation
- Source-level checks confirm the unconditional frame reschedule was removed.
- ZIP integrity is checked after packaging.
- Android Gradle build/device validation has not been run in this environment; do not treat this phase as an APK release.

## Known limitation
The current three GLB models still need actual embedded animation clips. This phase optimizes rendering and does not create skeletal motion or morph targets.
