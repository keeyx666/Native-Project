# KeeyX Phase 180 — Ambiguous FMDL/SKL Pair Resolution Gate

## Scope

Re-examined the Body Global Model v11 package manifest and the 17 ambiguous active-influence pairings from Phase 179. The purpose is to determine whether package membership and path context provide enough evidence to select one intended SKL per FMDL.

## Source evidence

The supplied `common_package.fpk.xml` explicitly lists these skeleton entries:

- `/Assets/pes16/model/character/common/body.skl`
- `/Assets/pes16/model/character/common/face.skl`
- `/Assets/pes16/model/character/common/hand_l.skl`
- `/Assets/pes16/model/character/common/hand_r.skl`
- `/Assets/pes16/model/character/common/boots.skl`
- `/Assets/pes16/model/character/referee_flag/scenes/referee_f_close.skl`
- `/Assets/pes16/model/character/referee_flag/scenes/referee_flag.skl`

The same manifest lists the ambiguous common assets (cards, glasses, highneck, notes, pen, whistle props, and wrist taping) under `/Assets/pes16/model/character/common/`. It does not contain per-FMDL skeleton assignment metadata or explicit FMDL-to-SKL references.

## Resolution outcome

The specialized skeletons and `body.skl` overlap on the active bone names used by the ambiguous accessory meshes. Since `body.skl` is a broad superset, name coverage alone cannot distinguish the intended companion. The common package manifest establishes co-membership, not an individual pairing.

Therefore, the 17 ambiguous pairings remain **unresolved**. No arbitrary default was selected.

The manifest does help establish a strong contextual candidate for the two referee-scene assets: their FMDLs and dedicated referee SKLs share the `referee_flag/scenes/` package path. That contextual evidence does not resolve the ambiguous common accessories.

## Safe decision

- Keep the 109 single-candidate pairings as name-set candidates only, pending transform/deformation validation.
- Keep all 17 ambiguous common-asset pairings blocked from automatic skeleton assignment.
- Do not infer that every common asset should use `body.skl`.
- Do not generate or integrate a skinned GLB until intended pairings, coordinate conversion, hierarchy, inverse binds, and deformation parity are independently validated.

## Evidence still required

A reliable resolution needs at least one authoritative source not present in the supplied manifest: model-instance/package usage metadata, a known-good exported model with its skeleton association, or a trusted converter/runtime trace showing which SKL is loaded for each FMDL. The current archive alone does not expose that mapping.

## Project impact

No GLB was generated. No player model was assigned to Master League. No APK, runtime model asset, or `.Xsave` was modified.
