# Phase 156 — GLB Registry Integrity and Asset Readiness

## Work completed
- Audited every packaged GLB by reopening it with trimesh and recording geometry, vertex, triangle, byte-size, and SHA-256 data.
- Audited source inventory for FMDL, FTEX, and SKL files.
- Corrected `KxGlbPlayerRegistry`: it no longer invents paths to absent `hernan_crespo.glb`, `kevin.glb`, or `thibaut_courtois.glb` assets. Individual player assignment now fails closed until a verified model exists.
- Added an explicit static component reference resolver, labeled as not being a complete player model.
- Added a regression test for the registry and its packaged reference asset.

## Validation
- Backend contract suite: 130/130 passed.
- GLB reopen/round-trip results: see `tools/pes_model/phase156_glb_registry_asset_audit.json`.
- ZIP CRC validation: performed after packaging.

## Known blockers / not claimed complete
- The current GLBs contain static geometry only.
- SKL binary record layout, hierarchy, bind transforms, and FMDL bone-group to glTF joint mapping remain unverified.
- FTEX decoding and FMDL material/shader association are not implemented.
- There is no verified complete player body assembly or individual identity-matched player model.
- The 360-degree HTML viewer exists as an asset, but it is not connected to the native player appearance editor; it also loads Three.js modules from a CDN.
- No Android SDK or Gradle wrapper is available in this runtime, so no APK was built.

## Next technical gate
Decode and validate one complete SKL hierarchy against the matching FMDL bone groups, then export one complete skinned character with original material/texture references and verify it in the Android renderer before assigning it to any player.
