# PHASE410 — PES18 Player Appearance 100117 FRIG-parented diagnostic candidate

## Status

A second, diagnostic-only BODY/FACE/HAIR GLB was generated from the verified player 100117 source pack. This candidate adds the audited FRIG unit-parent edges to the FACE joints while preserving their original world-space rest transforms. It is not a production rig and does not enable animation or player-registry assignment.

Output:
- `app/src/main/assets/asset-packs/pes18-player100117/models/player100117-face-frig-parent-diagnostic.glb`
- `app/src/main/assets/asset-packs/pes18-player100117/reports/player100117-face-frig-parent-diagnostic.json`

Candidate SHA-256: `0510aef8a93695964016827990ab3ff1c96cd48d44eebd0e235d1a7f0057cedd`  
Size: 791,572 bytes.  
Container: valid GLB 2.0; 99 nodes, 8 meshes, 3 separate BODY/FACE/HAIR skin palettes; joint counts 51/38/6.

## Source-backed hierarchy mapping

The input parent map is the committed audited file `pes18-x360-face-animation-frig-units.csv` (SHA-256 `d3e68af56864e4a976691fa628d9b939d7adb1f6a8b0798493f2afea303847c3`). The table contains 32 units.

- FRIG `skf_head` is treated as an alias of the existing BODY `sk_head` anchor. It is not duplicated.
- 29 FACE parent edges were mapped to nodes present in the 100117 face palette. `skf_jaw` is parented to `sk_head`; the lower-lip group follows `skf_jaw`; the other mapped facial units follow the declared FRIG parent.
- `NMdriverB` is listed in FRIG but is absent from the 100117 FACE palette. It remains unresolved; no replacement bone was invented.
- The extra FACE palette helpers `skf_lip_volume` and `skf_doublechin` do not appear in this FRIG table and remain as diagnostic source nodes without guessed parent edges.

For every moved FACE joint, the candidate computes a new local matrix from the inverse parent world matrix and the original source world matrix. The maximum world-rest matrix difference before and after reparenting is `2.220446049250313e-16`, below the `5e-5` tolerance.

## HAIR joint sharing

All six HAIR palette joints matched existing BODY/FACE world bind matrices and were remapped to those shared nodes:
- `sk_chest`
- `sk_neck`
- `sk_head`
- `dsk_neckback`
- `dsk_scm`
- `skf_jaw`

The maximum recorded difference is `5.961560753039996e-8`, below the `1e-4` reuse tolerance. The six duplicate HAIR joint nodes were removed from the active scene graph; the source skin palette and weights remain intact. The four-vertex HAIR source mesh that has bone IDs but no weight stream remains static and unskinned.

## Regression and workflow

- The focused FRIG-candidate tests cover parent-edge creation, transform preservation, HAIR node sharing, and invalid parent-unit rejection.
- Native workflow run #3698 passed, including the PES18 asset exporter and FRIG-candidate regressions.
- PES18 asset export workflow run #10 passed: pinned DT32, DT33 and DT36 source CPK checksums, all exporters, merged assembly, candidate output, manifest generation, ZIP creation and branch commit.
- APK compile/upload steps remain skipped on `KeeyX-Final`.

## Production gates remain closed

The FRIG graph is evidence for a candidate facial hierarchy, not independent proof that the retail renderer uses the same parent semantics. The candidate does not prove runtime skinning, live HAIR attachment, quaternion/vector transform convention, GANI playback, interpolation/timebase, material/shader parity, Filament rendering, identity-specific BODY geometry, or production assignment.

All production gates remain false. The original diagnostic assembly is preserved alongside this candidate. No UI, layout, drawable, navigation, roster, save data, `main`, or other branch was changed.
