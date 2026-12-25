# PHASE382 — PES18 player 100117 BootsList mapping, material and skin audit

Date: 2026-12-24
Source audit branch: `KeeyX-PES-New` (selectively integrated into `KeeyX-Claude`)

## Scope

Resolve the runtime boots model for player ID 100117 using the original PES18 `BootsList.bin`, then validate its model, source material, texture mip chains, and bone/weight correspondence against the original 76-bone `body.skl`.

## Source pins

- dt32_x36.cpk: 267,567,962 bytes; SHA-256 `4e073f19b0e4faaa34cb87f1dfe5f135b89ba122fb926b5f63383ba7c2f3897b`
- dt33_x36.cpk: 43,335,503 bytes; SHA-256 `9d84d3424795a5326be1c34e275a1bef730aafec3800d3f6ae155a1c58e18032`

`BootsList.bin` is a big-endian 8-byte row table: player ID (uint32), runtime boots model code (uint16), reserved field (uint16). It contains 13,269 strictly ascending unique player IDs; player 100117 resolves to model code 2011, hence `k2011/boots.model`. The EDIT save's `boots_id=4015` is tracked as a separate field and is not equated with the runtime model folder code.

## Three-weight MODEL support

The runtime `k2011/boots.model` contains two skinned geometries. Its main geometry stores three float weights per vertex (descriptor format 5) alongside a 4-byte bone-index record. In PES MODEL v19, the influence indices are right-aligned to the active weight count: format 4 (two floats) uses lanes 2–3; format 5 (three floats) uses lanes 1–3; format 6 (four floats) uses lanes 0–3. This phase adds format-5 decoding and unit tests. The unused leading lane in the three-weight form remains metadata and is not converted to an influence.

For the `k2011` primary geometry, the leading lane divides vertices into two exact halves by foot side (498 vertices each); the trailing three lanes are within the mesh's 8-bone local palette, and every three-weight row sums to approximately 1. This is a source-layout observation, not a fabricated influence.

## Materials and textures

The game material variants `Boots_Game_mat` and `Boots_Game_Alpha_mat` both use the Boots shader and reference `k2011_c.dds`, `k2011_n.dds`, `k2011_sr.dds`, and a shared Stain texture. The audit validates each complete DDS mip payload and preserves the source MTL sampler paths/sRGB flags. Filament shader equivalence remains a separate task; no PBR reinterpretation is performed.

The shared Stain source is stored under dt32 at `common/character1/model/character/boots/boots_stain_g.DDS`; the MTL points to a lower-case relative path. This path/case relationship is recorded for renderer asset resolution rather than silently rewritten.

## Rig and production boundary

The runtime boots model is audited against the original body.skl by exact bone names, active weighted influences, parent table, and inverse-matrix crosswalk. A complete player GLB is still blocked on a complete body mesh/torso, facial hierarchy and helper-bone mapping, original PES18 animation tracks, full combined deformation, Filament material equivalence, and Android portrait/landscape runtime tests.

No production GLB is created or approved. Player registry and roster are not modified.

## Integration note — KeeyX-Claude, 25 December 2026

This phase record is selectively mirrored from `KeeyX-PES-New`; its sources are the pinned direct PES18 Release CPK assets identified in the phase. The phase report and source-run artifact IDs are retained as provenance, not claimed as new target-branch results. Only the dedicated CI workflow runs on `KeeyX-Claude` can establish a fresh reproduction here. No source archive, extracted user game image, split archive, third-party patch, or unverified payload has been imported by this integration. The evidence remains diagnostic/read-only: it does not authorize production GLB/APK, player registry, roster, or career-save changes.
