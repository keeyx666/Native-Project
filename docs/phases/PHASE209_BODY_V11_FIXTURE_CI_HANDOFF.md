# PHASE209 — BODY V11 MATERIAL FIXTURE AND CI VALIDATION HANDOFF

Date: 2026-12-19
Branch: main

## Changes

- Added `app/src/test/resources/body-v11/material-fixture.json`.
- Fixture is explicitly marked as a representative normalized sample, not a complete export of all 78 material instances.
- Provenance points to Phases 202, 205, and 206.
- Includes:
  - Skin_Occ arm material with Base_Tex_SRGB unresolved;
  - face Skin_Montage material with UV0 + UV1;
  - uniform material with UV0 + UV1 and an unresolved Base role.
- Updated `BodyMaterialAssetTest` to load the fixture from the test classpath and validate schema version, record count, Skin_Occ unresolved Base, and UV channel separation.

## Commits

- Fixture: `27f2fb1037fb2fcf8b91886510920a33cddf29e4`
- Fixture test: `8887417935534fc38660b23f0ee5f8fcced77e4e`

## CI status

The repository's `Native unit tests` workflow automatically started from the latest main push:
- Run: 124
- Run ID: 50439111078
- Commit: `8887417935534fc38660b23f0ee5f8fcced77e4e`
- Status at inspection: queued
- Result: not yet available

Do not interpret the queued run as a pass. No local Gradle build or Android device test is claimed.

## Filament constraints confirmed

The official Filament Materials Guide documents that:
- material definitions declare required vertex attributes such as uv0 and uv1;
- uv0 and uv1 are exposed as distinct vertex inputs;
- UV Y is flipped by default unless `flipUV` is disabled.

This confirms the renderer contract requirements but does not determine any PES Body v11 sampler-to-UV mapping. Reference: https://google.github.io/filament/Materials.html

## Gate

Wait for Run 124 to complete and inspect the test job result. If it fails, fix the actual failure and rerun. If it passes, the next implementation step is a versioned fixture loader in the asset pipeline; do not yet implement PES shader equations or guess unresolved runtime texture bindings.
