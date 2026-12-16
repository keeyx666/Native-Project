# Phase 34 – Individual Body Proportion Preview

- Updated the GLB preview to use bounded height scaling (90–110% around the 180 cm reference).
- Added a restrained mass-proportion factor derived from BMI relative to the 180 cm / 75 kg reference, clamped to 94–108%; torso width/depth emphasis is modestly increased.
- Viewer displays the source height/weight and explicitly labels the result as an approximate reference-model scale, not anatomical mesh deformation.
- No player save data is modified. Existing GLB reference assets and registry are retained.

Limitations: this does not create player-specific anatomy, blendshapes, or per-vertex body morphs. Accurate body-shape morphing requires compatible GLB meshes with authored morph targets or a validated rig/mesh deformation pipeline. APK/Gradle build and on-device testing have not been performed.
