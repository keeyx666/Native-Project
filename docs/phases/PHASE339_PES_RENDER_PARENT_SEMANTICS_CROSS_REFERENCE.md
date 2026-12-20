# PHASE339 — PES Render-Parent Semantics Cross-Reference

Date: 2026-12-20  
Repository: `keeyx666/Native-Project`  
Base: `main` at `cd139d27d02c5bc7ac2686fee11d16ca88b7a00c`  
Source package under investigation: `New.Body.Global.Model.v11.zip`  
Target sample remains: `common/arm.fmdl` + `common/body.skl`

## Objective

Advance the PHASE338 evidence gap by checking established PES FMDL tooling for the distinction between animation/skeleton parentage and the hierarchy used to draw bones. This phase records external format evidence without importing a hierarchy table into the PES16 Body v11 conversion.

## External reference inspected

Repository: `the4chancup/pes-fmdl-blender`  
Repository description: Blender plugin for FMDL files used by **Pro Evolution Soccer 2018 and later**.  
Inspected source files:

- `pes-fmdl/PesSkeletonData.py`
- `pes-fmdl/IO.py`

The reference's `Bone` record explicitly stores both `sklParent` and `renderParent`. In `IO.py`, the import-side armature builder selects `renderParent` when constructing the displayed Blender bone hierarchy, walking upward through render parents when a parent is absent from the imported subset. The export-side bone ordering instead selects `sklParent` for the FMDL bone parent relation.

This is direct evidence that, in this PES2018+-targeted toolchain, the skeleton parent relation and the display/render hierarchy are distinct data concepts and are used for different operations.

## What this establishes

1. A single parent-index array must not automatically be assumed to represent every hierarchy needed by a converter.
2. A render-parent mapping can be separately authored as reference metadata, rather than being derivable by blindly copying the SKL parent indices.
3. FMDL bone parentage and the editor/render hierarchy may serve different purposes.
4. PHASE187's warning against directly copying either FMDL-local parent indices or full SKL parent indices into the final glTF render tree remains justified.

## What this does NOT establish

- The external repository explicitly targets PES2018 and later; it is not proof of the exact PES16 runtime hierarchy used by the Body v11 archive.
- Its `PesSkeletonData.py` mapping is not verified as matching the exact `common/body.skl` in `New.Body.Global.Model.v11.zip`.
- The external tool's synthetic bone endpoints and coordinate conversion are not a validated source of Body v11 transforms.
- This does not resolve the PES16 matrix storage convention, multiplication order, coordinate basis, mesh-space origin, inverse-bind construction, or ARM-to-shoulder attachment.
- It does not validate the previous local GLB candidate. That candidate remains `DIAGNOSTIC_ONLY_NOT_RELEASE_APPROVED`.

## Conversion decision

**Do not copy the PES2018+ render-parent table into the Body v11 PES16 GLB. Do not promote or ship the diagnostic candidate.**

The only safe use of this reference is as a semantic cross-check: the converter must keep animation/SKL parentage and display/render parentage as separate concepts until exact PES16 evidence identifies both.

## Required next evidence

1. Locate an exact-version PES16 source pair or runtime-derived trace that ties the target Body v11 `body.skl` and `arm.fmdl` to their attachment/render hierarchy.
2. Establish the source-to-render coordinate basis and matrix convention independently from the inverse-bind output.
3. Confirm the ARM root/shoulder attachment using source hierarchy data or a trusted PES16 runtime/model export.
4. Validate rest-pose vertex positions against an independent reference, then validate at least one known articulated pose.
5. Only after those checks pass, generate a release-candidate GLB and compare geometry, influences, normals, UVs, and indices against the source archive.

## Project impact

- No source archive bytes or original FMDL/SKL/FTEX files changed.
- No GLB was generated or promoted in this phase.
- No Android runtime, player assignment, Master League data, or `.Xsave` changed.
- No guessed parent map or matrix convention was introduced.
- This phase adds a version-scoped external evidence note and preserves the fail-closed export gate.

## References

- `the4chancup/pes-fmdl-blender` repository: https://github.com/the4chancup/pes-fmdl-blender
- `PesSkeletonData.py`: https://github.com/the4chancup/pes-fmdl-blender/blob/master/pes-fmdl/PesSkeletonData.py
- `IO.py`: https://github.com/the4chancup/pes-fmdl-blender/blob/master/pes-fmdl/IO.py
- FMDL section/vertex-format reference implementation: https://github.com/pes-modding/fmdl-tools/blob/master/fmdl_skel.py


## PHASE340 correction and stronger version-scoped evidence

PHASE339's earlier references to a PES16 target are superseded for the selected `body.skl`: PHASE340 verifies an exact byte-for-byte match to the PES21 reference skeleton (175 bones, 12,560 bytes; identical Git blob SHA-1 `2d3a89a8e0122e853f14dee7b3ea07b8bd066546`). The archive's `Assets/pes16` directory name is not a reliable version marker for this member.

A second reference, `the4chancup/unlimited-tool-works`, documents two distinct relationships: the SKL file's own parent index and a separately transcribed render-parent table. That table is names-only, hand-maintained, and explicitly not stored in the game files. It is useful as a PES community-tool candidate, not a direct runtime trace for this exact Body v11 package. Missing entries are render roots in that implementation; they must not be silently replaced by SKL-parent fallbacks. PHASE340 records the impact on the old diagnostic candidate.
