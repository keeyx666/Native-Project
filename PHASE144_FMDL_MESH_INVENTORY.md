# KeeyX Phase 144 — FMDL Mesh Record Inventory

## Result
- 126/126 character FMDL files parsed successfully.
- 178 mesh records extracted from section-0 block 3.
- Sum of per-mesh vertex counts recorded in those mesh descriptors: 141,310.
- Vertex-format IDs: 0 (126 meshes), 1 (39), 2 (12), 3 (1).
- No descriptor-boundary or mesh-record errors.

## Scope and limitations
This is a read-only structural extraction of mesh descriptors. It reads the FMDL container header, section descriptors, and 48-byte mesh records. It does **not** decode vertex buffer layouts, positions, normals, UV coordinates, bone weights, face indices, FTEX textures, or skeleton binding. Therefore this phase does not create a GLB and does not change the app renderer or APK.

## Reproduce
```bash
python tools/pes_model/fmdl_mesh_inventory.py \
  "/path/to/Asset/model/character" \
  --output PHASE144_FMDL_MESH_INVENTORY.json
python -m py_compile tools/pes_model/fmdl_mesh_inventory.py
```

## Next
Decode the buffer-offset and mesh-format tables for each mesh format ID, then independently validate decoded vertex and face buffers before GLB export.
