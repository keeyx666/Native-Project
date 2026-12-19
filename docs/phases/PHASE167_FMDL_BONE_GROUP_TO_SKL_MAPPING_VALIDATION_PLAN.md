# KeeyX Phase 167 — FMDL Bone-Group to SKL Mapping Validation Plan

## Independent format findings applied

The inspected PES conversion reference clarifies three distinct index spaces that must not be conflated:

1. FMDL embedded bone table: named bones and FMDL hierarchy/position fields.
2. FMDL mesh bone group: a per-mesh list of indices into the embedded FMDL bone table.
3. Per-vertex skin indices: local indices into that mesh's bone group, not global skeleton indices.

Therefore the resolution chain for each active vertex influence is:

`vertex local slot -> mesh bone group entry -> FMDL embedded bone index -> bone name`

The companion SKL is a separate source of full 3×4 bind transforms. Its records must be associated by validated bone identity/name, not by assuming that a vertex's local index is a SKL record index.

The independent IR specification explicitly describes `Mesh::bone_group` as indices into the model's bone list and vertex bone indices as indices into that mesh bone group. It also documents the companion SKL as the source of FMDL bind rotation matrices. The glTF conversion plan says SKL model-space matrices must be converted to parent-local glTF node transforms, and inverse-bind matrices must be constructed consistently; directly expanding 3×4 matrices is insufficient because it can apply parent transforms twice.

References:
- https://github.com/the4chancup/unlimited-tool-works/blob/main/docs/spec/model_conversion/ir.md
- https://github.com/the4chancup/unlimited-tool-works/blob/main/docs/plans/model_conversion/gltf.md
- https://github.com/the4chancup/unlimited-tool-works/blob/main/docs/spec/model_conversion/conversion.md

## KeeyX parser capability already present

`tools/pes_model/fmdl_skin_material_preflight.py` currently:
- Reads the FMDL embedded bone table and names.
- Reads per-mesh bone group entries.
- Reads the vertex skin index and weight channels.
- Checks active local vertex indices stay within their mesh bone group.
- Resolves those local indices sufficiently to validate references, but does not emit a complete per-influence name mapping or compare it to a paired SKL.

Phase 147's 126-FMDL audit reported 178/178 mesh records valid and all 178 skinned meshes' active local bone indices in range. That proves the internal FMDL references are structurally valid; it does not prove external SKL pairing or glTF joint mapping.

## Required validation before any skinned GLB

For each selected FMDL/SKL pair:
1. Confirm pairing by the documented source path/stem and asset role.
2. Build the FMDL embedded-bone index → bone-name table.
3. Resolve every active influence through mesh-local bone-group indices to its FMDL bone name.
4. Confirm every used bone name has an unambiguous matching SKL record; report missing, duplicate, and unused names separately.
5. Compare FMDL hierarchy/position metadata with the SKL's independent parent and model-space bind transform without assuming the parent fields are the same hierarchy.
6. Build glTF nodes using the intended render hierarchy and convert model-space transforms to parent-local transforms.
7. Generate inverse-bind matrices from the validated global bind transforms and test skinning at rest and in nontrivial articulated poses.
8. Verify texture/material bindings separately; a valid skin alone is not a complete player model.

## Scope and safety gate

No mapping result is claimed in this phase because a complete paired FMDL-to-SKL report has not yet been generated from the archive. The supplied reference GLB is a structural benchmark only; its skeleton matrices and hierarchy must not be copied into the KeeyX assets.

No GLB was emitted, no Master League player was assigned a converted asset, and no APK or `.Xsave` data was modified.
