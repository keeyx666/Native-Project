# PHASE356 — PES2018 Full Release CPK Coverage Correction

## Source of truth
Release: `leeyx-body-v11`  
Release page: https://github.com/keeyx666/Native-Project/releases/tag/leeyx-body-v11

The release manifest contains these PES2018 CPK assets:

| Asset | Size (bytes) | SHA-256 |
|---|---:|---|
| dt32_x36.cpk | 267567962 | 4e073f19b0e4faaa34cb87f1dfe5f135b89ba122fb926b5f63383ba7c2f3897b |
| dt33_x36.cpk | 43335503 | 9d84d3424795a5326be1c34e275a1bef730aafec3800d3f6ae155a1c58e18032 |
| dt34_x36.cpk | 210993034 | bbddf961362c7984a7301b4baa58aa17eb80a719bfec3aeac057c974e58a80f4 |
| dt35_x36.cpk | 101075947 | 39facce84f3c92eb4e59d317291b47cc5843d0253d0829079bf8f9dd2304fd51 |
| dt36_x36.cpk | 1720875070 | 182b30bb61f809f7ba70878afb45dbde122b8b177bf4d92b4ccee172bceac347 |
| dt40_all.cpk | 156810330 | d47885e08f2f356f3397722fa2804fb5694d93975369afc936ba63b5fed61f7b |
| dt41_eng_all.cpk | 564536076 | fb5acc5f17c96b8b23ce0215cbc1ecf62750c4ee7b0c95b1a4c74876aa7b44cb |
| dt42_x36.cpk | 68122 | caf501f13f72f86cec5be8a56abb70ad5912a5c287b156e8d2cb80bec86a2807 |
| dt43_bra_x36.cpk | 230174 | a69a372cd67a830bceb569f1b6c7e43ffc98fdec8846071c675ea06ad2e24121 |
| dt43_eng_x36.cpk | 264302 | bfdef6cb5b1bad2bfff78fe3fd348d92e0300daa839ba7da3495442078671629 |
| dt44_all.cpk | 881862840 | e4ef242f511dab103804ed4e2e62ff464840b8ba402a7e043e748568a6f5e87e |
| dt70_x36.cpk | 416431776 | 6bc70f45d0f3bad14b5b67c86eb5de917ccabbb7e95843944da0da4e62daa095 |
| dt90_x36.cpk | 1819080 | 2900002264f39493102116593be050b882a8099c588d661dee216963ab39b786 |

The release also contains optional/adjacent packages (Master League archives, pitch/scoreboard patches, soundtrack, and `MINI.PATCH.PES18.V1.zip`). The mini patch is an update package, not a substitute for the full CPK inventory.

## Coverage defect found and corrected
The previous `all` asset list omitted `dt41_bra_all.cpk`. This is intentional for KeeyX: the Brazilian CPK is excluded from the target scan. The workflow on this working branch therefore keeps `dt41_bra_all.cpk` out of both the full scan list and cleanup list.

- Branch: `phase355-native-3d-engine-baseline`
- Workflow commit: `a2baba426a19f49ee8f0a22b2052b1073dcc5d82`
- Scope: workflow-only correction; no source assets or Android app files modified.
- `small` mode remains the four-CPK quick scan (dt32–dt35).
- `all` mode and push-triggered full scan now include the 13 selected CPK files listed above (Brazil-specific `dt41_bra_all.cpk` is intentionally excluded).

## Known evidence boundary
Earlier PHASE279 extension inventory covered only dt32–dt35 and explicitly did not prove animation absence. It identified dt36 as unscanned for that inventory. Earlier PHASE250 validated the body skeleton structure (76 unique bones, valid acyclic parent graph), but explicitly did not approve production integration: transform semantics, inverse-bind matrices, matching mesh skin weights, player identity mapping, and runtime animation compatibility remain unverified.

## Next validation
1. Run the corrected full inventory against all 14 CPKs.
2. Confirm each downloaded archive against the release SHA-256 manifest before parsing.
3. Record dt36 and dt41_bra directory inventories, plus bounded nested-container and binary candidate reports.
4. Identify matching body mesh + skeleton + weights from one asset family.
5. Decode candidate animation payloads and validate pose deformation.
6. Only after those checks, generate and validate a GLB test asset; do not replace any Android production assets before approval.

## Status
Coverage scope correction committed to the working branch: Brazil CPK intentionally excluded. Full archive rescan and runtime animation validation are pending. This phase does not claim a working animated player or completed 3D match engine.
