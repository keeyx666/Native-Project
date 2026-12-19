# KeeyX Phase 181 — SKL to GLB Transform Convention Cross-Check

## Purpose

Continue the Body v11 conversion gate by checking whether the available 49-joint Messi reference GLB can establish the transform convention for the supplied `face.skl`.

## Inputs inspected

- Body Global Model v11 `face.skl`: 49 records, 56-byte records, decoded names and row-major 3×4 transform payloads.
- Uploaded `MessiPSG2021ALV.glb`: glTF 2.0, one skin, 49 joints, 49 inverse-bind matrices, and four animation clips.
- Prior Phase 174 face-bone translation comparison and Phase 177 converter-semantics findings.

## Findings

1. The reference GLB and `face.skl` have the same 49 unique joint names. Joint order differs, so any comparison must be name-keyed.
2. The parent relationships do not match: only 3 of 49 parent relationships match by name. The reference GLB hierarchy therefore cannot be copied as the FMDL/SKL hierarchy.
3. Sampled translation values for `sk_chest`, `sk_neck`, and `sk_head` agree closely between the SKL records and inverse-bind-derived GLB world translations (approximately 10⁻⁶ units in the earlier cross-check).
4. Rotation comparison remains unresolved. The SKL 3×3 rotation blocks are not directly equal to the corresponding inverse-bind-derived GLB world rotations. An axis remap used by an independent Blender converter is not, by itself, proof of the glTF bind-space convention.
5. The reference GLB is not proven to have been exported from this exact Body v11 FMDL/SKL pair. Its matching joint names are useful structural evidence, but do not establish identical bind pose, parent-local transforms, mesh-space basis, or inverse-bind construction.
6. glTF inverse-bind matrices describe the transform from mesh coordinates into joint bind space; they must not be treated as ordinary joint world transforms without applying the complete skinning relationship. A direct matrix equality test is insufficient to validate deformation.

## Decision

**Transform conversion remains blocked.** Do not transpose SKL matrices, apply an axis remap, or copy reference inverse-bind matrices as a guess.

The current evidence supports the SKL record layout and sampled translation correspondence, but does not yet establish a complete, correct transform pipeline for a skinned GLB.

## Required next evidence

- A known-good export of the exact same FMDL/SKL pair, or a trusted runtime/converter trace with the complete coordinate and bind-space convention.
- Name-keyed comparison of all 49 bind transforms, including rotations and hierarchy.
- A mathematically consistent construction of glTF joint-local transforms and inverse-bind matrices.
- Rest-pose vertex parity and articulated deformation tests using known animation data.

## Project impact

No GLB was generated. No model was assigned to Master League. No runtime asset, APK, or `.Xsave` was modified.
