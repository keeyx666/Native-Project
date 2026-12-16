# Phase 24 - Player Appearance Editor

- Adds `_kx_appearance` cosmetic metadata to each player JSON payload.
- Supports kit, boots, hair and optional tattoo asset IDs.
- Cosmetic metadata is separate from gameplay parameters and does not alter player ratings.
- Asset IDs are references only; actual GLB meshes/textures and in-game editor UI still need integration.
- Save format remains managed by SaveFileCodec; source `.efsave` was not modified or included.
- Competitive editor access remains blocked by PlayerEditorAccessPolicy.

Validation: ZIP archive integrity checked. Android build/tests not run in this environment.
