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

## Phase 60 — ML Trend & Records
- Added native cumulative-points trend chart and club season records to the season summary.
- Derived all values from played fixtures in the existing save data; no save format changes.

## Phase 64 — Main UI parity foundation
- Preserve exact text sizing, spacing, and corner radii in shared native UI primitives; remove global normalization that distorted reference dimensions.
- Added a parity audit note identifying remaining shell/chrome and WebView gaps.

## Phase 74 — Transfer & Contract Polish
- Expanded transfer-market search matching to player name, position, and club name.
- Preserved native transfer/contract repositories and `.Xsave` structure.
## Phase 149 — SKL Structure Preflight

Added read-only structural observations for all seven supplied SKL files, including candidate record-span arithmetic and bone-name-like string extraction. This phase explicitly does not decode hierarchy/transforms or authorize GLB conversion. See `PHASE149_SKL_STRUCTURE_PREFLIGHT.md` and its JSON report.

## Phase 150 — SKL / FMDL name correspondence audit
- Added read-only exact-name comparison across 7 external SKL files and 126 FMDL files.
- Recorded best SKL companion candidates for each FMDL asset.
- Representative complete name overlaps: arm.fmdl → body.skl (20/20), facial.fmdl → face.skl (33/33), eye.fmdl → face.skl (2/2).
- Extended FMDL preflight output with embedded bone names for downstream analysis.
- No SKL record order, hierarchy equivalence, transforms, bind pose, GLB, or APK claims are made.

## Phase 151 — Static GLB Export Probe
- Added experimental static-geometry FMDL-to-GLB exporter.
- Added one preflight GLB reference asset from `common/arm.fmdl` (1,690 vertices / 3,146 triangles).
- Validated GLB round-trip geometry with trimesh.
- Documented blockers: SKL decoding/skinning, FTEX/material conversion, complete player assembly, missing Filament viewer implementation in this source snapshot, and unavailable Android build toolchain.
- Native release-contract tests: 9/9 passed. Full backend suite: 128/129; one stale hard-coded APK filename assertion remains documented and unchanged.

## Phase 154 — Static component assembly probe
- Added `reference_component_assembly.glb` from the 13 previously validated static component GLBs.
- Round-trip validated 21 geometries, 16,640 vertices, and 29,220 triangles.
- Explicitly marked as a reference-only static assembly, not a complete or skinned player.

- Phase 155: exported and round-trip-validated 19 additional static FMDL body/clothing component GLBs; added per-asset SHA-256 manifest. These remain reference meshes, not complete skinned player models.
