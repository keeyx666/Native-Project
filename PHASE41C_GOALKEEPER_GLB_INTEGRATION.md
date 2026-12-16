# Phase 41C – Goalkeeper GLB Asset Integration

## Changes made
- Added the supplied `thibaut courtois.glb` file to `app/src/main/assets/players/thibaut_courtois.glb`.
- Expanded the native GLB viewer's local asset allowlist to accept the goalkeeper GLB.
- Updated `KxGlbPlayerRegistry.resolve(...)` so goalkeeper profiles resolve to the packaged goalkeeper reference model instead of returning an empty asset path.
- Kept the identity-match flag false and the status explicit: this is a reference goalkeeper model, not a verified likeness assignment for every goalkeeper.

## Scope and limitations
- This adds one goalkeeper reference GLB only. It does not create unique models for all goalkeepers or all 1,750 player records.
- It does not add football animation clips. The viewer can only play clips embedded in the GLB; the supplied model's animation state must be inspected separately.
- No proprietary PES FMDL/SKL assets were copied into the app.
- Gradle build and Android device testing have not been run. Treat this as source/assets integration, not a verified APK.
