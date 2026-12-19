# PHASE265 — DT CPK Face/Hair Material Binding Audit

## Scope

Read-only audit of PES2018 DT CPK assets from inventory artifact Run #82. This phase explicitly excludes Body Global as a reference. No original CPK, decoded MODEL, MTL, DDS, or XML asset is modified.

## Evidence boundary

The sample contains 100 nested face CPK packages. The decoded manifest reports 90 packages with `face_high_x360.model`, 100 with `hair_d_x360.model`, 99 with `face.mtl`, and 99 with `hair.mtl`. These counts describe this sampled set only; the sample is the first 100 scanned CPK entries and is not asserted to be statistically representative of the full game.

## Confirmed structural observations

- The inspected MODEL v19 parser reads an 11-entry section table.
- Section 5 is parsed as bone-name pointers.
- Section 6 is parsed as material-name pointers.
- The mesh records in section 4 carry a material-related pointer field; the current structural probe only records whether that pointer is nonzero. It does not resolve a mesh's material pointer to an MTL definition.
- Section 9 is an optional material-combination section in the structural preflight's section map. Its semantics and any relationship to section 6 have not been established by this audit.
- Face model samples expose material names that correspond to definitions in the associated face MTL. The observed face mesh/material-name correspondence is: mesh 0 → face_phong; mesh 1 → eyelash_mat; mesh 2 → eyeocclusion_lambert; mesh 3 → head_phong. This is a sample-level observation, not a universal format specification.
- Hair model samples expose the section-6 name `modD_phone`. The inspected hair MTL instead defines names including `hairTubeShader`, `head_phong`, and `hairparts_htShader`. No direct name match was established.

## Unresolved questions

1. Whether `modD_phone` is a material slot, an external material-set key, a legacy identifier, or another reference.
2. Whether section 9 or another companion resource maps `modD_phone` to hair MTL definitions.
3. The exact encoding and target of the mesh material pointer in section 4.
4. Whether shared material definitions or external package-level metadata participate in the binding.
5. Whether the observed face mapping is encoded directly in MODEL or depends on an external convention.

## Safe handling rules

- Do not map hair meshes to MTL definitions by XML order.
- Do not infer shader identity from similar names.
- Do not discard unresolved texture references.
- Do not rewrite source material names, shader parameters, or texture paths.
- Keep face and hair skinning/vertex formats distinct.
- Do not approve GLB conversion that depends on unresolved material or rig semantics.

## Next investigation

Trace the section-4 material pointer and section-6 name table against the raw MODEL bytes for multiple matching player IDs; inspect section 9 and all companion material metadata in the same nested CPK and relevant DT CPK packages. Record byte offsets, pointer targets, and cross-ID consistency before assigning semantics.

## Status

Read-only audit note committed. No runtime code, validator behavior, or original game asset changed. This document records the current evidence and explicit unknowns; it does not claim complete material binding resolution.
