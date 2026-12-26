# PHASE407 — FACE Hybrid 3214 / PES2018 X360 GANI Rig Crosswalk

Date: 26 December 2026 (Asia/Jakarta)  
Repository: `keeyx666/Native-Project`  
Working branch: `KeeyX-Final`

## Corrected GLB assembly

The earlier FACE hybrid stack contained duplicate parent-child links and 46 unreachable legacy nodes. The package builder was corrected and the GLB was rebuilt. The separately extracted BOOTS overlay was also removed because the BODY playersuit already contains a foot shell and BOOTS bind/runtime parity is still unresolved; this eliminates duplicated footwear without claiming a proven retail boot model.

- GLB: `player3214-hybrid-face-body-uniform-static-preview.glb`
- Bytes: `1,522,168`
- SHA-256: `40c666524bbeba9f71315efd1c37c942cbdee9781c1dacb2c5cb9ae8f5082e07`
- 10 meshes, 100 nodes, 2 skins, 16,966 vertices, 23,802 triangles
- Zero duplicate child edges, zero multi-parent nodes, zero cycles
- All 100 nodes reachable from the active scene
- 46 detached or unused legacy nodes pruned
- All 96 skin joint references remain reachable

The visual render of the corrected GLB was inspected. This is a structural and static rest-pose check, not Filament Android parity. The extra BOOTS overlay is omitted; the render keeps only the BODY foot shell to avoid visibly duplicated footwear.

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

## Remaining geometry and playback gates

- Packed quaternion axis/sign convention remains unverified against the PES2018 runtime.
- GANI-to-render hierarchy retarget composition and multiplication order remain candidate-only.
- Vector translation basis, scale and timebase remain unresolved.
- No animated vertex deformation has been validated on this hybrid face.
- The BODY remains the generic PES18 `playersuit` source and visibly has a suit-like garment shape; identity-specific BODY and club-kit mapping remain unproven.
- Android Filament rendering has not been tested on a physical device.
- The GLB has no embedded GANI animation and remains diagnostic-only.

Do not mark this asset production-ready or unlock player-registry assignment based on this crosswalk.
