# PHASE361 — PES18 Asset Gate and Articulated 3D Spectator Motion

Date: 2026-12-23  
Branch: `KeeyX-Update`  
Base: `839e2efe5907a969da1c41b4e06d8cd6997a999d`

## PES 2018 remains the production asset target

The release audit is based on the `leeyx-body-v11` GitHub Release and its 12 base PES2018 CPK files. The completed full CPK scan covers dt32–dt36, dt40–dt44, dt70 and dt90. The dt36 nested scan found 3,147 MODEL headers (3,135 structurally validated, 12 rejected/unsupported), but the recorded torso candidate ranker found zero production torso candidates. The recovered body-family samples include a 76-bone `body.skl`, arm variants, thigh variants and facial models; their byte layouts and rig-name references have been investigated, but the recovered body meshes still do not supply a complete torso.

The FACE pipeline has one hybrid skinned trial GLB with a 45-joint skin, four face mesh primitives, and a verified rest-pose calculation. It remains trial-only: required shared eye/eyelash and normal textures, full visual inspection, posed-deformation validation and a complete torso attachment are outstanding. The all-player batch found 29 face samples, exported two trial face assets (IDs 3214 and 881), blocked 27 strict-decode cases, and produced zero production-ready full players.

The release asset `0.zip` remains a technical comparison source only. The Body Global v11 source previously inspected is PES21/PES16-path material, not a valid PES18 production rig. No asset from it is copied into the production player set. The PES18 player model, skeleton, materials, skin weights, texture mappings and animation clips must be proven to come from a compatible PES18 family before any runtime assignment.

## Current implementation milestone

- Replaced the first static-mannequin GLB with an articulated scene graph. Each of the 22 AI players now has 16 separately transformable segment nodes: torso, shorts, neck, head, upper/lower arms, hands, thighs, shins and feet.
- `FilamentMatchSceneView` resolves and updates those nodes by stable names. Leg/arm swing, knee bend, torso lean, head motion and vertical body bob are derived from interpolated player speed/state and the deterministic simulation clock. Keeper figures use a crouched / arms-open idle stance.
- The pitch, stadium blockout, goal frames and ball remain in the same GLB. The active spectator path continues to consume the existing AI match snapshot; Watch, pause, speed and Skip Match remain unchanged.
- Added a unit test for the GLB container, the 22 named player roots, all 16 segment nodes per player, and the explicit absence of a falsely claimed PES18 glTF skin.

## Honest visual / animation boundary

This is procedural segment articulation on low-poly placeholder geometry. It is not motion capture, full-body skin deformation, foot IK, balance, collision response, or PES18 animation playback. The pieces rotate at pivots and may show segment seams. No full player identity, source kit texture, facial model, boots, or PES18 rig is claimed in this step. The old Canvas spectator renderer remains the fallback if Filament cannot load or resolve the scene.

## Next PES18 integration gates

1. Recover a complete PES18 torso mesh from an audited base/patch CPK, with all vertex/index/submesh sections and material slots decoded.
2. Confirm vertex weights and bone-index palettes against the exact PES18 76-bone `body.skl`, including the renderer hierarchy and inverse-bind convention.
3. Resolve all source FTEX/DDS materials and verify texture roles, UV channels and mip chains.
4. Validate one neutral pose and at least one real PES18 animation pose against independent source/runtime evidence.
5. Build one complete PES18 player GLB and test it in Filament on-device before assigning identities or multiplying it to 22 players.

No source PES18 CPK, MODEL, SKL, DIF or texture data is modified by this phase.

## Broader PES18 torso-candidate discovery

The dt36 nested MODEL batch probe produces structural records with bone-group names and active per-vertex weight histograms, but it does not include the full top-level `bone_names` array used by the earlier path-focused body-candidate report. The torso evidence ranker now merges names from all available sources: explicit model bone names, mesh bone groups, and non-zero active weight histograms. The PES18 CPK workflow applies this broader ranker to the full bounded dt36 nested structural sample and publishes `reports/nested-model-torso-rig-ranking.json`.

This broadens discovery beyond filenames containing `body` or `torso`. A ranked hit is still only a candidate requiring anatomical visual review, source material verification, bind / inverse-bind checks, and posed-deformation validation. Unvalidated models remain `not_proven_torso`; no candidate is automatically exported or assigned to a player.
