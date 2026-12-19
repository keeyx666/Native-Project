# KeeyX Phase 182 — Reference GLB Rest-Pose and Skinning Validation

## Scope

Added and executed `tools/pes_model/glb_bind_pose_validator.py` against the uploaded `MessiPSG2021ALV.glb`. This is a read-only validation of the reference GLB's own skinning data. It does not convert Body v11 FMDL/SKL assets.

The validator:
- Reads the GLB 2.0 JSON and BIN chunks.
- Reconstructs node world transforms from node hierarchy and TRS/matrix values.
- Checks each skin joint's world matrix against its inverse-bind matrix.
- Executes CPU linear-blend skinning at the rest pose using JOINTS/WEIGHTS and compares resulting positions with original POSITION values.

## Actual test result

Input reference GLB:
- Nodes: 50
- Skins: 1
- Skin joints: 49
- Mesh primitives with POSITION/JOINTS_0/WEIGHTS_0: 1
- Vertices tested: 55,724

Results at tolerance `1e-5`:
- Maximum joint-world × inverse-bind matrix error: **0.0**
- Mean joint matrix error: **0.0**
- Maximum rest-pose skinned vertex position error: **1.9571621190372923e-7**
- Overall reference-GLB self-consistency test: **PASS**

## Interpretation and limits

The uploaded reference GLB is internally consistent at rest: its inverse-bind matrices cancel its joint world transforms, and CPU skinning reproduces its source vertex positions within the configured tolerance.

This does **not** prove that Body v11 SKL matrices can be converted using the same convention. The reference GLB is not proven to be an export of the exact Body v11 FMDL/SKL pair. It also does not validate any animated pose, FMDL active influence mapping, Body v11 coordinate basis, or Body v11 inverse-bind construction.

## Next gate

The next meaningful test requires a trusted conversion of at least one exact Body v11 FMDL/SKL pair or a verified runtime/converter trace. Then the same rest-pose validator can be applied to the resulting GLB, followed by known-pose deformation comparisons. Do not promote a reference-only pass into approval of the Body v11 converter.

## Project impact

No Body v11 GLB was generated. No player model was assigned to Master League. No APK, runtime model asset, or `.Xsave` was modified.
