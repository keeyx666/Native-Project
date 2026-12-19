# PHASE224 — Nested X360 Face Record Validation

## Scope
Read-only nested structural audit of two target Xbox 360 face models (IDs 3214 and 881) against three recovered historical face models (100117, 100140, 100148). This continues PHASE223. No production decoder changes and no GLB export.

## Evidence and method
- Target files were extracted from the `leeyx-body-v11` release CPK archive.
- Historical files were recovered from the earlier Actions artifact `17178191309`.
- The WESYS wrapper was decompressed and the nested MODEL structures were read using big-endian integer and float fields.
- Relative pointers were resolved from the corresponding section stream base, matching the reference parser's stream-relative addressing model.
- Checks covered section 0 bone matrices/groups, section 1 geometry/vertex fields/face descriptors, section 2 annotation strings, section 4 mesh references, section 5 bone names, and section 6 material names.
- Vertex positions, weights, bone indices, and face indices were checked for finite values and bounds.

## Results

All five face models passed the nested checks.

| Model | Bones / matrices | Bone groups | Meshes | Total vertices | Triangles |
|---|---:|---|---:|---:|---:|
| 3214 | 40 / 40 | 33, 9, 9, 10 | 4 | 2,178 | 3,998 |
| 881 | 40 / 40 | 33, 9, 9, 10 | 4 | 2,178 | 3,998 |
| 100117 | 38 / 38 | 33, 9, 9, 8 | 4 | 2,178 | 3,998 |
| 100140 | 38 / 38 | 33, 9, 9, 8 | 4 | 2,198 | 3,998 |
| 100148 | 38 / 38 | 33, 9, 9, 8 | 4 | 2,179 | 3,998 |

Both target models contain four material names:
- `face_phong`
- `eyelash_mat`
- `eyeocclusion_lambert`
- `head_phong`

For both target models:
- Bone-name count equals matrix count (40).
- Bone group sizes are 33, 9, 9, and 10; all group indices resolve within the 40-bone table.
- Four mesh records resolve to four geometry records, four material records, and four bone groups.
- Geometry vertex counts are 1,374, 134, 40, and 630.
- Face index counts are 8,070, 312, 138, and 3,474 (3,998 triangles total).
- Every face index is below its geometry's vertex count.
- Position and matrix floats are finite.
- All 2,178 vertex weight tuples have four finite, nonnegative weights whose sums are approximately 1.0 (observed range 0.9999997988–1.0000001192).
- All vertex bone-index lanes resolve within the corresponding mesh bone group.
- Vertex data spans, nested record arrays, strings, annotations, and mesh relative references remain within the decoded payload and resolve to expected records.

## Endianness observation
The target files' nested structural integers and numeric vertex payloads decode coherently as big-endian. For example, the first position and weight values are plausible as big-endian floats, while little-endian interpretation produces implausible magnitudes. Face indices likewise decode as valid big-endian 16-bit indices. This is direct evidence for these five face samples, not a claim about every PES model family or every field type.

## Important limitations
- Passing structural and numeric checks does not prove the transform convention, hierarchy, inverse-bind matrices, or skin deformation are correct.
- No UV/material rendering comparison or visual inspection has been completed.
- This does not validate the other 59 files that did not pass the WESYS wrapper gate in PHASE223.
- No GLB was produced. Do not promote these findings to production decoder behavior until a visual/skinning validation gate is completed.

## Next gate
Use the validated record map to build a minimal offline geometry diagnostic for one target face model. Confirm vertex positions, triangle winding, UV orientation, material assignment, and bone deformation in a viewer against a trusted reference. Keep the model and skeleton hierarchy separate until bind-pose semantics are independently established.
