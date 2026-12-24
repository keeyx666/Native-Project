# PHASE377 — KeeyX PES New Asset Integration Checkpoint

Date: 2026-12-24 (Asia/Jakarta)  
Repository: `keeyx666/Native-Project`  
Working branch: `KeeyX-PES-New`  
Base point: `8f4e90b742c65a9031b31e7accd28b96a6c1389a` from `KeeyX-Update`

## Scope and branch safety

This checkpoint records the selective PES asset work on `KeeyX-PES-New`. The `main` branch was not changed. PES-specific parser regression, Native unit tests, and X360 extraction workflows were enabled for this branch. Existing work from other branches was inspected before copying only the relevant parser fixes; no broad merge of UI/music or unrelated branches was made.

## Changes carried into this branch

- CPK candidate selection is fail-closed: only the spec-defined `ContentOffset + FileOffset` candidate can be selected; short reads, CRILAYLA decode failures, and WESYS decode failures cannot be promoted.
- If the CPK declares file CRC enabled, the stored packed payload must pass the CRI CRC seeded by its stored `FileSize` before it can be written as `extracted_validated`.
- The extraction report preserves both zero-seed and FileSize-seeded CRI CRC diagnostics, the TOC CRC, and the exact offset basis.
- PES18 player/team duplicate IDs are reported with duplicate counts and record samples. Records are retained; the parser does not silently deduplicate them.
- PES18 names are decoded as null-terminated fields, without retaining trailing NUL padding.
- CI workflows for Native tests, PES18 parser regression, and X360 extraction are enabled on this branch.

## Database evidence

The latest completed upstream extraction validation at the time of this checkpoint was `PES18 X360 Database Payload Extraction #12` on `KeeyX-Update` (commit `db4587ad28b5`). It verified the seven split RAR volumes, the reassembled archive, and the STFS package before extracting database entries.

Results:
- 136 database BIN candidates were inventoried; 44 entries were extracted and validated, 92 were empty placeholders, and no candidate was rejected in that run.
- `Player.Bin`: 18,561 records, 18,344 unique IDs, 217 duplicate records; SHA-256 `530937ddb63b3615c51103a8c2531cdbe5701f2ce4350619e41e21319fbfd2e4`.
- `PlayerAssignment.bin`: 15,262 records; SHA-256 `9e067278c7c416bf15582a8933a3738b0216ddb86004e2a576ddc9c204cb248d`.
- `Team.bin`: 567 records, 567 unique IDs; SHA-256 `b30a08fea25a00946a405dc126b15573447fe50eb9d37c348d110b6438aba809`.
- All three core tables reported `toc_crc_match: true` and passed schema validation.

This upstream run proves the current source archive can yield valid PES18 X360 database tables. It does not by itself prove the stricter branch-specific CRC gate; the fresh extraction run on `KeeyX-PES-New` must complete before this branch is treated as the validated extraction source.

Do not conflate these X360 game IDs with PESDB/eFootball provider card IDs. Provider mappings require their own explicit identity evidence and must not be inferred from names, record order, or numeric proximity.

## 3D player asset boundary

The current package contains a validated library of 13 static FMDL-derived GLB components. Its reference assembly contains 21 geometries, 16,640 vertices, and 29,220 triangles, but is explicitly marked `static_multi_component_reference_assembly_only`.

The player registry remains fail-closed:
- Individual production player GLBs: not yet verified.
- Static component assembly: reference only, not a complete player.
- No verified complete torso/core, boots/feet, full skeleton hierarchy, inverse binds, complete skin weights, original material/texture bindings, and real PES18 animated pose have passed the production gate.

The related `feature/body-v11-native-integration`, `phase335`, `phase338`, `phase349`, and `integration/phase350` branches were cross-checked. They contain the same static component/reference work and rig research, not a production-ready PES18 player. Body Global v11/PES21-PES16 reference experiments remain research-only and are not relabelled as PES18 assets.

## CI checkpoint on KeeyX-PES-New

- PES18 Parser Regression #73: success on commit `043847a49065c6a038a540065edeec5b56acb82e`.
- Native unit tests #2668: success on commit `043847a49065c6a038a540065edeec5b56acb82e`, including JVM tests, PESDB Data Pack tooling tests, debug APK compilation, backend tests, and All Rank contract tests.
- Fresh X360 extraction run #13: started from this branch after the strict CRC, duplicate-ID, and null-terminated-name fixes; final result must be checked in its Actions run before calling the branch extraction gate complete.

## Remaining production gates

1. Confirm the branch-specific X360 extraction run completes with all three core tables passing the strict stored-payload CRC and schema checks.
2. Keep X360 database IDs separate from the PESDB provider crosswalk; curate any identity mapping only from verifiable evidence.
3. Obtain/locate a complete PES18-compatible player body/torso, matching rig, skin weights, inverse binds, materials/textures, and real pose/animation evidence.
4. Export and validate one complete player GLB, then test rendering and deformation in Filament on a physical Android device before registering identities or scaling to the roster.

Until those gates pass, the existing silhouette/placeholder behavior remains the safe fallback. No fabricated player identity or incomplete 3D component assembly should be assigned to a production roster.
