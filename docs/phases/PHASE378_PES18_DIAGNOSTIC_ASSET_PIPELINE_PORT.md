# Phase 378 — PES18 Diagnostic Asset Pipeline Port to KeeyX-Claude

Date: 2026-12-24 (Asia/Jakarta)  
Repository: `keeyx666/Native-Project`  
Working branch: `KeeyX-Claude`  
Base HEAD: `33f3d5f049d57e21d2a2154201d2386708021ebb`  
Source implementation branch: `KeeyX-PES-New` at `dec077937f1d59703f1d9f2974b9e89c4928c740`

## Scope

Selectively port the PES18 CPK inventory recovery, bounded model census, and rest-pose diagnostic GLB exporter into `KeeyX-Claude`. This is a toolchain and evidence integration, not a wholesale branch merge and not a production player-model release.

The source branch's existing X360 database extraction and PESDB verification notes are retained as historical phase records. Their branch labels and historical commit references are not rewritten.

## Integrated components

- CPK sparse UTF inventory recovery for the observed `CpkTocInfoEx` descriptor layout, with narrow layout checks and retained original evidence.
- Bounded CRILAYLA and WESYS decode path plus exact CPK entry-range checks.
- Structural MODEL/SKL census and FMDL companion-asset inspection.
- Diagnostic playersuit GLB exporter with source CPK SHA-256, glTF 2.0 JSON/BIN chunk validation, affine transform helpers, and CPU rest-pose preservation check.
- Focused regression tests for CPK layout recovery, CRILAYLA, X360 extraction, model census, PESDB extraction helpers, and GLB container/matrix behavior.
- Branch-scoped GitHub Actions workflows for parser regression and the dt32/dt34 model census.

## Source-branch validation evidence

The exact source implementation at `KeeyX-PES-New` was exercised by:

- Model census workflow run [51614728654](https://github.com/keeyx666/Native-Project/actions/runs/51614728654): SUCCESS; uploaded artifact `pes18-core-cpk-census-and-playersuit-glb-diagnostic` (artifact ID `17780297083`).
- Native unit workflow run [51614728846](https://github.com/keeyx666/Native-Project/actions/runs/51614728846): SUCCESS.

The source workflow verified:

- `dt32_x36.cpk`: 267,567,962 bytes; SHA-256 `4e073f19b0e4faaa34cb87f1dfe5f135b89ba122fb926b5f63383ba7c2f3897b`.
- `dt34_x36.cpk`: 210,993,034 bytes; SHA-256 `bbddf961362c7984a7301b4baa58aa17eb80a719bfec3aeac057c974e58a80f4`.
- dt32 census: 1,855 candidates; 1,694 structurally validated MODEL v19 payloads; 160 signature-bearing but structurally rejected payloads; one canonical body.skl; zero FMDL descriptor inventories passed; 774 torso candidates.
- dt34 census: zero MODEL/SKL candidates under the current selectors.
- Diagnostic GLB: 10,848 triangles, 51 joints, CPU rest-pose maximum absolute vertex error `4.440892098500626e-16`, SHA-256 `ad25ea259e17a3fe9ded42cea6b96f5fbce3dfe938cad71cc08e187cd124c82b`.

## Validation boundary

The GLB is explicitly `diagnostic_only_not_production`. The torso candidate count is not a count of complete player models. The export does not include or validate PES18 animation clips, player identity assignment, hair/face/boots assembly, the original PES shader/material conversion, the Android runtime renderer, or physical-device rendering.

This census does not independently validate CPK TOC CRC. The workflow pins and verifies the full source CPK SHA-256 before parsing, but that is not a substitute for TOC CRC evidence.

The PES18 X360 DT10 database remains a separate source gate. No standalone, provenance-verified `dt10_x36.cpk` is established by these dt32/dt34 assets. Do not infer player/team tables from the census or from PESDB card IDs.

## Target-branch CI

The workflows in this commit are configured to run on `KeeyX-Claude`. Their target-branch results must be recorded from the resulting Actions runs; source-branch success above is not represented as target-branch validation.

## Branch safety

This integration is based on the then-current `KeeyX-Claude` HEAD and uses a compare-and-swap branch update. It does not update `main` or `KeeyX-Update`.
