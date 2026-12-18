# Phase 38 – Native GLB Renderer

## Implemented
- Replaced `KxGlbViewerActivity` WebView/Three.js implementation with Android SurfaceView + Google Filament.
- GLB files are loaded from bundled app assets (`players/hernan_crespo.glb`, `players/kevin.glb`).
- Added Filament Android, gltfio, and utils dependencies (1.56.0).
- Added touch orbit and pinch zoom controls.
- GLB material resources are loaded locally; this viewer does not fetch Three.js or models from a CDN.
- Kept the existing activity name and intent extras so current profile launch points remain compatible.

## Not yet verified
- Gradle compilation could not be run in this environment because neither `./gradlew` nor a system `gradle` executable is available.
- No APK/device runtime test was performed.
- Model framing is currently a generic camera target; automatic GLB bounds fitting is not yet implemented.
- This replaces the GLB viewer renderer only. It does not make the entire KeeyX application 100% native or complete the 3D Match Engine.

## Dependencies
- `com.google.android.filament:filament-android:1.56.0`
- `com.google.android.filament:gltfio-android:1.56.0`
- `com.google.android.filament:filament-utils-android:1.56.0`
