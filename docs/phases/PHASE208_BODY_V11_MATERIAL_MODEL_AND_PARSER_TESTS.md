# PHASE208 — NEUTRAL BODY V11 MATERIAL MODEL AND METADATA PARSER TESTS

Date: 2026-12-19
Branch: main

## Changes committed

1. Added `app/src/main/java/com/keey/x/BodyMaterialAsset.java`.
   - Represents source asset identity, shader/technique labels, per-mesh UV channel availability, named texture-role references, and unresolved roles.
   - Parses a normalized JSON metadata contract through `fromJson(JSONObject)`.
   - Keeps UV0/UV1 as distinct channel identifiers.
   - Rejects unknown/duplicate UV channels, missing required metadata, invalid role values, and a role marked both resolved and unresolved.
   - Exposes immutable sets/maps to prevent later code from silently mutating the source metadata.
   - Explicitly does not parse binary FMDL or infer PES shader semantics.

2. Added `app/src/test/java/com/keey/x/BodyMaterialAssetTest.java`.
   - Skin_Occ Base remains explicitly unresolved.
   - UV0 and UV1 remain separate.
   - Invalid and duplicate UV channels are rejected.
   - Conflicting resolved/unresolved role declarations are rejected.
   - Metadata collections are immutable.

## Commits

- Model: `3b4c9087b11d4346af02fb337b01d7bf31ec1222`
- Tests: `c19e67d66a3063cc42f6961d341cb71f7d768c0b`

## Important scope boundary

This is a neutral metadata model and normalized JSON metadata parser, **not** a binary FMDL parser. The Body v11 binary parser used during the earlier audits remains a separate audit utility and has not been added to the Android app. No source FMDL/FTEX/SKL assets are bundled by this change.

No Filament material package, shader, texture binding, GLB assembly, player integration, APK, or .Xsave data was changed.

## Test status

Unit test source has been added, but tests have not been executed in this session. No Gradle build, CI run, or device test is claimed.

## Renderer integration notes

Filament material definitions declare required vertex attributes (including uv0 and uv1) and expose those channels separately to material shaders. Filament also defaults to flipping UV Y unless `flipUV` is disabled. These are renderer API facts, not PES shader semantics. The eventual asset importer must explicitly set the UV flip policy and require only attributes present on each mesh.

Reference: https://google.github.io/filament/Materials.html

## Next gate

Run the Android unit test suite/targeted `BodyMaterialAssetTest` in CI. Then define and test a versioned normalized metadata fixture generated from the audited Body v11 FMDL census. Only after fixture provenance and parser tests are verified should the neutral metadata model be connected to the asset loading pipeline.
