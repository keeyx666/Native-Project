# KeeyX Phase 171 — FMDL/SKL Bind Translation Convention Crosscheck

## Scope

Read-only numeric crosscheck using the uploaded Body v11 archive. The FMDL embedded bone record contains two four-float groups after its fixed fields; this experiment compares the second group's XYZ values against the SKL 3x4 record translation slots (3, 7, 11) for same-named bones. It is a diagnostic only and does not assume those values are in the same coordinate frame.

## Results

For all 63 common-folder FMDLs, at least one common SKL contains the complete embedded FMDL bone-name set. The numeric comparison shows that name correspondence alone is not enough to establish transform equivalence.

Representative minimum-error candidate results (Euclidean translation difference, in source model units):

| FMDL | Candidate SKL | Bone count | Mean difference | Maximum difference |
|---|---|---:|---:|---:|
| `arm.fmdl` | `body.skl` | 20 | 0.002890 | 0.028900 |
| `facial.fmdl` | `face.skl` | 33 | 0.113449 | 0.139121 |
| `hand_l.fmdl` | `hand_l.skl` | 24 | 0.609318 | 0.655090 |
| `hand_r.fmdl` | `hand_r.skl` | 24 | 0.609327 | 0.655094 |
| `wristtaping_l.fmdl` | `body.skl` | 5 | 0.000000085 | 0.000000309 |
| `wristtaping_r.fmdl` | `body.skl` | 5 | 0.000000081 | 0.000000209 |

These are the smallest differences among name-compatible SKL candidates for each listed FMDL. They are not a proof that the candidate is the intended skeleton.

## Interpretation

The raw FMDL second-vector XYZ values and SKL model-space translation values do not consistently agree. Some assets (for example wrist taping) are numerically close, while the hand and face models show large differences. Therefore these fields cannot be treated as interchangeable global bind translations.

Possible causes still requiring evidence include parent-local versus model-space storage, different transform composition conventions, coordinate basis/origin differences, and interpretation of the FMDL quaternion/position fields. This phase does not select among those explanations.

The earlier face reference GLB crosscheck also showed close translation agreement for selected top-level bones but a rotation-convention mismatch. That reinforces the need to derive and test full transforms, not to copy matrix values based on partial translation agreement.

## Required next work

1. Decode the FMDL four-float rotation/translation fields and determine their local/global semantics from a documented parser/reference.
2. Decode the intended render hierarchy independently of the SKL parent column.
3. Compose FMDL local transforms and compare the resulting global transforms with SKL model-space transforms by bone name.
4. Verify coordinate basis and handedness with multiple non-collinear bones.
5. Only then derive glTF parent-local nodes and inverse-bind matrices.
6. Validate rest-pose and articulated deformation parity before GLB export.

## Integration status

No transform convention is approved by this phase. No GLB was generated, no model was integrated into Master League, and no APK or `.Xsave` data was modified.
