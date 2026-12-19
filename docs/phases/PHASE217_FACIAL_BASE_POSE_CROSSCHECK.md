# PHASE217 — FACIAL BASE-POSE CROSSCHECK AND SAFE NEUTRAL PREVIEW STRATEGY

Date: 2026-12-19  
Branch: main  
Scope: read-only numerical comparison of the supplied Body v11 `facial.fmdl` and `face.skl`, informed by an independent PES 2021 face reverse-engineering report and the Fox model-conversion specification. No model or source asset is modified.

## Source files inspected locally

- `facial.fmdl`: 141,087 bytes; 33 embedded bones; 4 meshes.
- `face.skl`: 3,409 bytes; 49 records.
- The local parser read the FMDL embedded bone records and the SKL 3×4 row-major transforms directly from the supplied archive.

## Numerical result

For each matching `skf_*` bone, the test computed a head-relative position from the SKL record translations using the `sk_head` bind rotation:

`p_head_local = R_head^T · (p_bone_model - p_head_model)`

The rotation convention and head-relative interpretation are supported by the independent PES face reverse-engineering report. This comparison is a position cross-check, not a complete skinning transform.

- 28 of 33 FMDL embedded bones match the corresponding SKL head-relative position within 7e-6 model units.
- The clear matches include jaw, brows, glabella, eyelids, nose, nose wings, cheeks, orbicularis oculi, nasolabial folds, and upper lip.
- The following records do not directly match that simple head-relative comparison:
  - `skf_lip_b_l`
  - `skf_lip_b_r`
  - `skf_lip_b_c`
  - `skf_doublechin`
  - `skf_lip_volume`
- `skf_lip_volume` is parented to `skf_lip_t_c` in the FMDL hierarchy, so it must not be compared as though it were a root/head-relative record.
- The three lower-lip records and double-chin remain face-specific/base-pose offsets that are not explained by this simple comparison. Do not force them to the SKL positions.

## Independent PES face pipeline evidence

The independent PES face reverse-engineering report documents two distinct face paths:

1. **Real-face path:** uses per-player `face_high.fmdl`, `face.skl`, and `face_diff.bin`. The 33 offsets in `face_diff.bin` calibrate the generic face rig onto the scanned head. They are not supplied in this Body v11 common package.
2. **Edit/montage path:** uses common `facial.fmdl` plus montage shape/part data, a 30-bone skull lattice, face-bone anchor points, and a composited skin texture. The common facial FMDL has the same four mesh vertex counts (64/40/156/1,340).

This means the supplied common `facial.fmdl` is the generic/edit-face asset, not a player's scanned `face_high.fmdl`. It must not be treated as a complete real-player face by simply attaching the 49-joint reference GLB rig.

The external conversion specification also explicitly separates the SKL parent hierarchy from a render hierarchy. Preserve both as separate data.

## Safe first preview option

A **neutral static head preview** can be made without pretending to have the complete facial animation rig:
- retain source vertex positions and indices exactly;
- collapse facial influence weights to the head joint for a static preview only;
- keep neck/head attachment transforms explicit;
- retain source mesh/material/texture provenance;
- mark facial expression, blink, jaw and montage shape deformation as unsupported in this preview.

This is a deliberate static-preview fallback, not the final player face rig. It should be generated only after FTEX decoding and source mesh attribute parity are validated. Do not register it as an animated or identity-specific player model.

## Decision

**PASS:** direct source parsing and 28/33 facial-bone head-relative position checks within the measured tolerance.

**PARTIAL / BLOCKED:** five records require separate treatment; full real-face calibration is unavailable; generic edit-face montage assets and texture pipeline are not yet decoded; no vertex-to-export parity or GLB skinning test has been performed.

**No skinned GLB was generated.** No player registry entry, Android UI, APK, or `.Xsave` was changed.

## Evidence references

- Independent PES face reverse-engineering: `zocram4cc/GodotFootball`, `docs/re/pes-re-face.md` (PES 2021 face assembly; real-face vs montage path; `facial.fmdl` vertex space; head-relative `skf_*` positions; `face_diff.bin` calibration).
- Fox conversion specification: `the4chancup/unlimited-tool-works`, `docs/spec/model_conversion/gltf.md` (FMDL companion SKL transforms; separate SKL and render parent hierarchies; face-bone conversion caveats).
- Local Body v11 assets: supplied `facial.fmdl` and `face.skl`.
