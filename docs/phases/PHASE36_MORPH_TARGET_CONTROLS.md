# Phase 36 - Morph Target Controls

- GLB viewer now creates interactive sliders for morph targets actually present in a loaded mesh.
- Slider changes write to the matching Three.js `morphTargetInfluences` entry on every compatible mesh.
- Models without morph targets explicitly show that anatomical deformation controls are unavailable.
- Existing height/weight scaling remains clearly labeled as preview scaling only.
- No morph targets are fabricated or added to source GLBs; authoring real body-shape blendshapes remains a separate asset task.
- No original save or source GLB is modified.

Validation: HTML/JS source syntax checked; ZIP integrity checked. Android Gradle build/device test not performed.
