# PHASE272 — Arm Mesh Visual Preflight

## Input and method

Source: decoded `common/character1/model/character/body/arm.model` from PES2018 CPK Inventory CI #44 artifact (run [50490796344](https://github.com/keeyx666/Native-Project/actions/runs/50490796344)).

A local diagnostic preview was generated directly from the Big Endian MODEL v19 data:
- Position stream: vertex field type 2, triple float32.
- Face stream: 16-bit indices from the geometry face descriptor.
- Vertices: 1,142.
- Face indices: 5,520 (1,840 triangles).
- Position bounds: X [-0.612202, 0.612201], Y [1.082027, 1.387383], Z [-0.023354, 0.090015].

## Visual observation

The untextured triangle preview shows two spatially separated elongated surface components within the single arm geometry. This is an observation about the decoded position/index data only. It does not establish whether the components represent left/right limbs, whether the pose is anatomically correct, or whether the mesh is positioned correctly in the full character rig.

## Validation still required

- Resolve the geometry against the body skeleton and bind-pose transforms.
- Establish coordinate handedness, up-axis, scale, and face winding using known rig/animation evidence.
- Validate UV orientation and seams against the referenced normal map.
- Interpret the material shader and texture channel conventions before textured rendering.
- Compare a complete assembled character in a renderer before integrating into Android.

## Scope

This is a diagnostic preflight, not proof of production-ready model rendering. No Android renderer or gameplay code was changed in this phase.
