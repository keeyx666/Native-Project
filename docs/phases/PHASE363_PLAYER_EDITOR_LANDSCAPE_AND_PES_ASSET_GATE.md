# PHASE363 — Player Editor 3D Persistence, Landscape Layout, and PES Asset Gate

Date: 2026-12-24
Branch: `KeeyX-Update`
Base code checkpoint: `35be56a20fc774fb81e88f18272f8cf769518bcf`

## Implemented in this phase

- Split the live 3D viewport block from the appearance options container so the editor can place the model above the tab panes.
- Keep the same live 3D viewport visible while switching Profil, Posisi, Kemampuan, Skill, Penampilan, and PESDB.
- Use a shorter preview viewport in landscape and a taller preview in portrait.
- Remove the 860dp content-width cap in landscape; portrait retains its readable max-width behavior.
- Keep the established KeeyX slogan, `Your Football Save, Your Control.`, visible in the app header whether or not a save is loaded.
- Preserve the existing offline/VIP editor gate and `.Xsave` save path.

## Current preview source and limitations

The editor preview currently renders the articulated player segment scene in `match/keeyx_native_match.glb`. This is a KeeyX procedural low-poly scene model, not a production PES18 character asset, not motion capture, and not an identity-matched PES player. It supports live material color choices for the jersey/shorts/socks/boots, hair-style selection, movement-style preview, and horizontal orbit. Tattoo/accessory choices are persisted as appearance metadata and are not yet attached to verified PES mesh/material assets.

## PES asset inventory and integration gate

- The existing `players/fmdl_static_components` library contains static FMDL-derived GLB component references (face/eye/mouth/neck, arms/hands, thigh, pants/socks and shirt subsets). The manifest and assembly report explicitly state that they do not form a complete player: no proven component transforms, complete torso/core, boots/feet, SKL hierarchy, glTF skin joints, inverse-bind matrices, skin weights, decoded FTEX materials, or shader bindings.
- The Body Global Model v11 pack is a separate research/source pack and is not accepted as a PES18 production rig. Its archive/runtime installation and deformation have not been validated for this target.
- The PES18 base CPK audit and the later split `content.rar` audit have produced useful model/face/hair/material/texture candidates, but the documented checks still leave the full PES18 player blocked. The nested archive scan had partial inner CPK TOC coverage; candidate extraction is bounded and does not infer compression, skeleton pairing, or identity.
- The PES18 face batch produced trial-only face assets and blocked cases; no complete torso-attached, textured, skinned, animated player has passed all production gates.
- Therefore no static component or trial face is promoted to a full player, no arbitrary player identity/model assignment is made, and source CPK/FMDL/SKL/DIF/texture archives remain unchanged.

## Required gates before PES assets are promoted into the editor

1. Recover a complete PES18 player body/torso and matching face/hair/clothing/footwear from compatible source packages.
2. Prove exact source-family skeleton hierarchy, bone indices, vertex weights, bind/inverse-bind transforms, coordinate basis, and component attachment transforms.
3. Decode and visually validate every required texture/material slot, UV channel, mip chain, and shader parameter.
4. Validate neutral pose plus real PES18 articulated animation deformation against a trusted reference.
5. Export one complete GLB, verify identity only where authoritative mapping exists, and load it in Filament on Android with lifecycle, camera, touch, and memory checks.
6. Only then expand to other players and expose additional cosmetic/accessory controls as working 3D features.

## Validation status

- Source changes are committed to `KeeyX-Update`.
- GitHub Actions native unit tests and Android build were triggered for the code change. Their final conclusions must be read from the matching workflow run before release claims are made.
- No device runtime/visual test is claimed by this documentation.
