# Phase 37 — Body Morph Authoring Pipeline

## Verified source-model audit

- `hernan_crespo.glb`: GLB 2.0, one mesh/primitive, one skin with 41 joints, zero animations, zero morph targets.
- `kevin.glb`: GLB 2.0, one mesh/primitive, one skin with 40 joints, zero animations, zero morph targets.

The original GLBs are preserved unchanged. No claim is made that they already contain anatomical blendshapes.

## New authoring helper

`tools/3d/create_body_shape_keys.py` is an experimental Blender batch helper. It imports a GLB, adds conservative heuristic shape keys to the largest mesh, and exports a separate GLB. It creates neutral keys for torso width/depth, shoulder width, and thigh fullness.

Example:

```bash
blender --background --python tools/3d/create_body_shape_keys.py -- input.glb output_morph.glb
```

## Important limitations

- The helper assumes local Z is up and X is left/right. Confirm axes and mesh orientation before running.
- The masks are geometric heuristics, not anatomical sculpting. They may affect clothing/accessories or produce poor deformations on some topology.
- Review and correct each key in Blender, test with the existing armature/animations, and compare front/side/back views before shipping.
- This pipeline does not automatically create accurate BB/TB body shapes, face morphs, or per-player unique anatomy.
- Runtime sliders only become useful after a reviewed GLB containing morph targets is exported and loaded.

## Validation status

The helper is source code only. Blender execution, generated GLB inspection, Android build, and device testing have not been performed in this phase.
