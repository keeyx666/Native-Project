# PHASE332 — DT CPK FACE vs Body Global Hierarchy Crosswalk

Date: 2026-12-20  
Branch: `main`  
FACE source audit: [Run #69](https://github.com/keeyx666/Native-Project/actions/runs/50578993097)  
Body Global source: PES2018 CPK Inventory CI #44 artifact, decoded `common/character1/model/character/body/body.skl`  
FACE probe artifact: [Run #69 artifact](https://github.com/keeyx666/Native-Project/actions/runs/50578993097)

## Decision update

Per explicit project direction, Body Global `body.skl` is now permitted as a **limited hierarchy scaffold** for the FACE rig. It is not a replacement FACE skeleton. The comparison below is exact-name based and does not transfer body geometry, body vertex weights, or body transforms into FACE.

## Direct comparison

The decoded Body Global skeleton has 76 records with a 56-byte record layout: absolute name offset, signed parent index, and 12 big-endian float32 values.

The union of FACE bone names from the two strictly audited FACE v19 samples contains 40 unique names. Exact-name comparison gives:

- 9 / 40 FACE names match Body Global.
- 31 / 40 FACE names do not match.
- The 9 exact matches include `sk_chest`, `sk_neck`, `sk_head`, and six `dsk_*` neck/shoulder/clavicle support bones.
- None of the 31 facial `skf_*` deformation bones exist in this Body Global skeleton.

Exact matched Body Global records:

| Body SKL index | Parent index | Name |
|---:|---:|---|
| 3 | 0 | `sk_chest` |
| 6 | 3 | `sk_neck` |
| 11 | 6 | `sk_head` |
| 35 | -1 | `dsk_neckback` |
| 36 | -1 | `dsk_scm` |
| 37 | -1 | `dsk_collar_l` |
| 38 | -1 | `dsk_collar_r` |
| 39 | -1 | `dsk_clavicle_l` |
| 40 | -1 | `dsk_clavicle_r` |

## Permitted use

1. Reuse the exact Body Global parent chain for the shared `sk_chest -> sk_neck -> sk_head` joints, subject to a later coordinate/bind-space validation.
2. Preserve FACE's own 40-name section-5 table, per-mesh bone groups, vertex influence indices, weights, section-0 matrices, DIF, geometry, and textures unchanged.
3. Keep the six matching `dsk_*` support bones as candidates only; do not treat their Body Global root parent as a proven FACE render-parent relationship without FACE-specific confirmation.
4. Keep all 31 `skf_*` facial joints FACE-specific. Do not fabricate parent indices or attach them to `sk_head` merely because they are facial bones.
5. Map only exact names. Never map by approximate spelling, palette slot, matrix similarity, or body-bone order.

## Gate

This crosswalk enables a **hybrid hierarchy candidate**, not a finished FACE rig. The 31 facial joints still require an authoritative FACE-specific hierarchy source (for example a matching `face.skl`, `facebonepoint`/rig definition, or a separately validated FACE parent table). Matrix coordinate convention and bind-pose composition also remain open.

No source CPK, MODEL, SKL, DIF, mesh, or texture bytes were changed. No GLB was exported. Body Global is used only as the user-authorized limited hierarchy scaffold; FACE-specific skin data remains authoritative.
