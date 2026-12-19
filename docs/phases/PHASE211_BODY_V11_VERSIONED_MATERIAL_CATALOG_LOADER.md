# PHASE211 — VERSIONED BODY V11 MATERIAL CATALOG LOADER

Date: 2026-12-19
Branch: main
Status: metadata loader and JVM unit-test coverage added; CI validation pending.

## Changes

- Added `BodyMaterialCatalog`, a versioned loader for normalized material metadata.
- Supports schema version 1 only and rejects unknown versions.
- Requires a non-empty materials array and object records.
- Parses each record through `BodyMaterialAsset`, preserving the existing strict UV and role validation.
- Rejects duplicate material asset IDs.
- Exposes an immutable, insertion-ordered lookup map keyed by asset ID.
- Extended unit tests for unsupported versions, duplicate IDs, lookup behavior, immutable catalog data, and loading the representative Body v11 fixture.

## Boundaries

This loader does not decode binary FMDL or FTEX, open texture files, infer texture semantics, map samplers to UV channels, implement PES shader equations, or instantiate Filament materials. It only loads the normalized metadata fixture/contract.

The fixture remains a representative three-record sample, not a complete export of all 78 audited material instances. Dummy texture names remain source references, not verified final visual assets. Unresolved roles remain unresolved.

## Validation

- Source changes committed to `main`.
- GitHub Actions unit-test workflow must complete before claiming tests pass.
- No release APK build, device render test, visual parity, or performance result is claimed.

## Next gate

Run CI. If green, add an asset-source abstraction for reading the versioned JSON from Android assets without coupling it to the renderer. Keep Filament material creation blocked until shader semantics, texture resolution, and sampler-to-UV mapping are independently evidenced.
