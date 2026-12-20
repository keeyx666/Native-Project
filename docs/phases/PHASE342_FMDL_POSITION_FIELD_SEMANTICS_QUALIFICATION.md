# PHASE342 — FMDL Position-Field Semantics and Crosswalk Qualification

Date: 2026-12-20  
Repository: `keeyx666/Native-Project`  
Base: `main` at `1be39dad044b89143d32e220862285d0e5faa0b3`  
Scope: `common/arm.fmdl` fields compared with the exact PES21 `common/body.skl`

## Objective

Check whether the FMDL bone fields named `localPosition` and `globalPosition` can safely be interpreted as local/global bind translations. Correct PHASE341 if the source semantics do not support that interpretation.

## External FMDL implementation evidence

The inspected `the4chancup/pes-fmdl-blender` source has an explicit comment in `pes-fmdl/FmdlFile.py` on its FMDL `Bone` type:

- The two field names are described as misleading.
- Their exact semantics are said to vary across different games using FMDL and even across different bones in one model.

The same implementation uses the values in different ways:

1. In `pes-fmdl/IO.py`, a bone present in its known `PesSkeletonData` uses the external table's start/end display positions. For a bone absent from that table, the importer instead treats `bone.localPosition` as the displayed head and `bone.globalPosition` as the displayed tail.
2. In `pes-fmdl/FmdlMeshSplitting.py`, `bone.globalPosition` is used as a reference point for orienting the split direction relative to the mesh's vertex cloud.

These operations show that the field names must not be assumed to have one universal transform meaning.

## Effect on PHASE341

PHASE341's numeric result remains valid as a comparison of stored values:

- 20/20 FMDL bone names resolve in the exact PES21 body skeleton.
- 18/20 raw FMDL `globalPosition.xyz` values are within (10^{-6}) source units of the corresponding SKL 3×4 matrix translation.
- `dsk_elbow_l` and `dsk_elbow_r` differ by approximately 0.0289 source units.

However, those numbers do **not** establish that FMDL `globalPosition` is a bind-pose translation for this file. The 18 near-matches may reflect shared display/position data, a version-specific convention, or another relationship; the inspected implementation explicitly warns against assuming one meaning.

The statement in PHASE341 that the comparison supports a shared model-space position basis is superseded. The comparison is retained as a correspondence signal only.

## What remains independently proven

- PHASE340's exact byte-for-byte identity between the archive's `body.skl` and the extracted PES21 reference is unaffected.
- The PES21 SKL record layout is documented as a row-major 3×4 bind transform.
- All 20 FMDL bone names resolve against the 175-bone PES21 SKL.
- FMDL subset parent indices and SKL parent indices remain distinct index spaces.
- The previous GLB remains diagnostic-only and is not release-approved.

## What is not proven

- That FMDL `globalPosition` is the corresponding SKL bind translation for all bones.
- That the 18 near-equal values prove the same transform basis or matrix convention.
- That FMDL `localPosition` and `globalPosition` define a complete skeletal rest transform.
- The exact render-parent table and four skin-helper parent relationships for this Body v11 PES21 package.
- The final GLB inverse-bind matrix composition or known-pose deformation.

## Next gate

1. Inspect the newer version-aware FMDL parser/converter implementation for how it treats the FMDL bone fields when a companion SKL exists.
2. Determine whether the ARM mesh's source vertices are already in the shared body model space or require a mesh/node transform.
3. Resolve the two elbow-helper discrepancies from version-specific semantics rather than editing the numbers.
4. Validate against an independently verified PES21 runtime/model rest pose and an articulated pose.
5. Keep the GLB release gate closed until those independent checks pass.

## Project impact

- No source ZIP, FMDL, SKL, FTEX, CPK, or FPK bytes changed.
- No GLB generated or promoted.
- No Android runtime, player assignment, Master League data, or `.Xsave` changed.
- PHASE341 receives a semantics correction; its raw numerical measurements remain available but are not treated as proof of transform equivalence.

## References

- FMDL Bone field semantics: https://github.com/the4chancup/pes-fmdl-blender/blob/master/pes-fmdl/FmdlFile.py
- FMDL Blender import handling: https://github.com/the4chancup/pes-fmdl-blender/blob/master/pes-fmdl/IO.py
- FMDL mesh-splitting use of `globalPosition`: https://github.com/the4chancup/pes-fmdl-blender/blob/master/pes-fmdl/FmdlMeshSplitting.py
- Exact PES21 SKL identity: PHASE340.
- Raw-value crosswalk: PHASE341.


## PHASE343 refinement — modern FMDL codec semantics and PES21 template path

A newer version-aware converter provides more specific field definitions than the older Blender plugin warning:

- Its FMDL codec defines `local_position` as position relative to the parent bone and `world_position` as position in model space.
- Its FMDL-to-IR path keeps those position fields separate from the bind matrix.
- The bind matrix is read from a same-basename companion `.skl` by bone name, or otherwise from the PES21 template skeleton tables.
- The converter's template lookup is explicitly `skeletons(PesVersion::Pes21)`, body first, then face and hands.
- It treats the FMDL's parent as authoritative when a companion SKL parent disagrees.

The Body v11 archive has no `arm.skl`; the ARM FMDL's section-1 bone-matrix block (block 1) is present but empty (0 bytes). Its 20 bone names all resolve in the exact PES21 body skeleton. Under this converter's documented path, the ARM bind matrices therefore come from the PES21 template by bone name, not from the FMDL position fields.

This narrows the intended bind-source strategy, but does not complete GLB export: the render-parent table is still hand-transcribed rather than game-file/runtime-authored, and the source-to-glTF coordinate/matrix composition still needs independent validation.
