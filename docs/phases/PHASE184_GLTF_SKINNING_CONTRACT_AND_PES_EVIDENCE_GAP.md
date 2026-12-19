# KeeyX Phase 184 — glTF Skinning Contract and PES Conversion Evidence Gap

## Objective

Establish the exact glTF skinning contract that the Body v11 exporter must satisfy, then separate that standard contract from PES-specific conversion facts that remain unproven.

## Authoritative glTF requirements reviewed

The Khronos glTF 2.0 specification defines a skin as an ordered list of joint nodes and an optional `inverseBindMatrices` accessor. When present, the accessor contains floating-point MAT4 matrices, and its elements correspond in order to the `skin.joints` array. The inverse bind matrices bring mesh coordinates into each joint's bind space. The node hierarchy supplies the joint hierarchy.

The Khronos skin tutorial describes the joint matrix as:

`jointMatrix(j) = globalTransformOfJointNode(j) * inverseBindMatrix(j)`

The Khronos reference guide also accounts for the inverse global transform of the node carrying the mesh when computing the skinning matrix in mesh-local coordinates.

These sources establish how a valid glTF skin must behave. They do **not** specify how PES FMDL/SKL data must be mapped into glTF.

## What is now confirmed for KeeyX

- The reference GLB's own bind matrices and node hierarchy are internally consistent at rest (Phase 182).
- The reference GLB's four animation clips passed the earlier sampled animation/deformation checks (Phase 183).
- Body v11 FMDL active vertex influences can be resolved through bone groups to embedded FMDL bone names (Phase 179).
- All active names have at least one candidate among the supplied SKL files, but 17 accessory FMDLs remain ambiguous (Phase 180).
- The supplied face.skl and reference GLB share 49 joint names, but their parent hierarchies differ materially and rotation conventions are not yet reconciled (Phases 174 and 181).

## What remains unproven

The Khronos standard cannot resolve the PES-specific questions:

1. Which SKL is the intended companion for each ambiguous FMDL.
2. Which coordinate-basis conversion is required for each FMDL mesh and SKL transform.
3. How the PES model-space SKL transforms should become glTF parent-local joint transforms.
4. Whether FMDL vertex positions and SKL bind transforms share the same model-space origin and basis.
5. How to construct inverse-bind matrices that reproduce the Body v11 source mesh at rest.
6. Whether the resulting GLB reproduces known animated poses without deformation drift.

A reference GLB self-test only proves that the reference GLB is internally self-consistent. It does not validate a separate FMDL/SKL conversion pipeline.

## Phase 184 decision

**Do not generate or integrate a Body v11 skinned GLB yet.** No arbitrary transpose, axis remap, hierarchy flattening, or copied reference inverse-bind matrices are approved.

The next valid step requires a known-good conversion of an exact Body v11 FMDL/SKL pair, or an authoritative runtime/converter trace that establishes the complete transform and pairing semantics. Once available, the exporter must pass both:
- glTF bind-pose matrix consistency, and
- source-to-GLB rest-pose vertex parity plus known articulated-pose deformation tests.

## Project impact

This phase is a specification/evidence audit only. No GLB was generated, no player model was assigned to Master League, and no runtime asset, APK, or `.Xsave` was modified.

## References

- Khronos glTF 2.0 specification, Skins: https://registry.khronos.org/glTF/specs/2.0/glTF-2.0.html
- Khronos glTF Tutorial, Skins: https://github.khronos.org/glTF-Tutorials/gltfTutorial/gltfTutorial_020_Skins.html
- Khronos glTF 2.0 Reference Guide, skinning matrices: https://www.khronos.org/assets/uploads/developers/presentations/gltf20-reference-guide.pdf
