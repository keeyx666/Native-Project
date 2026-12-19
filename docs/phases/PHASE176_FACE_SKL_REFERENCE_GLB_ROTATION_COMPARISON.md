# KeeyX Phase 176 — Face SKL vs Reference GLB Rotation Comparison

## Purpose

Continue the bind-orientation validation without generating a player GLB. The uploaded `MessiPSG2021ALV.glb` and Body Global Model v11 `face.skl` were parsed directly.

## Inputs and structural match

- `face.skl`: 49 records, 49 unique decoded bone names.
- Reference GLB: one skin with 49 joints and 49 inverse-bind matrices.
- Bone-name set: 49/49 exact matches.
- Joint order differs, so the comparison was performed by bone name rather than array index.

## Comparison performed

The SKL records were interpreted as row-major 3x4 matrices, with the 3x3 block treated as rotation and translation in columns 3, 7, and 11. The GLB inverse-bind accessor was decoded as glTF column-major MAT4 values; the inverse of each inverse-bind matrix was then used as the corresponding joint bind-world matrix for the comparison.

The comparison tested:
- SKL 3x3 as stored and transposed;
- the identity basis and the known converter axis basis `(x, -z, y)` (and its inverse);
- direct and transposed rotation comparisons.

The resulting rotation difference remained large (median Frobenius difference about 2.37), and the reference GLB's recovered bind-world joint rotations were identity for the sampled joints. This is not evidence that the SKL rotation data is wrong. It shows that this reference GLB does not provide a matching orientation reference for validating the SKL 3x3 block. The GLB appears to use a different bind-armature orientation convention.

## Interpretation

The earlier translation/name correspondence remains useful, but the reference GLB cannot currently establish the SKL rotation direction, basis, or parent-local composition. A direct comparison of the raw 3x3 values to the reference GLB's bind-world rotations would be misleading.

No candidate conversion is approved. Do not transpose the SKL matrices, apply the axis conversion by guess, or copy the reference GLB inverse-bind matrices into the KeeyX exporter.

## Required next test

Use a source model and skeleton pair whose actual bind pose is known, or construct a controlled test from the PES converter's documented skeleton semantics. Verify a non-collinear set of joint orientations, parent composition, and a single-joint deformation against a known expected vertex position. Then validate inverse-bind matrices from the resulting global bind transforms.

## Integration status

No GLB was generated. No model was assigned to Master League. No APK or `.Xsave` data was modified.
