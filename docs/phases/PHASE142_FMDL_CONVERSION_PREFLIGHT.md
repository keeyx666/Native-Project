# Phase 142 — FMDL conversion preflight

## Verified from the user-provided `New Body Global Model v11.zip`

- Character asset subtree contains 126 FMDL files; the separate game2d target makes 127 FMDL files across the full archive.
- All 126 FMDL files in the character subtree pass this read-only header preflight: `FMDL` magic, version 2.03, minimum header length, and an in-file table offset.
- The archive contains 16 FTEX files in the character subtree (plus one game2d FTEX elsewhere in the archive).
- Seven SKL files are present: body, boots, face, left hand, right hand, and two referee-related skeletons.

## What this does and does not prove

This is a signature/header check only. It does not prove that every mesh buffer, index buffer, vertex attribute, material reference, texture payload, bone hierarchy, or skin weight can be reconstructed. No GLB was generated in this phase. No player model was added to Android assets, and no runtime renderer was changed.

## Next conversion stages

1. Parse FMDL feature and buffer tables.
2. Reconstruct a single representative mesh and its vertex attributes.
3. Resolve its FTEX material references and decode the required texture payloads.
4. Bind the correct SKL hierarchy and skin weights.
5. Export a GLB, validate it in an independent viewer, then test it with KeeyX Filament.

## Tool

`tools/pes_model/fmdl_preflight.py` performs the read-only inventory and writes a JSON report. It intentionally does not claim to be a converter.
