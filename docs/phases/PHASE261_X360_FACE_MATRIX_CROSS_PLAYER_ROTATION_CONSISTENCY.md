# PHASE261 — Cross-Player X360 Face Matrix Rotation Consistency

## Scope
This phase compares the X360 face/hair model matrix records from five independently recovered samples: player IDs 3214, 881, 100117, 100140, and 100148. The models were decoded with the established WESYS wrapper and big-endian MODEL parser. The comparison is diagnostic only; no production decoder or runtime code was changed.

## Method
For each named bone, the 3×3 linear block was extracted from its row-major 3×4 matrix. The maximum absolute element-wise difference was measured against the first valid sample (3214). Translation columns were intentionally excluded from this rotation-only comparison.

## Results
All six sampled bones have exactly identical 3×3 rotation blocks across all five models in the decoded float32 values:

| Bone | Models compared | Maximum rotation-block delta |
|---|---:|---:|
| sk_neck | 5 | 0.0 |
| sk_head | 5 | 0.0 |
| dsk_neckback | 5 | 0.0 |
| dsk_scm | 5 | 0.0 |
| skf_jaw | 5 | 0.0 |
| skf_glabella | 5 | 0.0 |

The result indicates that these six bones share a common orientation basis across the five samples. Their matrix translation columns remain player/model-specific, consistent with the earlier reference-position recovery findings. Identical rotations do not independently prove the runtime hierarchy or matrix multiplication order.

## Interpretation
Combined with PHASE260:
- The row-major 3×4 layout is consistent across the five samples.
- The four shared body/head-base bones (sk_neck, sk_head, dsk_neckback, dsk_scm) recover the pinned PES2018 reference positions using `-Rᵀt`.
- Their 3×3 rotation blocks are identical across the five models.
- The sampled facial bones skf_jaw and skf_glabella also share identical rotation blocks, although their recovered positions can vary.

This supports a stable common orientation basis with player-specific translation/calibration. It does not prove the complete parent hierarchy, nor does it establish that all face matrices can be used as GLB inverse-bind matrices without hierarchy and coordinate conversion.

## PES2018 render-parent reference (not asserted as X360 source hierarchy)
The pinned PES2018 skeleton metadata distinguishes skeleton parent and render parent. The generic render-parent data includes:
- sk_neck → sk_chest
- sk_head → sk_neck
- dsk_neckback → dsk_scm
- dsk_scm → sk_neck
- skf_jaw → sk_head
- skf_glabella → sk_head

This is reference metadata for diagnostic comparison only. It is not a recovered X360 section-0 parent-index table. The X360 model's bone groups are influence palettes, not a proven hierarchy table.

## Sampling limitations
The local 29-player extraction contains many assets with non-WESYS or incomplete wrapper streams under the currently tested decoder. Only the five listed samples passed this exact matrix extraction path in this run. No claim is made that the finding applies to every one of the 29 assets.

## Gate status
- Six-bone rotation consistency across five decoded samples: PASS.
- Four shared bone reference-position consistency: PASS (PHASE260).
- Full X360 face parent-index hierarchy: NOT ESTABLISHED.
- Runtime transform order and coordinate-system conversion: NOT ESTABLISHED.
- Full facial DIF semantic mapping: NOT ESTABLISHED.
- Production parser/runtime changes: NOT APPROVED.
- Skinned GLB export: remains gated.

## Next validation
1. Recover the exact PES2018/X360 face skeleton parent-index data, if present in the available source assets.
2. Compare complete transforms against a version-matched skeleton reference, including orientation and translation conventions.
3. Build a diagnostic-only hierarchy using explicit unknown-parent placeholders, then validate transformed vertex positions before considering any GLB export.

## Sources
- Local extracted X360 models: face_high_x360.model for IDs 3214, 881, 100117, 100140, 100148.
- Pinned PES2018 skeleton metadata: `https://github.com/the4chancup/pes-fmdl-blender/blob/231093d3a056176b8d6e33e79d13f5563b27b985/pes-fmdl/PesSkeletonData.py`
- Prior numerical reference-position audit: `docs/phases/PHASE260_X360_HAIR_MATRIX_REFERENCE_POSITION_VALIDATION.md`
