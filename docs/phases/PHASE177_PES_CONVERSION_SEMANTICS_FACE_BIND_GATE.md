# KeeyX Phase 177 — PES Conversion Semantics and Face Bind-Pose Gate

## Sources inspected

Independent reference implementation and specification at the4chancup/unlimited-tool-works, revision 4535fea07b7ce45a273175db9ed325b532a29188:
- docs/spec/model_conversion/conversion.md
- docs/spec/model_conversion/gltf.md
- crates/libs/model_convert/src/formats/fmdl/import.rs
- crates/libs/model_convert/src/skeletons/mod.rs
- crates/libs/model_convert/src/affine.rs

These are external reference sources, not KeeyX implementation code.

## Confirmed format semantics

1. The SKL matrix is a row-major 3x4 affine transform: three rows of [r0, r1, r2, t]. Translation is at offsets 3, 7, and 11.
2. The independent implementation constructs its affine transform directly from the SKL rotation and translation arrays. Its affine operations use conventional column-vector point application, R p + t, and explicit matrix composition/inversion. No transpose is applied at SKL decode.
3. FMDL embedded local/global bone positions are not a substitute for the full 3x3 bind rotation. The companion SKL supplies the full transform, paired by bone name.
4. FMDL bone parent and SKL parent are distinct data. The reference importer preserves the FMDL hierarchy and reports a discrepancy when the SKL parent differs.
5. The render/Blender hierarchy is a third hierarchy; it is not the SKL parent column.
6. The reference conversion specification explicitly says glTF import is not implemented and .glb/.gltf are refused by its compiler. Therefore it supplies no verified glTF export convention or skinned GLB parity test.
7. The reference skeleton module specifically treats skf_* face bones as posed per face. It does not conform or re-bind these bones against the shared face table; they retain their own model matrices.

## Implication for KeeyX face.skl / reference GLB comparison

The exact 49/49 name match and translation agreement remain factual observations. However, a shared reference face position table is not a universal bind-pose authority for all per-face skf_* transforms. Likewise, the uploaded Messi GLB cannot be used as a definitive orientation oracle merely because it has the same joint names.

The previous Phase 176 comparison is therefore classified as inconclusive for SKL rotation convention, not as evidence of a bad SKL or a valid conversion formula.

## Approved interpretation

- Keep the SKL 3x3 values in their decoded row-major order for the source representation.
- Do not transpose them as a corrective guess.
- Treat the 3x4 transform as a model-space bind transform.
- Do not derive glTF node-local transforms until the exact intended hierarchy and coordinate-space conversion are independently established.
- Do not copy inverse-bind matrices from the reference GLB.
- Do not use shared face reference positions to overwrite per-face skf_* matrices.

## Next test gate

A valid test requires a known FMDL + matching SKL pair and a separately validated target skeleton hierarchy. The test must:
1. Resolve every used vertex influence through mesh bone group → FMDL bone → SKL bone name.
2. Preserve the FMDL hierarchy separately from SKL parent and render parent.
3. Verify model-space bind transforms against source geometry at rest.
4. Apply one controlled bone rotation and compare expected transformed vertices.
5. Generate inverse binds from the same global bind transforms and verify rest-pose identity skinning.

The external reference source does not provide a completed glTF exporter to copy, so KeeyX must implement and test this pipeline independently.

## Integration status

No GLB was generated. No KeeyX runtime model or Master League assignment was changed. No APK or .Xsave was modified.
