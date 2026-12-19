# KeeyX Phase 166 — SKL Header and Bind-Matrix Parser Correction

## Independent reference inspected

The reference implementation `examples/skl.py` and its format specification in `the4chancup/unlimited-tool-works` define the PES Fox SKL layout as:
- 12-byte header: three little-endian u32 values (`magic=12`, bone count, record size=56).
- N fixed 56-byte records: u32 absolute name offset, i32 parent index, then twelve float32 values.
- Null-terminated ASCII bone-name table immediately after the records.
- The twelve floats are row-major 3×4 bind-pose data, with translation in slots 3, 7, and 11.

The companion conversion specification identifies the matrix as a model-space bind transform and explicitly distinguishes the SKL parent column from a separate render/Blender hierarchy. Therefore the SKL parent index must not be treated as a guaranteed rendering hierarchy.

References:
- https://github.com/the4chancup/unlimited-tool-works/blob/main/examples/skl.py
- https://github.com/the4chancup/unlimited-tool-works/blob/main/resources/skeletons/README.md
- https://github.com/the4chancup/unlimited-tool-works/blob/main/docs/spec/model_conversion/conversion.md

## Important parser bug found and fixed

The previous KeeyX preflight incorrectly read four u32 values as a header. In this format, the fourth u32-sized value is actually the first record's name offset, not a fourth header field. This shifted the calculated name-table boundary and could reject valid SKL files.

Commit `25773144070f119813cf099a83e6199b9ac726ec` fixes `tools/pes_model/skl_record_preflight.py` to:
- Read exactly three header values.
- Derive the name-table start as `12 + bone_count × 56`.
- Parse each record from byte offset 12.
- Decode the 3×3 row-major rotation block and model-space translation slots separately.
- Validate names, finite values, parent indices and acyclic parent chains.

## Direct validation against supplied v11 archive

The updated layout was independently checked against every SKL file in `New.Body.Global.Model.v11.zip`:

| File | Bones | Result |
|---|---:|---|
| body.skl | 175 | PASS |
| boots.skl | 4 | PASS |
| face.skl | 49 | PASS |
| hand_l.skl | 24 | PASS |
| hand_r.skl | 24 | PASS |
| referee_f_close.skl | 2 | PASS |
| referee_flag.skl | 7 | PASS |

Total: **7 files, 285 bone records**, all names decoded, all transforms finite, all parent indices in range, and all parent chains acyclic.

## Conversion gate

Confirmed:
- Header and record layout.
- Row-major 3×4 matrix packing.
- Translation component slots.
- Model-space bind-transform interpretation from the independent format/conversion reference.

Not yet confirmed:
- Whether the GLB target needs a particular coordinate-basis conversion for this exact asset pipeline.
- How each FMDL bone group and vertex bone index maps to the external SKL bone IDs for every mesh.
- Correct inverse-bind construction and final deformation parity in a viewer/runtime.

The GLB skinned export remains blocked until those items are tested. No player model, APK, runtime asset, or `.Xsave` data was modified.
