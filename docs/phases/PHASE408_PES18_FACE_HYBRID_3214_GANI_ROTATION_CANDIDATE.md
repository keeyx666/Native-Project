# PHASE408 — FACE Hybrid 3214 / GANI Rotation-Only CPU Candidate Audit

Date: 26 December 2026 (Asia/Jakarta)  
Repository: `keeyx666/Native-Project`  
Branch: `KeeyX-Final`

## Target and static skin baseline

Target GLB: `Player3214-ShirtOut-SleeveCap-Hybrid-WithBoots.glb`  
SHA-256: `519a4631e80ed41e08ab1b5353845ced018cf113bcc5ded769c6f6392b238fbd`

The FACE skin contains four primitives and 2,178 vertices. The GLB has two skins; the candidate hybrid face uses the 45-joint skin palette. A CPU rest-pose pass that evaluates the GLB node hierarchy, inverse-bind matrices, JOINTS_0 and WEIGHTS_0 reports maximum vertex error of `4.0379454589e-7 m` (approximately 0.000404 mm). This supports the static skin binding and data integrity, not the animation runtime.

## GANI identity crosswalk

The Phase406 FRIG/ASK unit order is used to map 31 non-root units to ASK bones. Candidate skin mapping resolves 30 units:
- 29 exact joint-name matches.
- `skf_head -> FACE_HYBRID_sk_head` is a candidate alias.
- `NMdriverB` remains unresolved and is not guessed onto another joint.
- Root-motion unit 0 is excluded from face skinning.

Three clips were sampled at encoded quaternion key ticks only:
- `Base/base_normal.gani` (frameCount 1, 32 quaternion channels)
- `Add/add_eyeblink_single.gani` (frameCount 8, 32 quaternion channels)
- `Base/base_g_head_kutiake.gani` (frameCount 48, 32 quaternion channels)

No VECTOR3 channels, root motion, frame interpolation, clock conversion, or live renderer behavior are applied in this experiment. At each sample tick, the most recent encoded quaternion key is held. Both `bind_local * deltaQuaternion` and `deltaQuaternion * bind_local` are compared as alternatives.

## Rotation-only results

Maximum candidate displacement relative to the GLB rest pose:
| Clip | Postmultiply max / RMS | Premultiply max / RMS |
|---|---:|---:|
| `add_eyeblink_single` | 7.924 / 0.746 mm | 6.543 / 0.659 mm |
| `base_g_head_kutiake` | 34.118 / 5.771 mm | 35.473 / 6.514 mm |
| `neut` | 6.809 / 0.614 mm | 5.656 / 0.700 mm |

Relative to the candidate `base_normal` pose, the maximum blink difference is approximately 7.925 mm (postmultiply) and 7.100 mm (premultiply). The CPU snapshot for the blink clip closes the eyelid region coherently in this candidate-only render. The mouth-open clip creates visible seams/splits around the lips and lower face when VECTOR3 channels are omitted. The visual result therefore does **not** justify enabling general face animation.

The pre/post comparison does not establish the retail multiplication order: one metric favors postmultiply and another favors premultiply. No in-game capture or native renderer parity is available.

## VECTOR3 hypothesis grid — rejected for production

The same mouth and blink clips were tested with Vector3 tracks interpreted as translations in local or parent space at scales 1.0, 0.01 and 0.001. Results:
- Scale 1.0 for mouth moves vertices by more than 1.1 m and is rejected as an implausible direct-world translation interpretation.
- Scale 0.01 worsens the mouth seams in the static CPU preview.
- Scale 0.001 has little effect and does not resolve the deformation gaps.
- Local versus parent-space translation did not yield a consistent engine interpretation.

This grid is explicitly exploratory. It does not prove Vector3 semantics, coordinate basis, unit scale, multiplication order or runtime behavior. No candidate vector transform is accepted.

## Gate status

`production_gates` remain false:
- runtime quaternion axis/sign convention verified
- local rotation multiplication order verified
- Vector3 semantic role, basis, scale and timebase verified
- interpolation behavior verified
- complete animated vertex deformation verified
- Android Filament device playback verified
- in-game pose parity verified
- production animation approved

## Deliverables

The local diagnostic package includes:
- merged hybrid model and no-boots / no-collar alternatives
- GANI rotation-only CPU report and vector experiment report
- base-normal, blink and mouth pose snapshots for both quaternion multiplication candidates
- source FACE GLB, sleeve/collar audit report, body-parts source report, and reproduction scripts

The package's primary GLB remains a static diagnostic/editor preview. Do not embed GANI animation or mark player 3214 production-ready from this evidence.
