# KeeyX X360 MODEL transform validation

Date: 2026-12-18

## Scope
Compared Section 0 bone matrices from six PES18 Xbox 360 face/hair MODEL samples against matching bone transforms in KeeyX Body v11 face.skl.

## Method
For each matched bone, compared the face.skl 3x4 transform against the inverse of the MODEL Section 0 3x4 matrix, using homogeneous 4x4 inversion.

## Results
- Sample model files: 6
- Bone matrix pairs: 130
- Mean maximum absolute error after inverse: 0.0087493482
- Global maximum absolute error after inverse: 0.1222564566
- Pairs with error below 1e-4: 36 / 130
- Direct (non-inverted) comparison mean maximum absolute error: 2.2170043805

## Per-model results

| Sample | Model | Bones | Mean error | Max error | Under 1e-4 |
|---|---|---:|---:|---:|---:|
| 100117 | face_high_x360.model | 38 | 0.014738 | 0.122256 | 7 |
| 100117 | hair_high_x360.model | 6 | 0.001957 | 0.011699 | 5 |
| 100140 | face_high_x360.model | 38 | 0.008110 | 0.086697 | 7 |
| 100140 | hair_high_x360.model | 5 | 0.000008 | 0.000036 | 5 |
| 100148 | face_high_x360.model | 38 | 0.006773 | 0.034274 | 7 |
| 100148 | hair_high_x360.model | 5 | 0.000008 | 0.000036 | 5 |

## Conclusion
The inverse relationship is strongly supported for most tested bones, especially hair meshes. Some face eyelid bones show larger differences. Transform-space equivalence is therefore not yet universally proven. This report is diagnostic only, not final rigging validation or a Blender/FBX/glTF export.

Original CPK and MODEL source assets were not modified.
