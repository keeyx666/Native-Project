# PHASE340 — Body v11 PES21 Skeleton Exact-Match and Render-Hierarchy Reassessment

Date: 2026-12-20  
Repository: `keeyx666/Native-Project`  
Base: `main` at `1efb770d16ed7f3091abf28582d647039ef00e51`  
Archive: `New.Body.Global.Model.v11.zip`  
Selected files: `common/body.skl` and `common/arm.fmdl`

## Objective

Resolve the source-version ambiguity in PHASE338/339 and reassess the ARM GLB hierarchy using an exact-version skeleton reference. Do not modify source bytes or promote the diagnostic GLB.

## 1. Exact source-file identity

The local archive member is:

`New Body Global Model v11/New Body Global Model v11/Body Global Model v11 Sider/Global Model-11/Asset/model/character/#Win/common_package_fpk/Assets/pes16/model/character/common/body.skl`

Local inspection:

- Size: **12,560 bytes**.
- Header decoded as little-endian u32: **(12, 175, 56)**.
- Meaning: magic/version 12, 175 bone records, 56 bytes per record.
- Local SHA-256: `1202802a485a728a87fbe672bc83a1bf5acbef6ef2833600d85e75880f949070`.
- Git blob SHA-1 computed from the exact extracted member: **`2d3a89a8e0122e853f14dee7b3ea07b8bd066546`**.

The public reference repository `the4chancup/unlimited-tool-works` contains `resources/skeletons/pes21/body.skl` with size 12,560 bytes and Git blob SHA-1 **`2d3a89a8e0122e853f14dee7b3ea07b8bd066546`**.

The Git blob SHA-1 is calculated over Git's canonical blob payload (`"blob " + byte_length + NUL + file_bytes`). Equality of this hash and byte length establishes exact byte identity, not merely a matching bone count.

**Result: the archive's `body.skl` is byte-for-byte identical to the PES21 reference `body.skl`.**

The same reference inventory records PES16 as 70 body bones, PES18 as 76, and PES21 as 175. Therefore, the archive path component `Assets/pes16` must not be used to label this particular skeleton as PES16. It is a packaging path, not sufficient generation evidence.

## 2. SKL record layout now established

The reference's `examples/skl.py` documents this layout:

- 12-byte header: magic/version, bone count, record size.
- Each 56-byte bone record: u32 name-table offset, i32 parent index, and twelve f32 values.
- The twelve floats are stored as a row-major 3×4 bind transform: three rotation rows with translation in the fourth column.
- A null-terminated name table follows the records.

This establishes the file's storage layout and provides the exact PES21 reference transforms. It does **not** by itself settle the target renderer's matrix multiplication convention, handedness/axis conversion, mesh-space basis, or glTF inverse-bind composition.

## 3. Two different parent relationships

The reference converter keeps two concepts separate:

1. `skl_parent`: the parent index stored in the SKL record, resolved to a bone name.
2. `render_parent`: a separate names-only table used for mesh splitting and Blender armature display.

The reference source explicitly says that the game SKL parent column makes almost every `dsk_*` bone a root and cannot be used as the render hierarchy. It also explicitly says that the render-parent table is hand-transcribed and is not recorded in game files; a bone absent from that table is a render root in that implementation.

This is stronger implementation evidence than copying SKL parent indices into the GLB render tree. However, it remains a community tool's manually maintained mapping, originally associated with the legacy `PesSkeletonData` display hierarchy. It is not a PES21 engine trace captured from the exact Body v11 package. It is therefore a candidate reference, not final runtime proof.

## 4. Impact on the ARM candidate

The PHASE338 ARM audit records 18 active influence bones. In the inspected `render_parents.rs` table:

- 14 of those 18 names have explicit render-parent entries.
- Four names — `dsk_upperarm_skin_l`, `dsk_upperarm_skin_r`, `dsk_upperarm_skin_t_l`, and `dsk_upperarm_skin_t_r` — are absent and therefore treated as render roots by that reference implementation.

The previous local candidate used a mixture of candidate render-parent entries and SKL-parent/root fallbacks. That fallback strategy is not equivalent to the reference implementation's rule that a missing render-parent entry is a render root. This is an additional reason the old GLB remains:

**`DIAGNOSTIC_ONLY_NOT_RELEASE_APPROVED`**

No attempt is made here to silently replace the candidate's hierarchy or regenerate a release GLB from the manual table.

## 5. What is now proven

- The selected archive `body.skl` is exactly the PES21 reference file by Git blob SHA-1 and byte length.
- Its 175-bone count and 56-byte record stride match the PES21 reference.
- The record layout is documented as row-major 3×4 bind transforms.
- SKL parentage and render parentage are separate concepts in the inspected PES conversion implementation.
- The ARM source has 20 FMDL bone names, with 18 active weighted influences; PHASE338 records their source inventory and weight integrity.

## 6. What remains blocked

- The archive contains `arm.fmdl` but no same-basename `arm.skl`; the exact way the target game pairs this ARM mesh with the shared body skeleton still needs source/runtime corroboration.
- The manually transcribed render-parent table is not itself an engine-extracted PES21 runtime hierarchy.
- The source-to-render axis basis, matrix multiplication order, and mesh-space relationship still need independent confirmation.
- The exact ARM-to-shoulder attachment and rest-pose vertex alignment need a trusted PES21 model/runtime reference.
- A known articulated pose must be validated against independently observed deformed vertices.
- The previous GLB's circular inverse-bind identity check remains invalid as independent proof.

## 7. Required next actions

1. Compare the exact 20 FMDL bone records and embedded local/global positions against the 175 PES21 SKL records by name, recording every numerical delta.
2. Inspect the PES21 FMDL import/conversion implementation's matrix and coordinate operations, separating what is documented from what is assumed.
3. Seek an independently verified PES21 ARM/shoulder model export or runtime pose reference to validate the render-parent candidates and mesh attachment.
4. Derive GLB node-local and inverse-bind matrices only after the coordinate and hierarchy conventions are independently established.
5. Run rest-pose and known-pose deformation comparisons before any production assignment.

## Project impact

- No original ZIP, FMDL, SKL, FTEX, CPK, or FPK source bytes changed.
- No GLB was generated, replaced, or promoted.
- No Android runtime, player assignment, Master League data, or `.Xsave` changed.
- PHASE338 and PHASE339 receive explicit correction addenda so the provisional PES16 label is not carried forward.
- The release gate remains fail-closed.

## References

- Skeleton inventory and exact extracted files: https://github.com/the4chancup/unlimited-tool-works/blob/main/resources/skeletons/README.md
- PES21 reference skeleton: https://github.com/the4chancup/unlimited-tool-works/blob/main/resources/skeletons/pes21/body.skl
- SKL parser/layout: https://github.com/the4chancup/unlimited-tool-works/blob/main/examples/skl.py
- Separate skeleton and render-parent semantics: https://github.com/the4chancup/unlimited-tool-works/blob/main/crates/libs/model_convert/src/skeletons/mod.rs
- Render-parent table and missing-entry rule: https://github.com/the4chancup/unlimited-tool-works/blob/main/crates/libs/model_convert/src/skeletons/render_parents.rs
- Version-specific skeleton and provenance notes: https://github.com/the4chancup/unlimited-tool-works/blob/main/docs/spec/model_conversion/conversion.md
