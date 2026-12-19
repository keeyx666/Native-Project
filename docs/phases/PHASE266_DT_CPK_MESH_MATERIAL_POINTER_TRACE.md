# PHASE266 — DT CPK Mesh Material Pointer Trace

## Scope and source

Read-only examination of the decoded PES2018 DT CPK Run #82 sample. Body Global is excluded. No source asset or runtime code was changed.

## Method

For each decoded MODEL v19 file:
1. Resolve the 11-entry section table.
2. Read section 6 as an array of relative string pointers.
3. Read section 4 mesh records (24-byte records).
4. Read the signed 32-bit value at byte offset 12 of each mesh record.
5. Resolve the target as `section4_base + material_relative_offset`.
6. Compare the target with the section-6 pointer-record array start and determine the aligned slot.
7. Resolve that section-6 slot to its null-terminated material-name string.

This is a byte-offset correlation, not an assumption based on mesh order or MTL XML order.

## Results

### Face models

- 90 decoded `face_high_x360.model` files examined.
- Every model has four mesh records and four section-6 material-name entries.
- All 360 mesh records resolve to an aligned section-6 slot.
- Per-model binding is consistent in all 90 files:
  - mesh 0 → `face_phong`
  - mesh 1 → `eyelash_mat`
  - mesh 2 → `eyeocclusion_lambert`
  - mesh 3 → `head_phong`
- These names correspond to definitions in the associated `face.mtl` files in the sampled packages.

### Hair models

- 100 decoded `hair_d_x360.model` files examined.
- Each model has one mesh and one section-6 material-name entry.
- All 100 mesh records resolve to section-6 slot 0, name `modD_phone`.
- In the same 100-package decoded sample, 99 `hair.mtl` files are present. Across those files, definitions use names:
  - `hairTubeShader`: 99 occurrences
  - `head_phong`: 99 occurrences
  - `hairparts_htShader`: 76 occurrences
  - `hairparts_transfer_htShader`: 19 occurrences
- No exact name overlap exists between `modD_phone` and the definitions in the associated hair MTL files examined.

### Section 9

- Section 9 has zero records in all 90 face models and all 100 hair models examined.
- Therefore section 9 does not provide a material-combination mapping in this sample.

## Interpretation

The mesh-to-section-6-name relationship is now directly resolved for the sample. This corrects the earlier conservative status that the mesh material pointer had not yet been resolved.

The separate mapping from hair MODEL name `modD_phone` to a definition in `hair.mtl` remains unresolved. The data does not justify mapping it to `hairTubeShader`, `hairparts_htShader`, or any other MTL definition by order, similarity, or guesswork.

## Remaining work

1. Inspect other DT CPK packages and shared material resources for a definition or alias keyed by `modD_phone`.
2. Inspect CPK TOC paths and companion metadata to determine whether the binding is external to the nested face package.
3. Preserve unresolved hair material binding as an explicit unresolved reference until direct evidence is found.
4. Do not change MTL names or shader assignments and do not approve GLB material conversion based on an inferred alias.

## Safety and integrity

- Original CPK and decoded assets remain unchanged.
- No Body Global data was used as a reference.
- No runtime parser behavior was changed.
- This phase establishes pointer-to-name resolution only; it does not establish shader implementation semantics or renderer behavior.
