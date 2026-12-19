# KeeyX Phase 163 — Face Bind-Pose Translation Cross-Check

## Purpose
Continue the controlled comparison between the supplied KeeyX v11 `face.skl` and the user-provided reference GLB `MessiPSG2021ALV.glb`. This phase specifically compares SKL record translation candidates (float indices 3, 7, 11) against translations obtained by inverting the GLB inverse-bind matrices.

## Observations

The first three structural joints have near-identical global bind translations:

| Joint | KeeyX SKL translation candidate | Reference GLB inverse-bind world translation | Max axis delta |
|---|---|---|---:|
| `sk_chest` | (0.000000, 1.262773, 0.013793) | (0.000000, 1.262774, 0.013794) | ~0.000001 |
| `sk_neck` | (0.000000, 1.532055, 0.033469) | (0.000000, 1.532055, 0.033468) | ~0.000000 |
| `sk_head` | (0.000000, 1.640060, 0.054332) | (0.000000, 1.640058, 0.054331) | ~0.000002 |

This is stronger evidence than name matching alone and supports the hypothesis that the SKL payload contains global/bind-space transform information for at least these joints.

## Important limits

- The full 3x4 transform payloads do not yet match the GLB inverse-bind-derived world matrices under the tested direct row-major interpretation.
- Translation agreement for three joints does not establish rotation convention, handedness, scale, or the semantics of all twelve floats.
- Other face joints show material translation differences; the reference GLB cannot be treated as a drop-in skeleton.
- The GLB's inverse-bind matrices are reference data only. Do not copy them into KeeyX exports.
- No skinned GLB has been generated and no player asset has been integrated.

## Gate

**Primary chest/neck/head bind translation correspondence: PASS (within ~2e-6 on observed axes).**  
**Full matrix convention equivalence: NOT VERIFIED.**  
**All-joint bind-pose equivalence: NOT VERIFIED.**  
**FMDL skin export / runtime player integration: BLOCKED.**

## Next step

Determine the exact SKL 3x4 matrix convention (including basis conversion and local/global interpretation) against a trusted PES parser or additional known-good reference. Then test the complete 49-joint facial skeleton before generating any inverse-bind matrices.
