# PHASE335 — FACE to Body Global Attachment Preflight

Date: 2026-12-20  
Branch: `main`

## User direction

After the FACE hybrid GLB trial, connect the FACE asset to the Body Global model. The target is one coherent character rig, not two independently positioned models.

## Confirmed attachment chain

The exact shared Body Global / FACE joints are:

`sk_belly -> sk_chest -> sk_neck -> sk_head`

FACE facial joints attach beneath the head through the FACE-specific render-parent relationships recorded in:

`assets/pes18-x360-model-audit/face-hybrid-render-hierarchy-candidate.json`

The FACE mesh keeps its own 31 facial `skf_*` bones, four mesh-local palettes, original vertex weights, and FACE inverse-reference matrices. Shared joints must be deduplicated by exact bone name; no approximate name matching or duplicate head/neck joints.

The shared FACE/Body Global matrix crosscheck is documented in PHASE333. The CPU weighted rest-pose check passed on two complete FACE samples with maximum vertex drift `4.410836602630752e-07`.

## Body Global source availability check

The available Body Global inventory artifacts were inspected:

- `pes2018-cpk-inventory-latest.zip` (artifact `17330001578`)
- `pes2018-cpk-full-inventory.zip` (artifact `17329758260`)
- Earlier Body Global inventory artifact `17311185668`

The currently recovered body model folder contains:
- `body.skl` (76 bones)
- `arm.model`
- `arm_cap.model`
- `arm_half.model`
- `thigh_long.model`
- `thigh_middle.model`
- `thigh_short.model`
- body material and skin texture maps

No complete torso/chest body geometry file was present in those recovered candidate/decoded paths. The current body inventory therefore supplies a validated 76-bone skeleton and several partial body meshes, but not yet a complete body mesh suitable for a full head-to-body combined visual GLB.

## Integration gate

Do not position the FACE GLB by eyeballing or by arbitrary translation. Use the shared Body Global reference transforms and the exact shared chain. Before producing the combined character GLB:

1. Recover the matching full Body Global torso/body geometry from the source CPK set.
2. Strictly decode and audit the body mesh, palette, weights, material references, and texture maps.
3. Build one deduplicated skeleton with the Body Global joints and FACE facial extension.
4. Verify that the FACE `sk_head` bind transform and body `sk_head` global transform are the same reference pose.
5. Verify neck seam, head scale, orientation, and weighted deformation in the combined scene.
6. Export a combined GLB only after both source body geometry and FACE geometry pass those checks.

## Current status

- FACE hybrid skinned GLB trial exists (PHASE334).
- Shared body/head/neck/chest rig attachment is mathematically supported.
- Full combined head + torso GLB is **not yet produced** because the recovered inventory does not include the torso geometry.
- Original assets remain unchanged; no placeholder body geometry is substituted.
