# PHASE380 — PES18 dt33/dt35 model-family expansion

Date: 2026-12-24
Branch: \`KeeyX-PES-New\`
Source release: \`leeyx-body-v11\`

## Objective

Expand the pinned core census from dt32/dt34 to include dt33 and dt35. This is a discovery and structural-validation phase to find additional PES18 face/head/body/boot model families and identify bounded binary candidates that may carry animation-related data.

## Pinned sources

| CPK | Size | SHA-256 |
|---|---:|---|
| dt33_x36.cpk | 43,335,503 | \`9d84d3424795a5326be1c34e275a1bef730aafec3800d3f6ae155a1c58e18032\` |
| dt35_x36.cpk | 101,075,947 | \`39facce84f3c92eb4e59d317291b47cc5843d0253d0829079bf8f9dd2304fd51\` |

The workflow verifies exact Release size and SHA-256 before inventory or model reads. It keeps the existing dt32/dt34 sources and the separately gated Basic_CNSR converter unchanged. All four inventories and model census JSON reports are included in the run artifact. For dt33, the workflow also extracts every entry under the boots source directory, including BootsList.bin, BootsHighCut.bin, render/edit MODELs, MTLs, and associated DDS files. Raw hashes and source paths are recorded for a follow-up boots_id mapping audit.

## Evidence boundary

The census validates container metadata, bounded WESYS/CPK payloads, MODEL v19 structure, geometry, mesh groups, bone names, and active skin weights where the current parser supports them. A structural MODEL candidate is not automatically a player body, head, footwear, or animation source. Candidate promotion requires source-path identity, geometry/weight evidence, and a compatible PES18 rig.

No production GLB, registry, roster, or Android asset is changed. The extraction does not assume that the X360 EDIT boots_id numerically equals a k#### source-folder code; that join requires separate table evidence. This phase does not claim that dt33/dt35 contains the missing complete torso or a decoded animation clip; those conclusions depend on the run artifact.

## Integration note — KeeyX-Claude, 25 December 2026

This phase record is selectively mirrored from `KeeyX-PES-New`; its sources are the pinned direct PES18 Release CPK assets identified in the phase. The phase report and source-run artifact IDs are retained as provenance, not claimed as new target-branch results. Only the dedicated CI workflow runs on `KeeyX-Claude` can establish a fresh reproduction here. No source archive, extracted user game image, split archive, third-party patch, or unverified payload has been imported by this integration. The evidence remains diagnostic/read-only: it does not authorize production GLB/APK, player registry, roster, or career-save changes.
