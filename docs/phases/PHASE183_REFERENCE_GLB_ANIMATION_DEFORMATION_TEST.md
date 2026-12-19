# KeeyX Phase 183 — Reference GLB Animation and Deformation Smoke Test

## Scope

Added `tools/pes_model/glb_animation_skinning_validator.py` and ran it read-only against the uploaded `MessiPSG2021ALV.glb`.

The test validates animation sampler inputs/outputs, strictly increasing key times, finite values, quaternion normalization, and supported interpolation. It then evaluates the animated node transforms and CPU linear-blend skinning at five deterministic points across each clip (start, 25%, midpoint, 75%, end).

## Results

All four reference animations passed the sampler and CPU skinning smoke test:

| Animation | Channels | Sample points | Duration |
|---|---:|---:|---:|
| Blink | 8 | 5 | 0.5 s |
| MouthOpen | 7 | 5 | 1.5 s |
| HeadTurn | 66 | 5 | 3.0 s |
| Dynamic | 66 | 5 | 8.0 s |

Maximum observed vertex displacement from bind position, across the sampled points, was approximately 3.282 model units. This is a measurement of animated motion, not an error threshold or a statement of physical units.

- No invalid/non-increasing input time arrays found.
- No non-finite animation outputs found.
- No unsupported interpolation found in these clips (all sampled clips use LINEAR).
- Rotation quaternion norms passed the configured tolerance.
- CPU-skinned vertex outputs remained finite at every sampled point.
- Overall reference animation smoke test: **PASS**.

## Interpretation and limits

This proves the uploaded reference GLB's four animation clips can be sampled and produce finite CPU-skinned vertex positions at the five selected times per clip. It is not exhaustive sampling of every animation key or every in-between time, and it does not visually judge whether the motion looks artistically correct.

Most importantly, this is a reference-GLB test only. It does not validate the Body v11 FMDL/SKL transform convention, ambiguous FMDL/SKL pairings, Body v11 inverse binds, or Body v11 animated deformation. The exact source-pair conversion gate remains blocked.

## Next gate

Obtain an authoritative conversion/runtime mapping for at least one exact Body v11 FMDL/SKL pair. Then run equivalent rest-pose and animated-deformation tests on that converted asset before approving any player model integration.

## Project impact

No Body v11 GLB was generated. No player model was assigned to Master League. No APK, runtime asset, or `.Xsave` was modified.
