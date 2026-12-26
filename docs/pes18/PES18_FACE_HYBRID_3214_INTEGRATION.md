# PES2018 FACE Hybrid 3214 — Diagnostic Integration

## Source and assembled preview
- Source file: `face-hybrid-player-3214-trial.glb`
- Source SHA-256: `688eb43fc71fdfff6b3b3520b8fd9bb2ea1a709aaff3fbe5d684ab6a3ae784d4`
- Assembled GLB: `player3214-hybrid-face-body-uniform-static-preview.glb`
- Assembled bytes: `1,535,684`
- Assembled SHA-256: `fbe6c72b5d38acbd822af97b5631733013d46761d5f3035b932f55d53e667925`

## Structural audit
- FACE source: 4 meshes, 2,178 vertices, 3,998 triangles, 45 joints, 4 material slots, one embedded 512×512 PNG texture, no animations.
- All four FACE mesh primitives carry POSITION, JOINTS_0, and WEIGHTS_0.
- Maximum per-vertex weight-sum deviation is below `2.1e-7`.
- Ten shared BODY anchor joints pass the inverse-bind audit: maximum absolute delta `2.5674700737e-5`, below the `5e-5` gate.
- Maximum shared-anchor world-transform delta: `1.2896714401e-5`.
- Thirty-five face-specific joints retain the hybrid candidate's private rest transforms. Two eye joints absent from the BODY scene are cloned as private joints.
- Legacy FACE geometry and old HAIR geometry were removed from this diagnostic assembly; previous face-specific nodes are detached, and unused legacy face/hair skins are removed.
- The new face texture is embedded in the merged GLB.

## Editor access
The source filename identifies candidate player `3214`; it is kept separate from player `100117`.
In the native player editor, the preview/import action is shown only when `gameplayer_id.id == 3214`. The user selects the assembled GLB through Android's document picker; the viewer validates the GLB magic header and enforces a 25 MiB read limit.

## Remaining production gates
This is not a production-ready player:
- The BODY, shirt, pants, socks, arm and boots come from the earlier generic/static diagnostic stack, not identity-specific player 3214 body/club-kit data.
- The hybrid GLB contains no GANI clips; face animation runtime retargeting remains unverified.
- There is no hair geometry in this assembly.
- Uniform and boots layers remain static; their skinning is not proven.
- Android Filament rendering has not been exercised on a physical Android device.
- The editor action is a diagnostic file import, not a production player assignment.

Do not mark the player registry identity-matched or production-ready until those gates pass.
