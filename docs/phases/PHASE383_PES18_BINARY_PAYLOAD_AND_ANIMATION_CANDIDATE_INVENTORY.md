# PHASE383 — PES18 Binary Payload and Animation-Candidate Inventory

Date: 2026-12-25 (Asia/Jakarta)  
Repository: keeyx666/Native-Project  
Source audit branch: `KeeyX-PES-New` (selectively integrated into `KeeyX-Claude`)  
Base checkpoint before this phase: 4e790ded64d952721637046244ea25f3dffee1bd

## Purpose

Continue the open animation evidence gate from PHASE278/279 without inventing an animation format or promoting arbitrary .bin files. This phase adds a repeatable, read-only inventory for .bin entries in the pinned PES18 release CPKs dt32_x36.cpk through dt36_x36.cpk.

## Implementation

- tools/pes_model/pes18_animation_candidate_inventory.py reads the CPK header and directory with the existing sparse, bounds-checked CRI UTF reader.
- Every .bin TOC entry is recorded with path, entry ID, stored/extract sizes, relative offset, TOC CRC, and—when range validation succeeds—absolute CPK offset.
- Each CPK source is SHA-256 hashed. Processed entries also receive stored, post-CPK, and final decoded payload hashes.
- Only existing verified outer decoders are reused: raw/CRILAYLA CPK handling and WESYS zlib wrapper decoding. Arbitrary binary bodies are not guessed or unpacked.
- The report preserves the first 128 bytes, observed header tokens, and bounded ASCII/UTF-16LE string probes. A token/string match is discovery evidence only.
- Per-entry and cumulative byte limits are enforced. Oversized or over-budget entries remain in the report with TOC metadata and a bounded source-prefix sample instead of being silently dropped.
- If the CPK header enables file CRC, the stored entry is checked against its TOC CRC using the existing CRI FileSize-seeded algorithm before payload decoding; missing or mismatched CRC metadata is fail-closed. Unit tests cover both matching and mismatching CRCs.
- When a WESYS wrapper cannot be decoded as zlib, the report preserves its flags, declared sizes, zlib-header check, and inner-payload probe rather than treating the wrapper as a generic corrupt file.
- Duplicate paths, empty placeholders, malformed sizes, invalid ranges, and decode failures remain individually visible in status counts.

## Source pins

The workflow verifies exact size and SHA-256 before it inventories any source:

| CPK | Size (bytes) | SHA-256 |
|---|---:|---|
| dt32_x36.cpk | 267,567,962 | 4e073f19b0e4faaa34cb87f1dfe5f135b89ba122fb926b5f63383ba7c2f3897b |
| dt33_x36.cpk | 43,335,503 | 9d84d3424795a5326be1c34e275a1bef730aafec3800d3f6ae155a1c58e18032 |
| dt34_x36.cpk | 210,993,034 | bbddf961362c7984a7301b4baa58aa17eb80a719bfec3aeac057c974e58a80f4 |
| dt35_x36.cpk | 101,075,947 | 39facce84f3c92eb4e59d317291b47cc5843d0253d0829079bf8f9dd2304fd51 |
| dt36_x36.cpk | 1,720,875,070 | 182b30bb61f809f7ba70878afb45dbde122b8b177bf4d92b4ccee172bceac347 |

Release source: leeyx-body-v11.

## First complete inventory result

The first complete five-archive run (GitHub Actions run 51703167016, conclusion: success) processed all 1,884 TOC-listed .bin entries. The metadata artifact recorded these results:

| CPK | Directory entries | .bin entries | Stored bytes read | Result |
|---|---:|---:|---:|---|
| dt32_x36.cpk | 4,455 | 83 | 2,585,321 | 83 decoded for header inventory |
| dt33_x36.cpk | 549 | 3 | 41,489 | 2 decoded; 1 unresolved WESYS wrapper |
| dt34_x36.cpk | 6,892 | 1,795 | 202,799 | 1,795 decoded for header inventory |
| dt35_x36.cpk | 756 | 1 | 384 | 1 decoded for header inventory |
| dt36_x36.cpk | 1,674 | 2 | 799,500 | 2 decoded for header inventory |
| **Total** | **14,326** | **1,884** | **3,629,493** | **1,883 decoded; 1 unresolved wrapper** |

The observed path families are face/skull/montage data in dt32, boots/glove lists in dt33, team uniform data in dt34, badge data in dt35, and player/referee appearance tables in dt36. These are structural/path observations, not format-level animation conclusions.

The sole unresolved entry is dt33 common/character0/model/character/boots/BootsHighCut.bin (44 bytes). Its WESYS header declares 28 compressed bytes and 28 decoded bytes, but the inner payload does not begin with a valid zlib header. It remains unclassified; no raw-pass-through or semantic table parser is assumed. The later wrapper-probe refinement records these exact fields in the JSON report.

The five CPK headers did not expose a truthy EnableFileCrc flag, so the scan correctly reported CRC as disabled/not required for these inputs. The CRC match/mismatch behavior is unit-tested independently. Every source archive was SHA-256 verified against the pins above before scanning.

## CI and artifact

Workflow: .github/workflows/pes18-animation-candidate-inventory.yml  
Artifact: pes18-dt32-dt36-binary-payload-inventory

The workflow runs focused Python tests, downloads and verifies each pinned CPK, inventories every TOC-listed .bin candidate, uploads JSON metadata reports, and removes the downloaded CPKs from the runner.

## Evidence boundary

This phase does not claim that any .bin is an animation file. The report deliberately assigns every candidate unclassified_bin_payload and contains no is_animation=true promotion. No PES18 animation container, track table, keyframe stream, interpolation mode, bone-index namespace, or runtime transform convention is decoded here.

The next evidence step is to examine repeated header/layout groups from the CI reports, choose a structurally supported candidate, and design a format-specific parser with fixtures. Only a decoded clip mapped to the exact PES18 body.skl, followed by a posed skinning validation, can close the animated-deformation gate.

No player GLB, registry assignment, roster record, Android production asset, .Xsave, or renderer behavior is modified by this phase. The existing placeholder and fail-closed player registry remain in place.

## Integration note — KeeyX-Claude, 25 December 2026

This phase record is selectively mirrored from `KeeyX-PES-New`; its sources are the pinned direct PES18 Release CPK assets identified in the phase. The phase report and source-run artifact IDs are retained as provenance, not claimed as new target-branch results. Only the dedicated CI workflow runs on `KeeyX-Claude` can establish a fresh reproduction here. No source archive, extracted user game image, split archive, third-party patch, or unverified payload has been imported by this integration. The evidence remains diagnostic/read-only: it does not authorize production GLB/APK, player registry, roster, or career-save changes.
