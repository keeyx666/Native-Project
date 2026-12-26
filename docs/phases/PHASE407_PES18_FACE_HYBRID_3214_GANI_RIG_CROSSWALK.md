# PHASE407 — FACE Hybrid 3214 / PES2018 X360 GANI Rig Crosswalk

Date: 26 December 2026 (Asia/Jakarta)  
Repository: `keeyx666/Native-Project`  
Working branch: `KeeyX-Final`

## Corrected GLB assembly

The earlier FACE hybrid stack contained duplicate parent-child links and 46 unreachable legacy nodes. The package builder was corrected and the GLB was rebuilt.

- GLB: `player3214-hybrid-face-body-uniform-static-preview.glb`
- Bytes: `1,522,492`
- SHA-256: `16f998388b98a4f557345ed3b0e7237f133b9863178be45e5a4a32dd1313d715`
- 12 meshes, 100 nodes, 2 skins, 18,030 vertices, 25,230 triangles
- Zero duplicate child edges, zero multi-parent nodes, zero cycles
- All 100 nodes reachable from the active scene
- 46 detached or unused legacy nodes pruned
- All 96 skin joint references remain reachable

The visual render of the corrected GLB was inspected. This is a structural and static rest-pose check, not Filament Android parity.

## GANI identity crosswalk candidate

The Phase400 ASK unit order was compared against the supplied hybrid FACE skin palette:

| Mapping status | Count |
|---|---:|
| Direct bone-name matches | 29 |
| Candidate alias `skf_head -> sk_head` | 1 |
| Unresolved `NMdriverB` | 1 |
| Root motion (not a skinned joint) | 1 |

The candidate alias is not treated as an exact-name match. `NMdriverB` is intentionally not mapped to `skf_lip_volume` without additional source proof.

The new `tools/pes_model/pes18_face_hybrid_gani_rig_crosswalk.py` measures the candidate's actual JOINTS_0 / WEIGHTS_0 influence coverage and emits this mapping report. It does not decode or apply keyframes.

## Remaining playback gates

- Packed quaternion axis/sign convention remains unverified against the PES2018 runtime.
- GANI-to-render hierarchy retarget composition and multiplication order remain candidate-only.
- Vector translation basis, scale and timebase remain unresolved.
- No animated vertex deformation has been validated on this hybrid face.
- Android Filament rendering has not been tested on a physical device.
- The GLB has no embedded GANI animation and remains diagnostic-only.

Do not mark this asset production-ready or unlock player-registry assignment based on this crosswalk.
