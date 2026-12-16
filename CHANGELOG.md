# KeeyX Change Log

## Phase 14 — Auto-play setting
- Added persistent background soundtrack auto-play toggle in Pengaturan > Umum.
- Toggle state is saved and applied immediately; off stops playback, on enables playback when app is opened.
- Music panel and user playlist remain separate.

## Phase 17 – 3D Match Preview (prototype)
- Added an OpenGL ES 2.0 match preview launched from the Master League match panel.
- Renders a pitch, field markings, 22 stylized player models and an animated ball.
- This is an initial visual prototype; full realistic character meshes, motion capture-style animations, match controls, AI and integration with match results remain future work.

- Phase 21: bind tattoo visibility to explicit player profile flags in scout and detail views.

## Phase 32 – Player Profile to GLB Viewer Link
- Pass player ID and display name from the appearance editor to the 360-degree GLB viewer.
- Display identity and explicit reference-model status in the viewer to avoid implying the sample GLB is the actual player's model.
- No save schema or save data mutation.

## Phase 37 — Body Morph Authoring Pipeline
- Audited the two bundled GLBs: both have a skinned mesh but no morph targets and no embedded animations.
- Added an experimental Blender helper to create separate heuristic body shape keys on a copied/imported GLB.
- Added usage and limitations documentation. Original GLBs and save data remain unchanged.
- Blender execution and Android validation are pending.
