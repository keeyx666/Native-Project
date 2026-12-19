# Phase 193 — Body v11 Package Membership and Texture Inventory

## Direct inspection of supplied archive
Source: `New.Body.Global.Model.v11.zip`, entry `common_package.fpk.xml`.

The XML manifest contains exactly 72 `Entry` records:
- 64 FMDL entries;
- 7 SKL entries;
- 1 BIN entry (`info_name_font.bin));
- an empty `References` element.

The 64 FMDL package entries include common body parts, face/eye/mouth, hands, clothing layers, socks/tights, accessories, and two referee-scene components. The manifest lists only package members; it is not a per-material texture map.

## FTEX inventory in the archive
There are 17 FTEX files:
- accessory family: `accessory_bsm`, `accessory_nrm`, `accessory_srm`, `accessory_trm`;
- goalkeeper-long family: `grlong_bsm`, `grlong_nrm`, `grlong_srm`;
- thigh family: `thigh_1_bsm` through `thigh_6_bsm`, plus `thigh_nrm`, `thigh_srm`, `thigh_trm`;
- separate 2D asset: `d2_target_alp_nomip`.

## Important scope distinction
The archive contains 127 FMDL files in total, while the shared package manifest explicitly lists 64. The remaining FMDLs must not automatically be treated as members of this package. Their package ownership needs separate evidence.

The exact material-instance-to-FTEX matching report is still pending. The filename inventory above is not evidence that a similarly named texture belongs to a particular material slot.

## Safety/integration boundary
This phase is read-only. No model or texture was imported into the app, no player was assembled or assigned to Master League, no APK was built, and no `.Xsave` data was changed.
