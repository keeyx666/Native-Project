# KeeyX Phase 147 — FMDL Skin, Bone-Group & Material Reference Preflight

## Result

The read-only Phase 147 preflight completed against the supplied `New Body Global Model v11` character asset tree.

- FMDL files parsed: **126 / 126**
- Mesh records validated: **178 / 178**
- Meshes with skin channels: **178**
- Skinned vertices inspected: **141,310**
- Embedded FMDL bones inventoried: **2,488** (summed across files)
- Bone groups inventoried: **167** (summed across files)
- Material instances inventoried: **155** (summed across files)
- File errors: **0**
- Mesh errors: **0**
- Observed four-channel byte weight sums: **255 for all 141,310 vertices**

## What was validated

1. FMDL embedded bone names, parent references, bounding-box references, and parent-chain cycle checks.
2. Per-mesh bone-group IDs and each bone group's references to the FMDL bone table.
3. For every skinned vertex, each non-zero weight channel's local bone index resolves inside that mesh's bone group.
4. Four-channel byte weights were inspected; all observed sums were exactly 255.
5. Mesh material-instance IDs, material shader/technique string references, texture assignment ranges, texture IDs, and texture filename/directory string references.

## Important scope limits

- This phase validates the **embedded FMDL bone hierarchy and local bone-group mapping**. It does not decode the separate `.skl` files or prove that those external skeleton files are interchangeable with each FMDL hierarchy.
- Weight bytes are validated as source data; no conversion to glTF joint indices/weights or skinning matrices has been generated.
- Texture references are resolved at the FMDL metadata level only. FTEX pixel decoding, texture conversion, and complete material shader translation are not included.
- No GLB has been exported, no 3D renderer has been connected, and no APK has been built in this phase.

## Files added

- `tools/pes_model/fmdl_skin_material_preflight.py` — read-only validation utility.
- `PHASE147_FMDL_SKIN_MATERIAL_PREFLIGHT.json` — full machine-readable report.

## Next stage

Phase 148 should inspect the external `.skl` container layout and transform conventions, then implement a small conversion proof on a single representative mesh (including positions, UVs, normals, bone mapping, and one material/texture) before scaling to the full character asset set.
