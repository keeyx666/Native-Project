# Phase 145 — FMDL Vertex and Index Preflight

## Result

The read-only decoder was run against the supplied `New Body Global Model v11` character asset subtree.

- FMDL files discovered: 126
- FMDL files parsed: 126
- Mesh records: 178
- Meshes with validated position buffers and triangle indices: 178
- Positions decoded and checked for finite values: 141,310
- Triangles decoded and checked: 235,947
- File-level errors: 0
- Mesh-level errors: 0

## Scope

`tools/pes_model/fmdl_vertex_preflight.py` reads FMDL section descriptors, buffer-offset records, mesh/vertex-format assignments, position streams, face-index ranges and validates referenced indices. It is read-only and writes a JSON report. It does not yet decode normals, UV coordinates, texture formats, material bindings or skinning weights; it does not generate GLB and does not change the Android renderer.

## Reproduction

```bash
python tools/pes_model/fmdl_vertex_preflight.py \
  "/path/to/Asset/model/character" \
  --output PHASE145_FMDL_VERTEX_PREFLIGHT.json
```

## Validation

- `python -m py_compile tools/pes_model/fmdl_vertex_preflight.py` — passed.
- `node --test backend/test/native-release-contract.test.js` — 9/9 passed.

## Next

Decode normal and UV attributes, then texture/material references and skeleton/weight mapping. Only after these are validated should a first GLB be assembled and visually inspected.
