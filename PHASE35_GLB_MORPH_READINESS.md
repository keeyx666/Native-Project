# Phase 35 - GLB Morph Target Readiness

- GLB viewer now inspects loaded meshes for morphTargetInfluences and morphTargetDictionary.
- Viewer reports available morph target names/count, or clearly reports when the model has no blendshapes.
- Height/weight preview is labeled as scale-only and is not presented as anatomical mesh deformation.
- No original save data or GLB source assets are modified.

This phase is a capability diagnostic, not an automatic body-morph generator. Actual individualized anatomy requires GLB meshes authored with suitable morph targets or a validated rig/deformation system.
