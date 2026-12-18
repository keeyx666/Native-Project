# Phase 27 – GLB Player Asset Pack

Added the two user-provided GLB models to Android app assets:
- `players/hernan_crespo.glb`
- `players/kevin.glb`

A manifest maps stable player asset IDs to their files. This phase packages assets only. The current `KxPlayerAppearancePreview` still renders `KxPlayerFigure` (Canvas 2.5D); a GLB-capable renderer and animation pipeline are not connected yet. No APK build or device test was performed.
