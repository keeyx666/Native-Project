# Phase 32 – Player Profile to GLB Viewer Link

- The appearance editor now forwards the selected player's ID and display name into the GLB preview activity.
- The 360° viewer displays the player name, player ID, and an explicit reference-model status label.
- Existing bundled GLBs remain preview samples only: outfield preview uses `hernan_crespo.glb`; goalkeeper preview uses `kevin.glb` as a temporary sample.
- This change does not claim either GLB is identity-matched to the selected player. It does not generate 1,750 unique models or connect GLB animation to Match Engine.
- GLB viewer continues to load Three.js from CDN; internet is required for the renderer library. Model files remain bundled locally.
- Save data is not rewritten by this change.
- ZIP integrity is checked. Gradle build and on-device testing have not been performed.
